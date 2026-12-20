package com.example.face

import kotlin.math.abs

data class ReferenceFace(
    val embeddingId: Long,
    val personId: Long,
    val vector: FloatArray,
    val qualityScore: Float,
    val poseYaw: Float,
    val isManualOverride: Boolean
)

sealed interface FaceMatchDecision {
    data class Matched(
        val personId: Long,
        val confidence: Float,
        val secondBestScore: Float
    ) : FaceMatchDecision

    data class NewPerson(
        val reason: String
    ) : FaceMatchDecision
}

/**
 * Conservative, accuracy-first identity matching & clustering policy.
 *
 * Design principles:
 * - Prioritizes accurate grouping over aggressively merging uncertain identities.
 * - Uses multiple diverse high-quality reference faces per person (up to MAX_REFERENCES_PER_PERSON).
 * - Enforces margin checks between best and second-best candidate profiles.
 * - Respects persistent manual exclusions (when a user removes an incorrectly matched photo).
 * - Never merges two existing person clusters automatically.
 */
object FaceIdentityMatcher {
    const val MAX_REFERENCES_PER_PERSON = 5

    // OpenCV Zoo SFace LFW baseline is ~0.363. We use stricter thresholds so uncertain faces stay separate.
    const val SFACE_FP32_STRICT_THRESHOLD = 0.45f
    const val SFACE_FP32_MULTI_REF_THRESHOLD = 0.41f
    const val SFACE_INT8_STRICT_THRESHOLD = 0.46f
    const val SFACE_INT8_MULTI_REF_THRESHOLD = 0.42f

    // Very strict threshold for the offline geometric fallback descriptor so unrelated faces never merge.
    const val FALLBACK_STRICT_THRESHOLD = 0.965f

    const val MIN_AMBIGUITY_MARGIN_SFACE = 0.055f
    const val MIN_AMBIGUITY_MARGIN_FALLBACK = 0.015f

    const val MIN_QUALITY_TO_CREATE_PROFILE = 0.30f
    const val MIN_QUALITY_FOR_AUTO_REFERENCE = 0.48f

    fun thresholdForModel(modelId: String, hasMultipleRefs: Boolean): Float = when (modelId) {
        FaceEmbeddingEngine.MODEL_SFACE_FP32 ->
            if (hasMultipleRefs) SFACE_FP32_MULTI_REF_THRESHOLD else SFACE_FP32_STRICT_THRESHOLD
        FaceEmbeddingEngine.MODEL_SFACE_INT8 ->
            if (hasMultipleRefs) SFACE_INT8_MULTI_REF_THRESHOLD else SFACE_INT8_STRICT_THRESHOLD
        else -> FALLBACK_STRICT_THRESHOLD
    }

    fun ambiguityMarginForModel(modelId: String): Float = when (modelId) {
        FaceEmbeddingEngine.MODEL_SFACE_FP32,
        FaceEmbeddingEngine.MODEL_SFACE_INT8 -> MIN_AMBIGUITY_MARGIN_SFACE
        else -> MIN_AMBIGUITY_MARGIN_FALLBACK
    }

    /**
     * Matches a single detected face embedding against active people's reference embeddings
     * produced by the SAME model ID.
     */
    fun match(
        candidateVector: FloatArray,
        candidateQuality: Float,
        modelId: String,
        referencesByPerson: Map<Long, List<ReferenceFace>>,
        excludedPersonIds: Set<Long> = emptySet(),
        personIdsAlreadyInPhoto: Set<Long> = emptySet()
    ): FaceMatchDecision {
        if (candidateVector.isEmpty()) {
            return FaceMatchDecision.NewPerson("empty_embedding")
        }

        // Prevent duplicate assignment of the same person inside a single group photo
        val eligibleEntries = referencesByPerson.entries.filter { (personId, refs) ->
            refs.isNotEmpty() &&
                personId !in excludedPersonIds &&
                personId !in personIdsAlreadyInPhoto
        }

        if (eligibleEntries.isEmpty()) {
            return FaceMatchDecision.NewPerson("no_eligible_people")
        }

        val scored = eligibleEntries.map { (personId, refs) ->
            val similarities = refs
                .filter { it.vector.size == candidateVector.size }
                .map { FaceEmbeddingEngine.cosineSimilarity(candidateVector, it.vector) }
                .sortedDescending()

            val effectiveScore = when {
                similarities.isEmpty() -> -1f
                similarities.size == 1 -> similarities[0]
                else -> {
                    // Blend best match with top-2 average for resilience to pose/lighting changes
                    val top2Avg = (similarities[0] + similarities[1]) * 0.5f
                    similarities[0] * 0.65f + top2Avg * 0.35f
                }
            }
            Triple(personId, effectiveScore, similarities.size)
        }.sortedByDescending { it.second }

        val best = scored.firstOrNull() ?: return FaceMatchDecision.NewPerson("no_scores")
        val secondBestScore = scored.getOrNull(1)?.second ?: -1f

        val threshold = thresholdForModel(
            modelId = modelId,
            hasMultipleRefs = best.third >= 2
        )
        // Require slightly higher similarity when matching a lower-quality face
        val qualityAdjustedThreshold = if (candidateQuality < 0.45f) {
            (threshold + 0.04f).coerceAtMost(0.99f)
        } else {
            threshold
        }

        if (best.second < qualityAdjustedThreshold) {
            return FaceMatchDecision.NewPerson("below_threshold:${best.second}<$qualityAdjustedThreshold")
        }

        val margin = ambiguityMarginForModel(modelId)
        if (scored.size >= 2 && (best.second - secondBestScore) < margin) {
            return FaceMatchDecision.NewPerson("ambiguous_margin:${best.second - secondBestScore}<$margin")
        }

        return FaceMatchDecision.Matched(
            personId = best.first,
            confidence = best.second,
            secondBestScore = secondBestScore
        )
    }

    /**
     * Selects up to [maxCount] diverse, high-quality reference faces for a person.
     * Prioritizes manually verified faces, then sharp frontal faces, while preferring
     * diverse head angles / appearances so future matching works across years and lighting.
     */
    fun selectDiverseReferences(
        candidates: List<ReferenceFace>,
        maxCount: Int = MAX_REFERENCES_PER_PERSON
    ): List<ReferenceFace> {
        if (candidates.size <= maxCount) return candidates

        val ordered = candidates.sortedWith(
            compareByDescending<ReferenceFace> { it.isManualOverride }
                .thenByDescending { it.qualityScore }
        )

        val selected = mutableListOf<ReferenceFace>()
        // Always anchor with the strongest frontal/manual face
        selected.add(ordered.first())

        for (candidate in ordered.drop(1)) {
            if (selected.size >= maxCount) break
            val maxSimToSelected = selected.maxOf {
                FaceEmbeddingEngine.cosineSimilarity(candidate.vector, it.vector)
            }
            val yawDiff = selected.minOf { abs(candidate.poseYaw - it.poseYaw) }
            // Prefer adding faces that add visual/angle diversity (not exact duplicate burst frames)
            if (maxSimToSelected < 0.90f || yawDiff >= 10f || candidate.isManualOverride) {
                selected.add(candidate)
            }
        }

        // Fill any remaining slots with the next highest-quality faces
        if (selected.size < maxCount) {
            val selectedIds = selected.map { it.embeddingId }.toSet()
            for (candidate in ordered) {
                if (selected.size >= maxCount) break
                if (candidate.embeddingId !in selectedIds) {
                    selected.add(candidate)
                }
            }
        }
        return selected
    }
}

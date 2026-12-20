package com.example.ai.neural

import ai.onnxruntime.OrtEnvironment
import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.FaceEmbeddingCodec
import com.example.data.PhotoEntity
import com.example.data.PhotoIntelligenceEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class PhotoQualityMetrics(
    val qualityScore: Float,
    val sharpness: Float,
    val exposureScore: Float,
    val noiseLevel: Float,
    val isBlurry: Boolean
)

data class DuplicatePhotoGroup(
    val representativePhotoId: Long,
    val photoIds: List<Long>,
    val isNearExact: Boolean
)

/**
 * Single shared internal Neural Intelligence Core for Simple Gallery.
 *
 * - Owns one shared [OrtEnvironment] and one [modelMutex] so heavy neural models
 *   (LiteRT segmentation/enhancement, ONNX matting/upscale/SFace) never pile up in RAM.
 * - Provides fast, deterministic, offline computer-vision intelligence for quality analysis,
 *   64-bit perceptual duplicate hashing (dHash), compact 64-D visual embeddings, best-shot
 *   selection, and conservative scene/document tagging.
 * - Never invents fake AI outputs, people, events, or locations.
 */
object NeuralIntelligenceCore {

    const val CORE_DESCRIPTOR_MODEL_ID = "core_vision_v5"
    const val EXACT_OR_NEAR_DUPLICATE_HAMMING = 6
    const val SIMILAR_VISUAL_HAMMING = 12
    const val BLUR_SHARPNESS_THRESHOLD = 0.24f

    val sharedModelMutex = Mutex()
    val sharedOrtEnv: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

    suspend fun <T> withExclusiveModelExecution(block: suspend () -> T): T {
        return sharedModelMutex.withLock { block() }
    }

    /**
     * Runs full offline analysis on a small decoded thumbnail/preview bitmap (recommended <= 256px).
     */
    fun analyzeBitmap(
        photo: PhotoEntity,
        bitmap: Bitmap
    ): PhotoIntelligenceEntity {
        val quality = computeQualityMetrics(bitmap)
        val dHash = computeDHash64(bitmap)
        val embedding = computeCompactVisualEmbedding64(bitmap)
        val sceneLabels = inferConservativeSceneLabels(photo, bitmap)
        val isScreenshotOrDoc = photo.isScreenshot() ||
            sceneLabels.any { it.equals("Document", ignoreCase = true) || it.equals("Screenshot", ignoreCase = true) }

        return PhotoIntelligenceEntity(
            photoId = photo.id,
            dateTaken = photo.dateTaken,
            dHash = dHash,
            visualEmbeddingBlob = FaceEmbeddingCodec.encode(embedding),
            qualityScore = quality.qualityScore,
            sharpness = quality.sharpness,
            exposureScore = quality.exposureScore,
            noiseLevel = quality.noiseLevel,
            isBlurry = quality.isBlurry,
            sceneLabels = sceneLabels.joinToString(","),
            isScreenshotOrDoc = isScreenshotOrDoc,
            modelId = CORE_DESCRIPTOR_MODEL_ID,
            analyzedAt = System.currentTimeMillis()
        )
    }

    /**
     * Pure-math image quality estimator:
     * - Laplacian variance sharpness
     * - Exposure balance (penalizes crushed shadows and blown highlights)
     * - High-frequency local noise variance estimator
     */
    fun computeQualityMetrics(bitmap: Bitmap): PhotoQualityMetrics {
        val side = 96
        val work = if (bitmap.width == side && bitmap.height == side) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, side, side, true)
        }
        val pixels = IntArray(side * side)
        work.getPixels(pixels, 0, side, 0, 0, side, side)
        if (work !== bitmap) work.recycle()

        val luma = FloatArray(side * side)
        var sumLuma = 0.0
        var crushedCount = 0
        var blownCount = 0
        for (i in pixels.indices) {
            val p = pixels[i]
            val y = 0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)
            luma[i] = y
            sumLuma += y
            if (y < 14f) crushedCount++
            if (y > 246f) blownCount++
        }
        val total = pixels.size.toFloat().coerceAtLeast(1f)
        val meanLuma = (sumLuma / total).toFloat()
        val extremeRatio = (crushedCount + blownCount) / total

        // Ideal exposure centered around ~118/255 with low clipping
        val centerScore = (1f - (abs(meanLuma - 118f) / 138f)).coerceIn(0.05f, 1f)
        val clipPenalty = (extremeRatio * 1.4f).coerceIn(0f, 0.7f)
        val exposureScore = (centerScore * (1f - clipPenalty)).coerceIn(0.05f, 1f)

        var lapSum = 0.0
        var lapSqSum = 0.0
        var noiseAbsSum = 0.0
        var count = 0
        for (y in 1 until side - 1) {
            val row = y * side
            for (x in 1 until side - 1) {
                val c = luma[row + x]
                val l = luma[row + x - 1]
                val r = luma[row + x + 1]
                val u = luma[row - side + x]
                val d = luma[row + side + x]
                val lap = 4f * c - l - r - u - d
                lapSum += lap
                lapSqSum += lap * lap
                // Simple local residual estimate for high-frequency grain/noise
                val localAvg = (l + r + u + d) * 0.25f
                noiseAbsSum += abs(c - localAvg)
                count++
            }
        }
        val invCount = 1.0 / count.coerceAtLeast(1)
        val lapMean = lapSum * invCount
        val lapVar = (lapSqSum * invCount - lapMean * lapMean).coerceAtLeast(0.0)
        val sharpness = (sqrt(lapVar) / 28.0).toFloat().coerceIn(0.02f, 1f)
        val noiseLevel = ((noiseAbsSum * invCount) / 26.0).toFloat().coerceIn(0f, 1f)

        // Balanced quality score combining sharpness (50%), exposure (35%), and low-noise cleanliness (15%)
        val cleanScore = (1f - noiseLevel * 0.65f).coerceIn(0.1f, 1f)
        val composite = (sharpness * 0.50f + exposureScore * 0.35f + cleanScore * 0.15f).coerceIn(0f, 1f)
        val isBlurry = sharpness < BLUR_SHARPNESS_THRESHOLD

        return PhotoQualityMetrics(
            qualityScore = composite,
            sharpness = sharpness,
            exposureScore = exposureScore,
            noiseLevel = noiseLevel,
            isBlurry = isBlurry
        )
    }

    /**
     * Computes a 64-bit perceptual difference hash (dHash) using a 9x8 grayscale grid.
     * Invariant to resolution, slight compression, and mild brightness shifts.
     */
    fun computeDHash64(bitmap: Bitmap): Long {
        val w = 9
        val h = 8
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()

        var hash = 0L
        var bit = 0
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until 8) {
                val p1 = px[row + x]
                val p2 = px[row + x + 1]
                val l1 = 0.299f * Color.red(p1) + 0.587f * Color.green(p1) + 0.114f * Color.blue(p1)
                val l2 = 0.299f * Color.red(p2) + 0.587f * Color.green(p2) + 0.114f * Color.blue(p2)
                if (l1 > l2) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * Computes a compact 64-D L2-normalized spatial color + edge signature for offline
     * visual similarity ranking (4x4 spatial cells x [R, G, B, edgeMag]).
     */
    fun computeCompactVisualEmbedding64(bitmap: Bitmap): FloatArray {
        val size = 32
        val small = if (bitmap.width == size && bitmap.height == size) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, size, size, true)
        }
        val px = IntArray(size * size)
        small.getPixels(px, 0, size, 0, 0, size, size)
        if (small !== bitmap) small.recycle()

        val luma = FloatArray(size * size) { i ->
            val p = px[i]
            (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)) / 255f
        }

        val vec = FloatArray(64)
        val grid = 4
        val cell = size / grid
        for (cy in 0 until grid) {
            for (cx in 0 until grid) {
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var sumEdge = 0f
                var cnt = 0f
                for (y in cy * cell until (cy + 1) * cell) {
                    val row = y * size
                    for (x in cx * cell until (cx + 1) * cell) {
                        val p = px[row + x]
                        sumR += Color.red(p) / 255f
                        sumG += Color.green(p) / 255f
                        sumB += Color.blue(p) / 255f
                        if (x > 0 && x < size - 1 && y > 0 && y < size - 1) {
                            val gx = luma[row + x + 1] - luma[row + x - 1]
                            val gy = luma[row + size + x] - luma[row - size + x]
                            sumEdge += sqrt((gx * gx + gy * gy).toDouble()).toFloat()
                        }
                        cnt += 1f
                    }
                }
                val base = (cy * grid + cx) * 4
                vec[base] = sumR / cnt
                vec[base + 1] = sumG / cnt
                vec[base + 2] = sumB / cnt
                vec[base + 3] = (sumEdge / cnt).coerceIn(0f, 1f)
            }
        }
        return l2Normalize(vec)
    }

    /**
     * Conservative offline scene/object tagging from visual color/structure ratios plus
     * existing real metadata. Never fabricates people, places, or events.
     */
    fun inferConservativeSceneLabels(photo: PhotoEntity, bitmap: Bitmap): List<String> {
        val labels = LinkedHashSet<String>()
        if (photo.isScreenshot()) {
            labels.add("Screenshot")
            return labels.toList()
        }

        val side = 48
        val small = Bitmap.createScaledBitmap(bitmap, side, side, true)
        val px = IntArray(side * side)
        small.getPixels(px, 0, side, 0, 0, side, side)
        if (small !== bitmap) small.recycle()

        var skyCount = 0
        var greenCount = 0
        var brightNeutralCount = 0
        var darkCount = 0
        var warmCount = 0
        var upperTotal = 0
        val total = px.size.toFloat().coerceAtLeast(1f)

        for (y in 0 until side) {
            val isUpper = y < side / 2
            for (x in 0 until side) {
                val p = px[y * side + x]
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                val maxC = max(r, max(g, b))
                val minC = minOf(r, minOf(g, b))
                val sat = if (maxC > 0) (maxC - minC).toFloat() / maxC else 0f
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                if (isUpper) {
                    upperTotal++
                    if (b > r + 18 && b > 110 && sat > 0.15f) skyCount++
                }
                if (g > r + 12 && g > b + 8 && sat > 0.18f && luma > 35f) greenCount++
                if (luma > 210f && sat < 0.12f) brightNeutralCount++
                if (luma < 45f) darkCount++
                if (r > g + 16 && r > b + 35 && luma in 70f..225f) warmCount++
            }
        }

        val skyRatio = skyCount.toFloat() / upperTotal.coerceAtLeast(1)
        val greenRatio = greenCount / total
        val paperRatio = brightNeutralCount / total
        val darkRatio = darkCount / total
        val warmRatio = warmCount / total

        if (paperRatio > 0.58f && darkRatio < 0.08f) labels.add("Document")
        if (skyRatio > 0.34f && greenRatio > 0.18f) labels.add("Nature")
        else if (skyRatio > 0.42f) labels.add("Outdoor")
        else if (greenRatio > 0.32f) labels.add("Nature")
        if (darkRatio > 0.52f) labels.add("Night")
        if (warmRatio > 0.35f && skyRatio < 0.10f) labels.add("Food")

        val metaLower = "${photo.title} ${photo.albumName}".lowercase(Locale.US)
        if (listOf("receipt", "invoice", "bill", "scan").any { it in metaLower }) {
            labels.add("Document")
        }
        return labels.take(4)
    }

    /**
     * Groups exact/near-duplicate photographs using 64-bit dHash Hamming distance.
     * Picks the sharpest, best-exposed frame as the group representative (never deletes originals).
     */
    fun findDuplicateGroups(
        records: List<PhotoIntelligenceEntity>,
        maxHammingDistance: Int = EXACT_OR_NEAR_DUPLICATE_HAMMING
    ): List<DuplicatePhotoGroup> {
        if (records.size < 2) return emptyList()
        val visited = BooleanArray(records.size)
        val groups = mutableListOf<DuplicatePhotoGroup>()

        for (i in records.indices) {
            if (visited[i]) continue
            val seed = records[i]
            val cluster = mutableListOf(seed)
            visited[i] = true
            for (j in i + 1 until records.size) {
                if (visited[j]) continue
                if (hammingDistance(seed.dHash, records[j].dHash) <= maxHammingDistance) {
                    cluster.add(records[j])
                    visited[j] = true
                }
            }
            if (cluster.size >= 2) {
                val best = selectBestShot(cluster) ?: cluster.first()
                groups.add(
                    DuplicatePhotoGroup(
                        representativePhotoId = best.photoId,
                        photoIds = cluster.map { it.photoId },
                        isNearExact = cluster.all { hammingDistance(seed.dHash, it.dHash) <= 2 }
                    )
                )
            }
        }
        return groups
    }

    fun selectBestShot(candidates: List<PhotoIntelligenceEntity>): PhotoIntelligenceEntity? {
        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull(
            compareBy<PhotoIntelligenceEntity> { !it.isBlurry }
                .thenBy { it.qualityScore }
                .thenBy { it.sharpness }
        )
    }

    fun rankVisuallySimilar(
        queryVector: FloatArray,
        candidates: List<PhotoIntelligenceEntity>,
        excludePhotoId: Long? = null,
        limit: Int = 20,
        minSimilarity: Float = 0.72f
    ): List<Pair<Long, Float>> {
        if (queryVector.isEmpty()) return emptyList()
        return candidates.asSequence()
            .filter { it.photoId != excludePhotoId && it.visualEmbeddingBlob.isNotEmpty() }
            .map { rec ->
                val vec = FaceEmbeddingCodec.decode(rec.visualEmbeddingBlob)
                rec.photoId to cosineSimilarity(queryVector, vec)
            }
            .filter { it.second >= minSimilarity }
            .sortedByDescending { it.second }
            .take(limit)
            .toList()
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            na += av * av
            nb += bv * bv
        }
        val denom = sqrt(na * nb)
        return if (denom < 1e-8) 0f else (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm < 1e-6f) return vec.copyOf()
        return FloatArray(vec.size) { vec[it] / norm }
    }
}

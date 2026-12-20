package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local, on-device visual intelligence metadata for each photo.
 * Stores perceptual hash (dHash), compact 64-D visual signature, quality metrics,
 * blur flag, and conservative offline scene/document labels.
 */
@Entity(
    tableName = "photo_intelligence",
    indices = [
        Index(value = ["dateTaken"]),
        Index(value = ["dHash"]),
        Index(value = ["isBlurry"]),
        Index(value = ["qualityScore"])
    ]
)
data class PhotoIntelligenceEntity(
    @PrimaryKey
    val photoId: Long,
    val dateTaken: Long,
    val dHash: Long,
    val visualEmbeddingBlob: ByteArray,
    val qualityScore: Float,
    val sharpness: Float,
    val exposureScore: Float,
    val noiseLevel: Float,
    val isBlurry: Boolean,
    val sceneLabels: String,
    val isScreenshotOrDoc: Boolean,
    val modelId: String,
    val analyzedAt: Long
) {
    fun parsedSceneLabels(): List<String> {
        if (sceneLabels.isBlank()) return emptyList()
        return sceneLabels.split(',').mapNotNull { label ->
            val trimmed = label.trim()
            trimmed.takeIf { it.isNotEmpty() }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PhotoIntelligenceEntity) return false
        return photoId == other.photoId &&
            dateTaken == other.dateTaken &&
            dHash == other.dHash &&
            visualEmbeddingBlob.contentEquals(other.visualEmbeddingBlob) &&
            qualityScore == other.qualityScore &&
            sharpness == other.sharpness &&
            exposureScore == other.exposureScore &&
            noiseLevel == other.noiseLevel &&
            isBlurry == other.isBlurry &&
            sceneLabels == other.sceneLabels &&
            isScreenshotOrDoc == other.isScreenshotOrDoc &&
            modelId == other.modelId &&
            analyzedAt == other.analyzedAt
    }

    override fun hashCode(): Int {
        var result = photoId.hashCode()
        result = 31 * result + dateTaken.hashCode()
        result = 31 * result + dHash.hashCode()
        result = 31 * result + visualEmbeddingBlob.contentHashCode()
        result = 31 * result + qualityScore.hashCode()
        result = 31 * result + sharpness.hashCode()
        result = 31 * result + exposureScore.hashCode()
        result = 31 * result + noiseLevel.hashCode()
        result = 31 * result + isBlurry.hashCode()
        result = 31 * result + sceneLabels.hashCode()
        result = 31 * result + isScreenshotOrDoc.hashCode()
        result = 31 * result + modelId.hashCode()
        result = 31 * result + analyzedAt.hashCode()
        return result
    }
}

package com.example.face

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class FaceLandmarks5(
    val leftEye: PointF,
    val rightEye: PointF,
    val noseTip: PointF,
    val mouthLeft: PointF,
    val mouthRight: PointF
)

data class FaceQualityMetrics(
    val score: Float,
    val sharpness: Float,
    val areaScore: Float,
    val poseScore: Float,
    val eyesOpenScore: Float
)

object FaceAlignment {
    const val ALIGNED_SIZE = 112

    // Canonical 5-point reference coordinates for SFace / ArcFace 112x112 alignment
    private val TEMPLATE_112 = arrayOf(
        floatArrayOf(38.2946f, 51.6963f), // left eye (viewer's left)
        floatArrayOf(73.5318f, 51.5014f), // right eye (viewer's right)
        floatArrayOf(56.0252f, 71.7366f), // nose tip
        floatArrayOf(41.5493f, 92.3655f), // mouth left
        floatArrayOf(70.7299f, 92.2041f)  // mouth right
    )

    /**
     * Computes a 2D similarity transform (scale, rotation, translation) mapping 5 detected
     * landmarks onto the canonical 112x112 SFace template using closed-form least squares.
     * Returns an android Matrix suitable for Canvas drawing.
     */
    fun computeSimilarityMatrixValues(srcPoints: List<Pair<Float, Float>>): FloatArray {
        require(srcPoints.size == 5) { "Expected 5 landmarks for alignment" }

        var srcMeanX = 0.0
        var srcMeanY = 0.0
        var dstMeanX = 0.0
        var dstMeanY = 0.0
        for (i in 0 until 5) {
            srcMeanX += srcPoints[i].first
            srcMeanY += srcPoints[i].second
            dstMeanX += TEMPLATE_112[i][0]
            dstMeanY += TEMPLATE_112[i][1]
        }
        srcMeanX /= 5.0
        srcMeanY /= 5.0
        dstMeanX /= 5.0
        dstMeanY /= 5.0

        var numA = 0.0
        var numB = 0.0
        var denom = 0.0
        for (i in 0 until 5) {
            val sx = srcPoints[i].first - srcMeanX
            val sy = srcPoints[i].second - srcMeanY
            val dx = TEMPLATE_112[i][0] - dstMeanX
            val dy = TEMPLATE_112[i][1] - dstMeanY
            numA += sx * dx + sy * dy
            numB += sx * dy - sy * dx
            denom += sx * sx + sy * sy
        }

        if (denom < 1e-6) {
            return floatArrayOf(
                1f, 0f, 0f,
                0f, 1f, 0f,
                0f, 0f, 1f
            )
        }

        val a = numA / denom
        val b = numB / denom
        val tx = dstMeanX - (a * srcMeanX - b * srcMeanY)
        val ty = dstMeanY - (b * srcMeanX + a * srcMeanY)

        return floatArrayOf(
            a.toFloat(), (-b).toFloat(), tx.toFloat(),
            b.toFloat(), a.toFloat(), ty.toFloat(),
            0f, 0f, 1f
        )
    }

    /**
     * Crops and aligns a face to 112x112 using 5 landmarks when available,
     * or falls back to a padded square crop with roll correction.
     */
    fun alignCrop(
        source: Bitmap,
        boundingBox: RectF,
        landmarks: FaceLandmarks5?,
        rollDegrees: Float = 0f
    ): Bitmap {
        val output = Bitmap.createBitmap(ALIGNED_SIZE, ALIGNED_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        if (landmarks != null) {
            val values = computeSimilarityMatrixValues(
                listOf(
                    landmarks.leftEye.x to landmarks.leftEye.y,
                    landmarks.rightEye.x to landmarks.rightEye.y,
                    landmarks.noseTip.x to landmarks.noseTip.y,
                    landmarks.mouthLeft.x to landmarks.mouthLeft.y,
                    landmarks.mouthRight.x to landmarks.mouthRight.y
                )
            )
            val matrix = Matrix().apply { setValues(values) }
            canvas.drawBitmap(source, matrix, paint)
            return output
        }

        // Fallback: padded square crop around bounding box with gentle roll leveling
        val cx = boundingBox.centerX()
        val cy = boundingBox.centerY()
        val side = max(boundingBox.width(), boundingBox.height()) * 1.25f
        val safeSide = max(side, 16f)
        val scale = ALIGNED_SIZE / safeSide

        val matrix = Matrix().apply {
            postTranslate(-cx, -cy)
            if (abs(rollDegrees) in 2f..45f) {
                postRotate(-rollDegrees)
            }
            postScale(scale, scale)
            postTranslate(ALIGNED_SIZE / 2f, ALIGNED_SIZE / 2f)
        }
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Pure-math face quality score in [0f, 1f] used for choosing representative avatars,
     * selecting diverse reference faces, and gating low-quality blurry detections.
     */
    fun computeQualityScore(
        faceWidthPx: Float,
        faceHeightPx: Float,
        imageWidthPx: Int,
        imageHeightPx: Int,
        yawDegrees: Float,
        pitchDegrees: Float,
        rollDegrees: Float,
        leftEyeOpenProb: Float?,
        rightEyeOpenProb: Float?,
        sharpnessScore: Float
    ): FaceQualityMetrics {
        val minImgDim = max(1, min(imageWidthPx, imageHeightPx)).toFloat()
        val faceSizeFrac = min(faceWidthPx, faceHeightPx) / minImgDim
        // Faces >= 14% of the shorter image dimension get strong area scores
        val areaScore = (faceSizeFrac / 0.16f).coerceIn(0.05f, 1f)

        val yawPenalty = (abs(yawDegrees) / 45f).coerceIn(0f, 1f)
        val pitchPenalty = (abs(pitchDegrees) / 35f).coerceIn(0f, 1f)
        val rollPenalty = (abs(rollDegrees) / 40f).coerceIn(0f, 1f)
        val poseScore = (1f - (yawPenalty * 0.55f + pitchPenalty * 0.25f + rollPenalty * 0.20f))
            .coerceIn(0.05f, 1f)

        val eyesOpenScore = when {
            leftEyeOpenProb != null && rightEyeOpenProb != null -> {
                ((leftEyeOpenProb + rightEyeOpenProb) * 0.5f).coerceIn(0.15f, 1f)
            }
            leftEyeOpenProb != null -> leftEyeOpenProb.coerceIn(0.15f, 1f)
            rightEyeOpenProb != null -> rightEyeOpenProb.coerceIn(0.15f, 1f)
            else -> 0.72f
        }

        val clampedSharp = sharpnessScore.coerceIn(0.05f, 1f)
        val total = (
            clampedSharp * 0.34f +
                areaScore * 0.26f +
                poseScore * 0.28f +
                eyesOpenScore * 0.12f
            ).coerceIn(0f, 1f)

        return FaceQualityMetrics(
            score = total,
            sharpness = clampedSharp,
            areaScore = areaScore,
            poseScore = poseScore,
            eyesOpenScore = eyesOpenScore
        )
    }

    /**
     * Estimates sharpness on an aligned 112x112 face crop using Laplacian variance.
     * Normalized into [0f, 1f].
     */
    fun estimateSharpness(alignedFace: Bitmap): Float {
        val w = alignedFace.width
        val h = alignedFace.height
        if (w < 8 || h < 8) return 0.2f
        val pixels = IntArray(w * h)
        alignedFace.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = FloatArray(w * h) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            0.299f * r + 0.587f * g + 0.114f * b
        }

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        // Focus on the central 60% where eyes, nose, and mouth reside
        val xStart = (w * 0.2f).toInt().coerceAtLeast(1)
        val xEnd = (w * 0.8f).toInt().coerceAtMost(w - 2)
        val yStart = (h * 0.2f).toInt().coerceAtLeast(1)
        val yEnd = (h * 0.8f).toInt().coerceAtMost(h - 2)

        for (y in yStart..yEnd) {
            val row = y * w
            for (x in xStart..xEnd) {
                val lap = 4f * gray[row + x] -
                    gray[row + x - 1] -
                    gray[row + x + 1] -
                    gray[row - w + x] -
                    gray[row + w + x]
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.2f
        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        // Variance ~180+ indicates crisp facial detail on 112x112
        return (sqrt(max(0.0, variance)) / 24.0).toFloat().coerceIn(0.05f, 1f)
    }

    /**
     * Checks if a face crop is well-exposed (neither crushed black nor blown white).
     */
    fun isLightingAcceptable(alignedFace: Bitmap): Boolean {
        val w = alignedFace.width
        val h = alignedFace.height
        val pixels = IntArray(w * h)
        alignedFace.getPixels(pixels, 0, w, 0, 0, w, h)
        var sum = 0.0
        val step = 4
        var count = 0
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
            count++
            i += step
        }
        if (count == 0) return false
        val avg = sum / count
        return avg in 24.0..236.0
    }

    fun eyeLineRollDegrees(leftEye: PointF, rightEye: PointF): Float {
        val dy = rightEye.y - leftEye.y
        val dx = rightEye.x - leftEye.x
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }
}

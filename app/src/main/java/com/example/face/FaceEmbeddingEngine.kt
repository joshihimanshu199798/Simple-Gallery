package com.example.face

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import com.example.ai.DeviceCapabilityProfiler
import com.example.ai.FreeModelManager
import com.example.ai.neural.NeuralIntelligenceCore
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class FaceEmbeddingResult(
    val vector: FloatArray,
    val modelId: String,
    val isNeuralModel: Boolean
)

/**
 * 100% Free, offline-first face embedding engine.
 * - Prefers verified Apache-2.0 OpenCV Zoo SFace ONNX models (`sface_fp32_onnx` / `sface_int8_onnx`)
 *   running via ONNX Runtime Mobile on-device.
 * - When no neural model is yet installed on disk (e.g. first offline launch), computes a
 *   deterministic, illumination-normalized multi-region facial descriptor (`local_descriptor_v1`)
 *   using strictly isolated model IDs so vectors from different models are never compared.
 */
object FaceEmbeddingEngine {
    const val MODEL_SFACE_FP32 = "sface_fp32_onnx"
    const val MODEL_SFACE_INT8 = "sface_int8_onnx"
    const val MODEL_LOCAL_FALLBACK = "local_descriptor_v1"

    private const val INPUT_SIZE = FaceAlignment.ALIGNED_SIZE // 112

    @Volatile
    private var cachedModelId: String? = null

    @Volatile
    private var cachedSession: OrtSession? = null

    private val sessionLock = Any()

    fun resolveActiveModelId(context: Context): String {
        val caps = DeviceCapabilityProfiler.profile(context)
        val fp32File = FreeModelManager.getReadyModelFile(context, MODEL_SFACE_FP32)
        if (fp32File != null && caps.canRunModelComfortably(
                minTier = com.example.ai.DevicePerformanceTier.MID_RANGE,
                estimatedRamMb = 96
            )
        ) {
            return MODEL_SFACE_FP32
        }
        val int8File = FreeModelManager.getReadyModelFile(context, MODEL_SFACE_INT8)
        if (int8File != null) {
            return MODEL_SFACE_INT8
        }
        if (fp32File != null) {
            return MODEL_SFACE_FP32
        }
        return MODEL_LOCAL_FALLBACK
    }

    fun isNeuralModelReady(context: Context): Boolean {
        return resolveActiveModelId(context) != MODEL_LOCAL_FALLBACK
    }

    fun computeEmbedding(context: Context, alignedFace112: Bitmap): FaceEmbeddingResult {
        val modelId = resolveActiveModelId(context)
        if (modelId != MODEL_LOCAL_FALLBACK) {
            val file = FreeModelManager.getReadyModelFile(context, modelId)
            if (file != null) {
                runCatching {
                    val vec = runSfaceOnnx(file, modelId, alignedFace112)
                    if (vec != null && vec.isNotEmpty()) {
                        return FaceEmbeddingResult(
                            vector = l2Normalize(vec),
                            modelId = modelId,
                            isNeuralModel = true
                        )
                    }
                }
            }
        }

        // Offline deterministic fallback descriptor (strictly separate modelId)
        val fallback = computeLocalFaceDescriptor(alignedFace112)
        return FaceEmbeddingResult(
            vector = l2Normalize(fallback),
            modelId = MODEL_LOCAL_FALLBACK,
            isNeuralModel = false
        )
    }

    private fun runSfaceOnnx(modelFile: File, modelId: String, faceBitmap: Bitmap): FloatArray? {
        synchronized(sessionLock) {
            val env = NeuralIntelligenceCore.sharedOrtEnv
            val session = if (cachedModelId == modelId && cachedSession != null) {
                cachedSession!!
            } else {
                runCatching { cachedSession?.close() }
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                }
                try {
                    env.createSession(modelFile.absolutePath, opts).also {
                        cachedSession = it
                        cachedModelId = modelId
                    }
                } finally {
                    opts.close()
                }
            }

            val scaled = if (faceBitmap.width == INPUT_SIZE && faceBitmap.height == INPUT_SIZE) {
                faceBitmap
            } else {
                Bitmap.createScaledBitmap(faceBitmap, INPUT_SIZE, INPUT_SIZE, true)
            }

            val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
            scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            if (scaled !== faceBitmap) scaled.recycle()

            // OpenCV Zoo SFace expects NCHW (1, 3, 112, 112), BGR channel order, float32 [0..255]
            val planeSize = INPUT_SIZE * INPUT_SIZE
            val inputData = FloatArray(3 * planeSize)
            for (i in 0 until planeSize) {
                val p = pixels[i]
                val r = ((p shr 16) and 0xFF).toFloat()
                val g = ((p shr 8) and 0xFF).toFloat()
                val b = (p and 0xFF).toFloat()
                inputData[i] = b
                inputData[planeSize + i] = g
                inputData[2 * planeSize + i] = r
            }

            val inputName = session.inputNames.firstOrNull() ?: return null
            val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            OnnxTensor.createTensor(env, FloatBuffer.wrap(inputData), shape).use { tensor ->
                session.run(mapOf(inputName to tensor)).use { result ->
                    val rawOutput = result[0]?.value ?: return null
                    return when (rawOutput) {
                        is Array<*> -> {
                            val first = rawOutput.firstOrNull()
                            if (first is FloatArray) first.copyOf() else null
                        }
                        is FloatArray -> rawOutput.copyOf()
                        else -> null
                    }
                }
            }
        }
    }

    /**
     * Releases native ONNX Runtime session memory when background scanning completes or
     * when the system reports memory pressure.
     */
    fun releaseSession() {
        synchronized(sessionLock) {
            runCatching { cachedSession?.close() }
            cachedSession = null
            cachedModelId = null
        }
    }

    /**
     * Illumination-normalized multi-region facial descriptor (64-D):
     * Combines a 4x4 grid of normalized local gradient orientation histograms (4 bins per cell)
     * plus zero-mean unit-variance patch luminance statistics.
     * Used strictly as a conservative offline fallback before SFace ONNX is installed.
     */
    fun computeLocalFaceDescriptor(alignedFace: Bitmap): FloatArray {
        val size = 64
        val bmp = if (alignedFace.width == size && alignedFace.height == size) {
            alignedFace
        } else {
            Bitmap.createScaledBitmap(alignedFace, size, size, true)
        }
        val pixels = IntArray(size * size)
        bmp.getPixels(pixels, 0, size, 0, 0, size, size)
        if (bmp !== alignedFace) bmp.recycle()

        // Extract luminance with global zero-mean / unit-variance normalization for lighting robustness
        val gray = FloatArray(size * size)
        var mean = 0.0
        for (i in pixels.indices) {
            val p = pixels[i]
            val luma = 0.299f * ((p shr 16) and 0xFF) +
                0.587f * ((p shr 8) and 0xFF) +
                0.114f * (p and 0xFF)
            gray[i] = luma
            mean += luma
        }
        mean /= gray.size.toDouble()
        var varSum = 0.0
        for (i in gray.indices) {
            val d = gray[i] - mean
            varSum += d * d
        }
        val std = sqrt(max(1.0, varSum / gray.size.toDouble())).toFloat()
        for (i in gray.indices) {
            gray[i] = (gray[i] - mean.toFloat()) / std
        }

        // 4x4 spatial cells x 4 orientation bins = 64 dimensions
        val grid = 4
        val cellSize = size / grid
        val bins = 4
        val descriptor = FloatArray(grid * grid * bins)

        for (cy in 0 until grid) {
            for (cx in 0 until grid) {
                val baseIdx = (cy * grid + cx) * bins
                val y0 = (cy * cellSize).coerceAtLeast(1)
                val y1 = ((cy + 1) * cellSize).coerceAtMost(size - 2)
                val x0 = (cx * cellSize).coerceAtLeast(1)
                val x1 = ((cx + 1) * cellSize).coerceAtMost(size - 2)
                for (y in y0..y1) {
                    val row = y * size
                    for (x in x0..x1) {
                        val gx = gray[row + x + 1] - gray[row + x - 1]
                        val gy = gray[row + size + x] - gray[row - size + x]
                        val mag = sqrt(gx * gx + gy * gy)
                        // Unsigned orientation in [0, pi)
                        val ax = abs(gx)
                        val ay = abs(gy)
                        val bin = when {
                            ax > ay * 2f -> 0 // vertical edge
                            ay > ax * 2f -> 2 // horizontal edge
                            gx * gy >= 0f -> 1 // diagonal /
                            else -> 3          // diagonal \
                        }
                        descriptor[baseIdx + bin] += mag
                    }
                }
            }
        }
        return l2Normalize(descriptor)
    }

    fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) {
            sumSq += v.toDouble() * v.toDouble()
        }
        val norm = sqrt(sumSq).toFloat()
        if (norm < 1e-6f) return vec.copyOf()
        return FloatArray(vec.size) { vec[it] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA * normB)
        if (denom < 1e-8) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }
}

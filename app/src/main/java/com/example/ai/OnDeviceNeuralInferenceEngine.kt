package com.example.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.LiteRtException
import com.google.ai.edge.litert.TensorBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SegmentationMaskResult(
    val width: Int,
    val height: Int,
    val foregroundAlpha: FloatArray,
    val skinAlpha: FloatArray? = null,
    val runtimeLabel: String
)

data class NeuralImageOutput(
    val bitmap: Bitmap,
    val runtimeLabel: String
)

/**
 * Lazy-loading, single-model-at-a-time on-device neural inference runtime.
 * - Uses LiteRT 2.3.0 (`CompiledModel`) with GPU -> XNNPACK CPU automatic fallback.
 * - Uses ONNX Runtime Mobile (`OrtSession`) with XNNPACK / CPU optimization.
 * - Closes native buffers and models immediately after inference to protect device RAM.
 */
object OnDeviceNeuralInferenceEngine {

    private val inferenceMutex = Mutex()
    private val liteRtExecutor = Executors.newSingleThreadExecutor()
    private val liteRtDispatcher = liteRtExecutor.asCoroutineDispatcher()
    private val liteRtEnv by lazy { Environment.create() }
    private val ortEnv by lazy { OrtEnvironment.getEnvironment() }

    private fun buildLiteRtOptions(
        context: Context,
        spec: FreeAiModelSpec,
        accelerator: Accelerator,
        capabilities: DeviceAiCapabilities
    ): CompiledModel.Options {
        return CompiledModel.Options(accelerator).apply {
            if (accelerator == Accelerator.CPU) {
                val cachePrefix = "${spec.id}-"
                val cacheFile = File(context.codeCacheDir, "${cachePrefix}v1.xnnpack_cache")
                context.codeCacheDir.listFiles()?.forEach {
                    if (it.name.startsWith(cachePrefix) && it.name.endsWith(".xnnpack_cache") && it != cacheFile) {
                        it.delete()
                    }
                }
                cpuOptions = CompiledModel.CpuOptions(
                    numThreads = capabilities.tier.recommendedThreads.coerceIn(1, 4),
                    xnnPackFlags = 0x23,
                    xnnPackWeightCachePath = cacheFile.path
                )
            }
        }
    }

    private fun <T> withLiteRtModel(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        capabilities: DeviceAiCapabilities,
        block: (model: CompiledModel, inputs: List<TensorBuffer>, outputs: List<TensorBuffer>, usedGpu: Boolean) -> T
    ): T {
        val preferGpu = capabilities.supportsGpuAccelerator &&
            capabilities.tier != DevicePerformanceTier.BUDGET

        var model: CompiledModel? = null
        var inputs: List<TensorBuffer> = emptyList()
        var outputs: List<TensorBuffer> = emptyList()
        var usedGpu = false

        try {
            if (preferGpu) {
                try {
                    model = CompiledModel.create(
                        modelFile.absolutePath,
                        buildLiteRtOptions(context, spec, Accelerator.GPU, capabilities),
                        liteRtEnv
                    )
                    usedGpu = true
                } catch (_: LiteRtException) {
                    model = null
                    usedGpu = false
                } catch (_: UnsatisfiedLinkError) {
                    model = null
                    usedGpu = false
                }
            }
            if (model == null) {
                model = CompiledModel.create(
                    modelFile.absolutePath,
                    buildLiteRtOptions(context, spec, Accelerator.CPU, capabilities),
                    liteRtEnv
                )
            }
            inputs = model.createInputBuffers()
            outputs = model.createOutputBuffers()
            return block(model, inputs, outputs, usedGpu)
        } finally {
            (inputs + outputs).forEach { runCatching { it.close() } }
            runCatching { model?.close() }
        }
    }

    suspend fun runSegmentationMask(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        capabilities: DeviceAiCapabilities
    ): SegmentationMaskResult? {
        if (!DeviceCapabilityProfiler.hasMemoryHeadroom(context, spec.estimatedRamMb)) {
            return null
        }
        return inferenceMutex.withLock {
            when (spec.id) {
                "u2netp_onnx" -> runU2NetOnnx(modelFile, source, capabilities)
                "selfie_segmenter_fp16" -> runSelfieSegmenterLiteRt(context, spec, modelFile, source, capabilities)
                "deeplab_v3_fp32" -> runDeepLabLiteRt(context, spec, modelFile, source, capabilities)
                "selfie_multiclass_fp32" -> runMulticlassSelfieLiteRt(context, spec, modelFile, source, capabilities)
                else -> null
            }
        }
    }

    private suspend fun runSelfieSegmenterLiteRt(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        capabilities: DeviceAiCapabilities
    ): SegmentationMaskResult? = withContext(liteRtDispatcher) {
        currentCoroutineContext().ensureActive()
        runCatching {
            val side = 256
            val inputFloats = bitmapToRgbFloat01(source, side, side)
            withLiteRtModel(context, spec, modelFile, capabilities) { model, inputs, outputs, usedGpu ->
                inputs[0].writeFloat(inputFloats)
                model.run(inputs, outputs)
                val out = outputs[0].readFloat()
                val fg = FloatArray(side * side)
                when {
                    out.size == side * side -> {
                        for (i in fg.indices) {
                            val v = out[i]
                            fg[i] = if (v in 0f..1f) v else sigmoid(v)
                        }
                    }
                    out.size >= side * side * 2 -> {
                        for (i in fg.indices) {
                            val bgLogit = out[i * 2]
                            val fgLogit = out[i * 2 + 1]
                            val eBg = exp(bgLogit.toDouble())
                            val eFg = exp(fgLogit.toDouble())
                            fg[i] = (eFg / (eBg + eFg)).toFloat().coerceIn(0f, 1f)
                        }
                    }
                }
                val accelTag = if (usedGpu) "LiteRT GPU" else "LiteRT CPU"
                SegmentationMaskResult(side, side, fg, runtimeLabel = "${spec.name} ($accelTag)")
            }
        }.getOrNull()
    }

    private suspend fun runDeepLabLiteRt(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        capabilities: DeviceAiCapabilities
    ): SegmentationMaskResult? = withContext(liteRtDispatcher) {
        currentCoroutineContext().ensureActive()
        runCatching {
            val side = 257
            val inputFloats = bitmapToRgbFloatNeg1To1(source, side, side)
            withLiteRtModel(context, spec, modelFile, capabilities) { model, inputs, outputs, usedGpu ->
                inputs[0].writeFloat(inputFloats)
                model.run(inputs, outputs)
                val logits = outputs[0].readFloat()
                val totalPixels = side * side
                val classes = (logits.size / totalPixels).coerceAtLeast(1)
                val fg = FloatArray(totalPixels)
                for (i in 0 until totalPixels) {
                    val base = i * classes
                    var maxVal = logits[base]
                    for (c in 1 until classes) {
                        if (logits[base + c] > maxVal) maxVal = logits[base + c]
                    }
                    var sumExp = 0.0
                    var bgExp = 0.0
                    for (c in 0 until classes) {
                        val e = exp((logits[base + c] - maxVal).toDouble())
                        sumExp += e
                        if (c == 0) bgExp = e
                    }
                    val bgProb = (bgExp / sumExp).toFloat().coerceIn(0f, 1f)
                    fg[i] = (1f - bgProb).coerceIn(0f, 1f)
                }
                val accelTag = if (usedGpu) "LiteRT GPU" else "LiteRT CPU"
                SegmentationMaskResult(side, side, fg, runtimeLabel = "${spec.name} ($accelTag)")
            }
        }.getOrNull()
    }

    private suspend fun runMulticlassSelfieLiteRt(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        capabilities: DeviceAiCapabilities
    ): SegmentationMaskResult? = withContext(liteRtDispatcher) {
        currentCoroutineContext().ensureActive()
        runCatching {
            val side = 256
            val inputFloats = bitmapToRgbFloat01(source, side, side)
            withLiteRtModel(context, spec, modelFile, capabilities) { model, inputs, outputs, usedGpu ->
                inputs[0].writeFloat(inputFloats)
                model.run(inputs, outputs)
                val logits = outputs[0].readFloat()
                val totalPixels = side * side
                val classes = (logits.size / totalPixels).coerceAtLeast(6)
                val fg = FloatArray(totalPixels)
                val skin = FloatArray(totalPixels)
                for (i in 0 until totalPixels) {
                    val base = i * classes
                    var maxVal = logits[base]
                    for (c in 1 until classes) {
                        if (logits[base + c] > maxVal) maxVal = logits[base + c]
                    }
                    var sumExp = 0.0
                    var bgExp = 0.0
                    var skinExp = 0.0
                    for (c in 0 until classes) {
                        val e = exp((logits[base + c] - maxVal).toDouble())
                        sumExp += e
                        if (c == 0) bgExp = e
                        // Class 2 = body skin, Class 3 = face skin
                        if (c == 2 || c == 3) skinExp += e
                    }
                    fg[i] = (1f - (bgExp / sumExp).toFloat()).coerceIn(0f, 1f)
                    skin[i] = (skinExp / sumExp).toFloat().coerceIn(0f, 1f)
                }
                val accelTag = if (usedGpu) "LiteRT GPU" else "LiteRT CPU"
                SegmentationMaskResult(side, side, fg, skinAlpha = skin, runtimeLabel = "${spec.name} ($accelTag)")
            }
        }.getOrNull()
    }

    private suspend fun runU2NetOnnx(
        modelFile: File,
        source: Bitmap,
        capabilities: DeviceAiCapabilities
    ): SegmentationMaskResult? = withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()
        val side = 320
        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        val scaled = Bitmap.createScaledBitmap(source, side, side, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888) scaled else scaled.copy(Bitmap.Config.ARGB_8888, false)
        if (argb !== scaled) scaled.recycle()

        val px = IntArray(side * side)
        argb.getPixels(px, 0, side, 0, 0, side, side)
        argb.recycle()

        val nchw = FloatArray(3 * side * side)
        val planeSize = side * side
        for (i in 0 until planeSize) {
            val c = px[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            nchw[i] = (r - mean[0]) / std[0]
            nchw[planeSize + i] = (g - mean[1]) / std[1]
            nchw[planeSize * 2 + i] = (b - mean[2]) / std[2]
        }

        val sessionOpts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(capabilities.tier.recommendedThreads.coerceIn(1, 4))
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        return@withContext runCatching {
            ortEnv.createSession(modelFile.absolutePath, sessionOpts).use { session ->
                val inputName = session.inputNames.firstOrNull() ?: return@runCatching null
                val shape = longArrayOf(1L, 3L, side.toLong(), side.toLong())
                OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nchw), shape).use { inputTensor ->
                    session.run(mapOf(inputName to inputTensor)).use { results ->
                        val outVal = results[0].value
                        val rawMask = flattenOnnxMask(outVal, side * side) ?: return@runCatching null
                        var minV = Float.MAX_VALUE
                        var maxV = -Float.MAX_VALUE
                        for (v in rawMask) {
                            if (v < minV) minV = v
                            if (v > maxV) maxV = v
                        }
                        val span = (maxV - minV).coerceAtLeast(1e-5f)
                        val normalized = FloatArray(rawMask.size) { idx ->
                            ((rawMask[idx] - minV) / span).coerceIn(0f, 1f)
                        }
                        SegmentationMaskResult(side, side, normalized, runtimeLabel = "U²-Net-p (ONNX Runtime)")
                    }
                }
            }
        }.getOrNull().also {
            sessionOpts.close()
        }
    }

    suspend fun runZeroDceEnhancement(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        intensity: Float,
        capabilities: DeviceAiCapabilities
    ): NeuralImageOutput? {
        if (!DeviceCapabilityProfiler.hasMemoryHeadroom(context, spec.estimatedRamMb)) return null
        return inferenceMutex.withLock {
            withContext(liteRtDispatcher) {
                currentCoroutineContext().ensureActive()
                runCatching {
                    val netSide = 512
                    val netInput = bitmapToRgbFloat01(source, netSide, netSide)
                    withLiteRtModel(context, spec, modelFile, capabilities) { model, inputs, outputs, usedGpu ->
                        inputs[0].writeFloat(netInput)
                        model.run(inputs, outputs)
                        val enhancedNet = outputs[0].readFloat()
                        if (enhancedNet.size < netSide * netSide * 3) return@withLiteRtModel null

                        // Compute per-pixel RGB illumination gain ratios from the 512x512 curve map
                        // and apply smoothly onto the original full-resolution bitmap so crispness is 100% preserved.
                        val gainMap = FloatArray(netSide * netSide * 3)
                        for (i in 0 until netSide * netSide) {
                            val base = i * 3
                            for (ch in 0..2) {
                                val srcV = netInput[base + ch].coerceAtLeast(0.015f)
                                val dstV = enhancedNet[base + ch].coerceIn(0f, 1f)
                                gainMap[base + ch] = (dstV / srcV).coerceIn(0.65f, 3.2f)
                            }
                        }

                        val w = source.width
                        val h = source.height
                        val pixels = IntArray(w * h)
                        source.getPixels(pixels, 0, w, 0, 0, w, h)
                        val t = intensity.coerceIn(0f, 1f)
                        for (y in 0 until h) {
                            val gy = (y.toFloat() / max(1, h - 1)) * (netSide - 1)
                            val y0 = gy.toInt().coerceIn(0, netSide - 1)
                            val y1 = (y0 + 1).coerceAtMost(netSide - 1)
                            val fy = gy - y0
                            for (x in 0 until w) {
                                val gx = (x.toFloat() / max(1, w - 1)) * (netSide - 1)
                                val x0 = gx.toInt().coerceIn(0, netSide - 1)
                                val x1 = (x0 + 1).coerceAtMost(netSide - 1)
                                val fx = gx - x0

                                val idx00 = (y0 * netSide + x0) * 3
                                val idx10 = (y0 * netSide + x1) * 3
                                val idx01 = (y1 * netSide + x0) * 3
                                val idx11 = (y1 * netSide + x1) * 3

                                val gR = bilerp(gainMap[idx00], gainMap[idx10], gainMap[idx01], gainMap[idx11], fx, fy)
                                val gG = bilerp(gainMap[idx00 + 1], gainMap[idx10 + 1], gainMap[idx01 + 1], gainMap[idx11 + 1], fx, fy)
                                val gB = bilerp(gainMap[idx00 + 2], gainMap[idx10 + 2], gainMap[idx01 + 2], gainMap[idx11 + 2], fx, fy)

                                val p = pixels[y * w + x]
                                val r = (Color.red(p) * (1f + (gR - 1f) * t)).toInt().coerceIn(0, 255)
                                val g = (Color.green(p) * (1f + (gG - 1f) * t)).toInt().coerceIn(0, 255)
                                val b = (Color.blue(p) * (1f + (gB - 1f) * t)).toInt().coerceIn(0, 255)
                                pixels[y * w + x] = Color.argb(Color.alpha(p), r, g, b)
                            }
                        }
                        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        out.setPixels(pixels, 0, w, 0, 0, w, h)
                        val accel = if (usedGpu) "LiteRT GPU" else "LiteRT CPU"
                        NeuralImageOutput(out, "${spec.name} ($accel)")
                    }
                }.getOrNull()
            }
        }
    }

    /**
     * Tiled Real-ESRGAN ONNX upscaler with cancellation + progress + safe output dimension capping.
     */
    suspend fun runRealEsrganTiled(
        context: Context,
        spec: FreeAiModelSpec,
        modelFile: File,
        source: Bitmap,
        targetScaleFactor: Int,
        capabilities: DeviceAiCapabilities,
        onProgress: ((Float) -> Unit)? = null
    ): NeuralImageOutput? {
        if (!DeviceCapabilityProfiler.hasMemoryHeadroom(context, spec.estimatedRamMb)) return null
        return inferenceMutex.withLock {
            withContext(Dispatchers.Default) {
                currentCoroutineContext().ensureActive()
                val sessionOpts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(capabilities.tier.recommendedThreads.coerceIn(1, 4))
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                try {
                    ortEnv.createSession(modelFile.absolutePath, sessionOpts).use { session ->
                        val inputName = session.inputNames.firstOrNull() ?: return@withContext null
                        val modelScale = 4
                        val tileSize = if (capabilities.tier == DevicePerformanceTier.FLAGSHIP) 128 else 96
                        val overlap = 8

                        // Bound input size so 4x output never exceeds device tier ceiling
                        val maxPixels = capabilities.tier.maxUpscalePixels
                        val desiredOutPixels = source.width.toLong() * modelScale * source.height.toLong() * modelScale
                        val workBitmap = if (desiredOutPixels > maxPixels) {
                            val shrink = kotlin.math.sqrt(maxPixels.toDouble() / desiredOutPixels.toDouble())
                            val sw = (source.width * shrink).roundToInt().coerceAtLeast(64)
                            val sh = (source.height * shrink).roundToInt().coerceAtLeast(64)
                            Bitmap.createScaledBitmap(source, sw, sh, true)
                        } else {
                            source
                        }

                        val w = workBitmap.width
                        val h = workBitmap.height
                        val outW = w * modelScale
                        val outH = h * modelScale
                        val srcPx = IntArray(w * h)
                        workBitmap.getPixels(srcPx, 0, w, 0, 0, w, h)
                        if (workBitmap !== source) workBitmap.recycle()

                        val outPx = IntArray(outW * outH)
                        val step = (tileSize - overlap * 2).coerceAtLeast(32)
                        val cols = ((w + step - 1) / step).coerceAtLeast(1)
                        val rows = ((h + step - 1) / step).coerceAtLeast(1)
                        val totalTiles = cols * rows
                        var doneTiles = 0

                        for (ry in 0 until rows) {
                            for (rx in 0 until cols) {
                                currentCoroutineContext().ensureActive()
                                val xStart = (rx * step - overlap).coerceIn(0, (w - tileSize).coerceAtLeast(0))
                                val yStart = (ry * step - overlap).coerceIn(0, (h - tileSize).coerceAtLeast(0))
                                val tw = min(tileSize, w - xStart)
                                val th = min(tileSize, h - yStart)

                                val tileBuf = FloatArray(3 * tw * th)
                                val plane = tw * th
                                for (ty in 0 until th) {
                                    for (tx in 0 until tw) {
                                        val p = srcPx[(yStart + ty) * w + (xStart + tx)]
                                        val idx = ty * tw + tx
                                        tileBuf[idx] = ((p shr 16) and 0xFF) / 255f
                                        tileBuf[plane + idx] = ((p shr 8) and 0xFF) / 255f
                                        tileBuf[plane * 2 + idx] = (p and 0xFF) / 255f
                                    }
                                }

                                val shape = longArrayOf(1L, 3L, th.toLong(), tw.toLong())
                                OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(tileBuf), shape).use { tensor ->
                                    session.run(mapOf(inputName to tensor)).use { res ->
                                        val outCh = flattenOnnxRgbOut(res[0].value, tw * modelScale, th * modelScale)
                                            ?: return@withContext null
                                        val oTw = tw * modelScale
                                        val oTh = th * modelScale
                                        val oPlane = oTw * oTh
                                        for (oy in 0 until oTh) {
                                            val gy = yStart * modelScale + oy
                                            if (gy >= outH) continue
                                            for (ox in 0 until oTw) {
                                                val gx = xStart * modelScale + ox
                                                if (gx >= outW) continue
                                                val i = oy * oTw + ox
                                                val r = (outCh[i] * 255f).roundToInt().coerceIn(0, 255)
                                                val g = (outCh[oPlane + i] * 255f).roundToInt().coerceIn(0, 255)
                                                val b = (outCh[oPlane * 2 + i] * 255f).roundToInt().coerceIn(0, 255)
                                                outPx[gy * outW + gx] = Color.argb(255, r, g, b)
                                            }
                                        }
                                    }
                                }
                                doneTiles++
                                onProgress?.invoke(doneTiles.toFloat() / totalTiles.toFloat())
                            }
                        }

                        val fullOut = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                        fullOut.setPixels(outPx, 0, outW, 0, 0, outW, outH)
                        val finalBmp = if (targetScaleFactor == 2) {
                            val finalW = (outW / 2).coerceAtLeast(source.width)
                            val finalH = (outH / 2).coerceAtLeast(source.height)
                            val scaled2x = Bitmap.createScaledBitmap(fullOut, finalW, finalH, true)
                            if (scaled2x !== fullOut) fullOut.recycle()
                            scaled2x
                        } else {
                            fullOut
                        }
                        NeuralImageOutput(finalBmp, "Real-ESRGAN (ONNX Runtime)")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } finally {
                    sessionOpts.close()
                }
            }
        }
    }

    private fun bitmapToRgbFloat01(source: Bitmap, width: Int, height: Int): FloatArray {
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888) scaled else scaled.copy(Bitmap.Config.ARGB_8888, false)
        if (argb !== scaled) scaled.recycle()

        val px = IntArray(width * height)
        argb.getPixels(px, 0, width, 0, 0, width, height)
        argb.recycle()

        val out = FloatArray(width * height * 3)
        for (i in px.indices) {
            val c = px[i]
            out[i * 3] = ((c shr 16) and 0xFF) / 255f
            out[i * 3 + 1] = ((c shr 8) and 0xFF) / 255f
            out[i * 3 + 2] = (c and 0xFF) / 255f
        }
        return out
    }

    private fun bitmapToRgbFloatNeg1To1(source: Bitmap, width: Int, height: Int): FloatArray {
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888) scaled else scaled.copy(Bitmap.Config.ARGB_8888, false)
        if (argb !== scaled) scaled.recycle()

        val px = IntArray(width * height)
        argb.getPixels(px, 0, width, 0, 0, width, height)
        argb.recycle()

        val out = FloatArray(width * height * 3)
        for (i in px.indices) {
            val c = px[i]
            out[i * 3] = (((c shr 16) and 0xFF) / 127.5f) - 1f
            out[i * 3 + 1] = (((c shr 8) and 0xFF) / 127.5f) - 1f
            out[i * 3 + 2] = ((c and 0xFF) / 127.5f) - 1f
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun flattenOnnxMask(value: Any?, expectedLen: Int): FloatArray? {
        return when (value) {
            is Array<*> -> {
                val batch0 = value.firstOrNull() as? Array<*> ?: return null
                val ch0 = batch0.firstOrNull() as? Array<*> ?: return null
                val h = ch0.size
                val firstRow = ch0.firstOrNull() as? FloatArray ?: return null
                val w = firstRow.size
                val out = FloatArray(h * w)
                for (y in 0 until h) {
                    val row = ch0[y] as FloatArray
                    System.arraycopy(row, 0, out, y * w, w)
                }
                if (out.size == expectedLen) out else null
            }
            is FloatArray -> if (value.size == expectedLen) value else null
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun flattenOnnxRgbOut(value: Any?, w: Int, h: Int): FloatArray? {
        val batch0 = (value as? Array<*>)?.firstOrNull() as? Array<*> ?: return null
        if (batch0.size < 3) return null
        val plane = w * h
        val out = FloatArray(3 * plane)
        for (c in 0..2) {
            val ch = batch0[c] as? Array<*> ?: return null
            if (ch.size < h) return null
            for (y in 0 until h) {
                val row = ch[y] as? FloatArray ?: return null
                System.arraycopy(row, 0, out, c * plane + y * w, min(w, row.size))
            }
        }
        return out
    }

    private fun bilerp(v00: Float, v10: Float, v01: Float, v11: Float, fx: Float, fy: Float): Float {
        val top = v00 * (1f - fx) + v10 * fx
        val bot = v01 * (1f - fx) + v11 * fx
        return top * (1f - fy) + bot * fy
    }

    private fun sigmoid(x: Float): Float = (1f / (1f + exp(-x.toDouble()).toFloat()))
}

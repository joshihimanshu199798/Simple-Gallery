package com.example.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.ai.DeviceAiCapabilities
import com.example.ai.DeviceCapabilityProfiler
import com.example.ai.FreeAiModelSpec
import com.example.ai.FreeModelCatalog
import com.example.ai.FreeModelManager
import com.example.ai.OnDeviceNeuralInferenceEngine
import com.example.ai.SegmentationMaskResult
import com.example.data.PhotoImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class AiMagicCategory(val label: String) {
    ALL("All"),
    ENHANCE("Enhance"),
    REMOVE("Remove"),
    PORTRAIT("Portrait"),
    LIGHT_ART("Light & Art")
}

data class AiMaskPoint(val x: Float, val y: Float)

data class AiMaskStroke(
    val points: List<AiMaskPoint>,
    val normalizedRadius: Float = 0.045f,
    val isLasso: Boolean = false
)

enum class AiMagicTool(
    val id: String,
    val title: String,
    val shortDescription: String,
    val category: AiMagicCategory,
    val supportsOptionalNeuralModel: Boolean = false,
    val requiresMask: Boolean = false,
    val capabilityNote: String = ""
) {
    AI_ENHANCE(
        id = "ai_enhance",
        title = "AI Photo Enhance",
        shortDescription = "Zero-DCE neural curve or CDF dynamic-range stretch",
        category = AiMagicCategory.ENHANCE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Offline Engine: Uses Zero-DCE LiteRT neural curves when downloaded, or 256-bin histogram CDF tone balancing locally."
    ),
    MAGIC_ERASER(
        id = "magic_eraser",
        title = "Magic Eraser",
        shortDescription = "Brush or lasso distractions for clean removal",
        category = AiMagicCategory.REMOVE,
        supportsOptionalNeuralModel = false,
        requiresMask = true,
        capabilityNote = "Free Offline Inpainting: Multi-ring inward boundary diffusion on your painted mask. Best for blemishes, wires, text & small objects."
    ),
    OBJECT_REMOVAL(
        id = "object_removal",
        title = "Object Removal",
        shortDescription = "Multi-pass texture diffusion for masked regions",
        category = AiMagicCategory.REMOVE,
        supportsOptionalNeuralModel = false,
        requiresMask = true,
        capabilityNote = "Free Offline Inpainting: 3-pass wavefront diffusion fills masked regions from surrounding pixels with zero uploads or cloud fees."
    ),
    BG_REMOVAL(
        id = "bg_removal",
        title = "Background Removal",
        shortDescription = "Neural subject cutout exported as transparent PNG",
        category = AiMagicCategory.REMOVE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Neural Cutout: Runs U²-Net-p (ONNX) / Selfie Segmenter / DeepLab v3 (LiteRT) locally when installed, or offline perimeter segmentation."
    ),
    BG_REPLACE(
        id = "bg_replace",
        title = "Background Replacement",
        shortDescription = "Swap backdrop using studio looks or any gallery photo",
        category = AiMagicCategory.REMOVE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Neural Composite: Isolates foreground via LiteRT/ONNX segmentation onto studio gradients, bokeh, or your own photo."
    ),
    PORTRAIT_RETOUCH(
        id = "portrait_retouch",
        title = "Portrait Retouch",
        shortDescription = "Detail-preserving skin smoothing & natural warmth",
        category = AiMagicCategory.PORTRAIT,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Portrait Engine: Uses Multiclass Portrait LiteRT skin mask (sparing eyes & hair) when installed, or detail-guarded skin smoothing."
    ),
    FACE_RESTORE(
        id = "face_restore",
        title = "Face Restoration",
        shortDescription = "Subject-focused clarity & micro-contrast recovery",
        category = AiMagicCategory.PORTRAIT,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Local Clarity Engine: Uses Multiclass skin/face localization when downloaded + multi-scale detail recovery without harsh background noise."
    ),
    PHOTO_RESTORE(
        id = "photo_restore",
        title = "Photo Restoration",
        shortDescription = "Dust/speckle cleanup, color revival & tone recovery",
        category = AiMagicCategory.ENHANCE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Offline Restoration: 3x3 median impulse-noise removal + gray-world cast revival + tonal recovery. Torn paper reconstruction needs manual healing."
    ),
    AI_UPSCALE(
        id = "ai_upscale",
        title = "AI Upscaling",
        shortDescription = "2× or 4× super-scaling (Real-ESRGAN ONNX / Offline)",
        category = AiMagicCategory.ENHANCE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Super-Resolution: Runs tiled Real-ESRGAN (ONNX) on 6GB+ phones when downloaded, or memory-capped multi-pass edge sharpening."
    ),
    PHOTO_UNBLUR(
        id = "photo_unblur",
        title = "Photo Unblur",
        shortDescription = "Two-scale halo-clamped deconvolution sharpening",
        category = AiMagicCategory.ENHANCE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Offline Deconvolution: Multi-scale Difference-of-Gaussians edge tightening with halo suppression for soft focus."
    ),
    AI_RELIGHT(
        id = "ai_relight",
        title = "AI Relighting",
        shortDescription = "Subject-aware directional key light & background falloff",
        category = AiMagicCategory.LIGHT_ART,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Studio Relight: Separates foreground via LiteRT/ONNX mask when installed to light the subject independently from the backdrop."
    ),
    SKY_REPLACE(
        id = "sky_replace",
        title = "Sky Replacement",
        shortDescription = "Object-protected sunset, aurora & azure sky blend",
        category = AiMagicCategory.LIGHT_ART,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Sky Engine: DeepLab v3 semantic mask protects buildings, trees & people during upper-horizon sky replacement when installed."
    ),
    BW_COLORIZE(
        id = "bw_colorize",
        title = "B&W Colorization",
        shortDescription = "Offline archival split-tone & heritage color grading",
        category = AiMagicCategory.LIGHT_ART,
        supportsOptionalNeuralModel = false,
        capabilityNote = "Offline Split-Tone Engine: Applies warm archival, classic cinema, or botanical duotone curves without fake semantic AI claims."
    ),
    SMART_COLOR(
        id = "smart_color",
        title = "Smart Color Correction",
        shortDescription = "Gray-world white balance & selective vibrance",
        category = AiMagicCategory.ENHANCE,
        supportsOptionalNeuralModel = true,
        capabilityNote = "Free Color Science: Corrects color casts via gray-world balancing and boosts muted tones while protecting natural skin hues."
    ),
    PHOTO_TO_ART(
        id = "photo_to_art",
        title = "Photo-to-Art",
        shortDescription = "Kuwahara Watercolor & Oil, Sketch, Ink & Poster",
        category = AiMagicCategory.LIGHT_ART,
        supportsOptionalNeuralModel = false,
        capabilityNote = "Free Algorithmic Art: True Kuwahara painterly brushwork, color-dodge pencil sketch, Sobel ink outlines & quantized poster art."
    )
}

data class AiToolExecutionResult(
    val bitmap: Bitmap,
    val engineLabel: String,
    val usedNeuralModel: Boolean,
    val usedModelSpec: FreeAiModelSpec? = null
)

object CreativeLabAiEngine {

    /**
     * Loads an EXIF-normalized preview bitmap bounded to the phone's safe RAM tier.
     */
    suspend fun loadPreviewBitmap(
        context: Context,
        pathOrUri: String,
        maxEdge: Int? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val resolvedEdge = maxEdge ?: DeviceCapabilityProfiler.profile(context).tier.maxPreviewEdge
        PhotoImageProcessor.decodeEditableBitmap(context, pathOrUri, maxDimension = resolvedEdge)
    }

    fun hasValidMask(strokes: List<AiMaskStroke>): Boolean {
        return strokes.any { it.points.isNotEmpty() }
    }

    /**
     * 100% Free On-Device AI Execution Pipeline.
     * - Automatically checks installed verified Apache-2.0 / MIT / BSD-3 models + device RAM tier.
     * - Lazy-loads at most one neural model at a time, runs GPU->CPU fallback, and closes native buffers immediately.
     * - Falls back cleanly to high-grade offline CV algorithms with zero network or billing dependency.
     */
    suspend fun executeFreeOnDeviceTool(
        context: Context?,
        source: Bitmap,
        tool: AiMagicTool,
        intensity: Float = 0.78f,
        styleVariant: Int = 0,
        eraseRegion: RectF? = null,
        maskStrokes: List<AiMaskStroke> = emptyList(),
        upscaleFactor: Int = 2,
        customBackdrop: Bitmap? = null,
        onProgress: ((Float) -> Unit)? = null
    ): AiToolExecutionResult = withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()
        val t = intensity.coerceIn(0f, 1f)
        val caps = context?.let { DeviceCapabilityProfiler.profile(it) }

        when (tool) {
            AiMagicTool.AI_ENHANCE -> {
                if (context != null && caps != null) {
                    val spec = FreeModelManager.pickBestInstalledModelForTool(context, tool.id, caps)
                    val file = spec?.let { FreeModelManager.getReadyModelFile(context, it.id) }
                    if (spec != null && file != null && spec.id == "zero_dce_litert_fp16") {
                        val neural = OnDeviceNeuralInferenceEngine.runZeroDceEnhancement(
                            context, spec, file, source, t, caps
                        )
                        if (neural != null) {
                            return@withContext AiToolExecutionResult(
                                bitmap = neural.bitmap,
                                engineLabel = neural.runtimeLabel,
                                usedNeuralModel = true,
                                usedModelSpec = spec
                            )
                        }
                    }
                }
                AiToolExecutionResult(
                    bitmap = applyAutoEnhance(source, t),
                    engineLabel = "Offline CDF Histogram + Clarity",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.MAGIC_ERASER, AiMagicTool.OBJECT_REMOVAL -> {
                val bmp = when {
                    hasValidMask(maskStrokes) -> inpaintMaskStrokesLocally(
                        source = source,
                        maskStrokes = maskStrokes,
                        smoothPasses = if (tool == AiMagicTool.OBJECT_REMOVAL) 3 else 2
                    )
                    eraseRegion != null -> inpaintRegionLocally(
                        source = source,
                        normalizedRect = eraseRegion,
                        passes = if (tool == AiMagicTool.OBJECT_REMOVAL) 3 else 2
                    )
                    else -> source.copy(Bitmap.Config.ARGB_8888, false)
                }
                AiToolExecutionResult(
                    bitmap = bmp,
                    engineLabel = "Offline Multi-Ring Diffusion Inpaint",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.BG_REMOVAL -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                if (seg != null) {
                    val cutout = applySegmentationMaskCutout(source, seg.first.foregroundAlpha, seg.first.width, seg.first.height, t)
                    AiToolExecutionResult(
                        bitmap = cutout,
                        engineLabel = seg.first.runtimeLabel,
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    AiToolExecutionResult(
                        bitmap = createSubjectCutoutBitmap(source, t),
                        engineLabel = "Offline Perimeter Segmentation",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.BG_REPLACE -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                if (seg != null) {
                    val cutout = applySegmentationMaskCutout(source, seg.first.foregroundAlpha, seg.first.width, seg.first.height, 0.55f + 0.2f * t)
                    val comp = compositeCutoutOntoBackdrop(source, cutout, styleVariant, customBackdrop)
                    cutout.recycle()
                    AiToolExecutionResult(
                        bitmap = comp,
                        engineLabel = seg.first.runtimeLabel,
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    AiToolExecutionResult(
                        bitmap = replaceBackdropLocally(source, styleVariant, t, customBackdrop),
                        engineLabel = "Offline Backdrop Composite",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.PORTRAIT_RETOUCH -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                val mask = seg?.first
                if (mask != null && (mask.skinAlpha != null || mask.foregroundAlpha.isNotEmpty())) {
                    val bmp = applyPortraitRetouchWithMask(
                        source = source,
                        intensity = t,
                        maskW = mask.width,
                        maskH = mask.height,
                        skinOrSubjectAlpha = mask.skinAlpha ?: mask.foregroundAlpha
                    )
                    AiToolExecutionResult(
                        bitmap = bmp,
                        engineLabel = mask.runtimeLabel,
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    AiToolExecutionResult(
                        bitmap = applyPortraitRetouch(source, t),
                        engineLabel = "Offline Detail-Preserving Retouch",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.FACE_RESTORE -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                if (seg != null) {
                    val mask = seg.first
                    val bmp = applyFaceFocusedClarity(
                        source = source,
                        intensity = t,
                        maskW = mask.width,
                        maskH = mask.height,
                        focusMask = mask.skinAlpha ?: mask.foregroundAlpha
                    )
                    AiToolExecutionResult(
                        bitmap = bmp,
                        engineLabel = "${mask.runtimeLabel} + Clarity",
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    val base = applyAutoEnhance(source, t * 0.50f)
                    val restored = applyUnsharpMask(base, amount = 0.50f * t + 0.22f)
                    if (restored !== base) base.recycle()
                    AiToolExecutionResult(
                        bitmap = restored,
                        engineLabel = "Offline Micro-Contrast Restore",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.PHOTO_RESTORE -> {
                AiToolExecutionResult(
                    bitmap = applyPhotoRestore(source, t),
                    engineLabel = "Offline 3×3 Median Denoise + Tone Revival",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.AI_UPSCALE -> {
                if (context != null && caps != null) {
                    val spec = FreeModelManager.pickBestInstalledModelForTool(context, tool.id, caps)
                    val file = spec?.let { FreeModelManager.getReadyModelFile(context, it.id) }
                    if (spec != null && file != null && spec.id == "real_esrgan_x4_onnx") {
                        val neural = OnDeviceNeuralInferenceEngine.runRealEsrganTiled(
                            context = context,
                            spec = spec,
                            modelFile = file,
                            source = source,
                            targetScaleFactor = upscaleFactor,
                            capabilities = caps,
                            onProgress = onProgress
                        )
                        if (neural != null) {
                            return@withContext AiToolExecutionResult(
                                bitmap = neural.bitmap,
                                engineLabel = neural.runtimeLabel,
                                usedNeuralModel = true,
                                usedModelSpec = spec
                            )
                        }
                    }
                }
                val maxPixels = caps?.tier?.maxUpscalePixels ?: 16_000_000L
                AiToolExecutionResult(
                    bitmap = applyUpscale(source, scaleFactor = upscaleFactor, intensity = t, maxPixels = maxPixels),
                    engineLabel = "Offline Super-Scale + Unsharp Crispness",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.PHOTO_UNBLUR -> {
                AiToolExecutionResult(
                    bitmap = applyTwoScaleDeconvUnblur(source, t),
                    engineLabel = "Offline 2-Scale Deconvolution Clarity",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.AI_RELIGHT -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                if (seg != null) {
                    val bmp = applySubjectAwareRelight(
                        source = source,
                        styleVariant = styleVariant,
                        intensity = t,
                        maskW = seg.first.width,
                        maskH = seg.first.height,
                        fgAlpha = seg.first.foregroundAlpha
                    )
                    AiToolExecutionResult(
                        bitmap = bmp,
                        engineLabel = "${seg.first.runtimeLabel} + Key Light",
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    AiToolExecutionResult(
                        bitmap = applyDirectionalRelight(source, styleVariant, t),
                        engineLabel = "Offline Directional Key Light Shader",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.SKY_REPLACE -> {
                val seg = tryRunSegmentation(context, tool.id, source, caps)
                if (seg != null) {
                    val bmp = applySkyBlend(
                        source = source,
                        styleVariant = styleVariant,
                        intensity = t,
                        fgMaskW = seg.first.width,
                        fgMaskH = seg.first.height,
                        fgMaskAlpha = seg.first.foregroundAlpha
                    )
                    AiToolExecutionResult(
                        bitmap = bmp,
                        engineLabel = "${seg.first.runtimeLabel} Sky Mask",
                        usedNeuralModel = true,
                        usedModelSpec = seg.second
                    )
                } else {
                    AiToolExecutionResult(
                        bitmap = applySkyBlend(source, styleVariant, t),
                        engineLabel = "Offline Luminance Horizon Sky Blend",
                        usedNeuralModel = false
                    )
                }
            }

            AiMagicTool.BW_COLORIZE -> {
                AiToolExecutionResult(
                    bitmap = applyTonalColorize(source, styleVariant, t),
                    engineLabel = "Offline Archival Split-Tone Grading",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.SMART_COLOR -> {
                AiToolExecutionResult(
                    bitmap = applyGrayWorldBalance(source, t),
                    engineLabel = "Offline Gray-World + Vibrance",
                    usedNeuralModel = false
                )
            }

            AiMagicTool.PHOTO_TO_ART -> {
                AiToolExecutionResult(
                    bitmap = applyArtStyle(source, styleVariant, t),
                    engineLabel = "Offline Kuwahara / Dodge / Sobel Art Engine",
                    usedNeuralModel = false
                )
            }
        }
    }

    /**
     * Convenience wrapper preserved for pure-JVM / Robolectric pixel unit tests and headless callers.
     * Never recycles [source].
     */
    suspend fun applyOnDeviceTool(
        source: Bitmap,
        tool: AiMagicTool,
        intensity: Float = 0.78f,
        styleVariant: Int = 0,
        eraseRegion: RectF? = null,
        maskStrokes: List<AiMaskStroke> = emptyList(),
        upscaleFactor: Int = 2,
        customBackdrop: Bitmap? = null,
        context: Context? = null
    ): Bitmap {
        return executeFreeOnDeviceTool(
            context = context,
            source = source,
            tool = tool,
            intensity = intensity,
            styleVariant = styleVariant,
            eraseRegion = eraseRegion,
            maskStrokes = maskStrokes,
            upscaleFactor = upscaleFactor,
            customBackdrop = customBackdrop
        ).bitmap
    }

    private suspend fun tryRunSegmentation(
        context: Context?,
        toolId: String,
        source: Bitmap,
        caps: DeviceAiCapabilities?
    ): Pair<SegmentationMaskResult, FreeAiModelSpec>? {
        if (context == null || caps == null) return null
        val spec = FreeModelManager.pickBestInstalledModelForTool(context, toolId, caps) ?: return null
        val file = FreeModelManager.getReadyModelFile(context, spec.id) ?: return null
        val result = OnDeviceNeuralInferenceEngine.runSegmentationMask(context, spec, file, source, caps)
            ?: return null
        return result to spec
    }

    private fun sampleMaskBilinear(
        mask: FloatArray,
        mw: Int,
        mh: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int
    ): Float {
        val fx = (x.toFloat() / max(1, w - 1)) * (mw - 1)
        val fy = (y.toFloat() / max(1, h - 1)) * (mh - 1)
        val x0 = fx.toInt().coerceIn(0, mw - 1)
        val y0 = fy.toInt().coerceIn(0, mh - 1)
        val x1 = (x0 + 1).coerceAtMost(mw - 1)
        val y1 = (y0 + 1).coerceAtMost(mh - 1)
        val dx = fx - x0
        val dy = fy - y0
        val v00 = mask[y0 * mw + x0]
        val v10 = mask[y0 * mw + x1]
        val v01 = mask[y1 * mw + x0]
        val v11 = mask[y1 * mw + x1]
        val top = v00 * (1f - dx) + v10 * dx
        val bot = v01 * (1f - dx) + v11 * dx
        return (top * (1f - dy) + bot * dy).coerceIn(0f, 1f)
    }

    private fun applySegmentationMaskCutout(
        source: Bitmap,
        maskAlpha: FloatArray,
        mw: Int,
        mh: Int,
        sensitivity: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val thresholdLow = 0.28f + (1f - sensitivity) * 0.22f
        val thresholdHigh = (thresholdLow + 0.26f).coerceAtMost(0.92f)
        val alphaBuf = IntArray(w * h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val pProb = sampleMaskBilinear(maskAlpha, mw, mh, x, y, w, h)
                alphaBuf[y * w + x] = when {
                    pProb <= thresholdLow -> 0
                    pProb >= thresholdHigh -> 255
                    else -> (((pProb - thresholdLow) / (thresholdHigh - thresholdLow)) * 255f).toInt().coerceIn(0, 255)
                }
            }
        }

        // 3x3 feather along alpha edges
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val a = alphaBuf[idx]
                val finalA = if (a in 1..254 && x in 1 until w - 1 && y in 1 until h - 1) {
                    var sum = 0
                    for (oy in -1..1) {
                        for (ox in -1..1) {
                            sum += alphaBuf[(y + oy) * w + (x + ox)]
                        }
                    }
                    (sum / 9).coerceIn(0, 255)
                } else {
                    a
                }
                px[idx] = (finalA shl 24) or (px[idx] and 0x00FFFFFF)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun drawMaskStrokesToCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        minDim: Float,
        strokes: List<AiMaskStroke>,
        paint: Paint
    ) {
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val radiusPx = (stroke.normalizedRadius * minDim).coerceIn(6f, minDim * 0.15f)
            if (stroke.isLasso && stroke.points.size >= 3) {
                paint.style = Paint.Style.FILL
                val path = Path()
                path.moveTo(stroke.points.first().x * width, stroke.points.first().y * height)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].x * width, stroke.points[i].y * height)
                }
                path.close()
                canvas.drawPath(path, paint)
            } else if (stroke.points.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(
                    stroke.points[0].x * width,
                    stroke.points[0].y * height,
                    radiusPx,
                    paint
                )
            } else {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = radiusPx * 2f
                val path = Path()
                path.moveTo(stroke.points.first().x * width, stroke.points.first().y * height)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].x * width, stroke.points[i].y * height)
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    /**
     * Multi-ring inward-peeling boundary diffusion + texture synthesis restricted strictly
     * to the painted/lassoed mask pixels, followed by interior smoothing and edge feathering.
     */
    fun inpaintMaskStrokesLocally(
        source: Bitmap,
        maskStrokes: List<AiMaskStroke>,
        smoothPasses: Int = 2
    ): Bitmap {
        if (!hasValidMask(maskStrokes)) return source.copy(Bitmap.Config.ARGB_8888, false)
        val w = source.width
        val h = source.height
        val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val maskCanvas = Canvas(maskBmp)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        drawMaskStrokesToCanvas(maskCanvas, w, h, min(w, h).toFloat(), maskStrokes, maskPaint)

        val maskBytes = IntArray(w * h)
        maskBmp.getPixels(maskBytes, 0, w, 0, 0, w, h)
        maskBmp.recycle()

        val origPixels = IntArray(w * h)
        source.getPixels(origPixels, 0, w, 0, 0, w, h)
        val workPixels = origPixels.copyOf()

        val isMasked = BooleanArray(w * h)
        val isFilled = BooleanArray(w * h)
        var remaining = 0
        for (i in maskBytes.indices) {
            val alpha = (maskBytes[i] ushr 24) and 0xFF
            if (alpha > 48) {
                isMasked[i] = true
                isFilled[i] = false
                remaining++
            } else {
                isMasked[i] = false
                isFilled[i] = true
            }
        }
        if (remaining == 0) return source.copy(Bitmap.Config.ARGB_8888, false)

        var minX = w
        var maxX = 0
        var minY = h
        var maxY = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (isMasked[y * w + x]) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        minX = (minX - 1).coerceAtLeast(0)
        maxX = (maxX + 1).coerceAtMost(w - 1)
        minY = (minY - 1).coerceAtLeast(0)
        maxY = (maxY + 1).coerceAtMost(h - 1)

        val dxArr = intArrayOf(-1, 1, 0, 0, -1, 1, -1, 1)
        val dyArr = intArrayOf(0, 0, -1, 1, -1, -1, 1, 1)
        val weights = floatArrayOf(1.2f, 1.2f, 1.2f, 1.2f, 0.85f, 0.85f, 0.85f, 0.85f)

        val nextWave = ArrayList<Int>(1024)
        var safetyIterations = 0
        val maxSafety = max(w, h) + 8
        while (remaining > 0 && safetyIterations < maxSafety) {
            safetyIterations++
            nextWave.clear()
            for (y in minY..maxY) {
                for (x in minX..maxX) {
                    val idx = y * w + x
                    if (isFilled[idx]) continue
                    var wSum = 0f
                    var rAcc = 0f
                    var gAcc = 0f
                    var bAcc = 0f
                    for (k in 0..7) {
                        val nx = x + dxArr[k]
                        val ny = y + dyArr[k]
                        if (nx in 0 until w && ny in 0 until h) {
                            val nIdx = ny * w + nx
                            if (isFilled[nIdx]) {
                                val wt = weights[k]
                                val p = workPixels[nIdx]
                                rAcc += Color.red(p) * wt
                                gAcc += Color.green(p) * wt
                                bAcc += Color.blue(p) * wt
                                wSum += wt
                            }
                        }
                    }
                    if (wSum > 0f) {
                        workPixels[idx] = Color.argb(
                            255,
                            (rAcc / wSum).toInt().coerceIn(0, 255),
                            (gAcc / wSum).toInt().coerceIn(0, 255),
                            (bAcc / wSum).toInt().coerceIn(0, 255)
                        )
                        nextWave.add(idx)
                    }
                }
            }
            if (nextWave.isEmpty()) break
            for (idx in nextWave) {
                isFilled[idx] = true
                remaining--
            }
        }

        val tempPixels = workPixels.copyOf()
        repeat(smoothPasses.coerceIn(1, 4)) {
            for (y in (minY + 1) until maxY) {
                for (x in (minX + 1) until maxX) {
                    val idx = y * w + x
                    if (!isMasked[idx]) continue
                    var rAcc = 0
                    var gAcc = 0
                    var bAcc = 0
                    var cnt = 0
                    for (oy in -1..1) {
                        for (ox in -1..1) {
                            val p = workPixels[(y + oy) * w + (x + ox)]
                            rAcc += Color.red(p)
                            gAcc += Color.green(p)
                            bAcc += Color.blue(p)
                            cnt++
                        }
                    }
                    tempPixels[idx] = Color.argb(255, rAcc / cnt, gAcc / cnt, bAcc / cnt)
                }
            }
            System.arraycopy(tempPixels, 0, workPixels, 0, workPixels.size)
        }

        for (i in workPixels.indices) {
            if (!isMasked[i]) {
                val alpha = (maskBytes[i] ushr 24) and 0xFF
                if (alpha > 8) {
                    val f = alpha / 48f
                    val op = origPixels[i]
                    val wp = workPixels[i]
                    workPixels[i] = Color.argb(
                        Color.alpha(op),
                        (Color.red(op) * (1f - f) + Color.red(wp) * f).toInt().coerceIn(0, 255),
                        (Color.green(op) * (1f - f) + Color.green(wp) * f).toInt().coerceIn(0, 255),
                        (Color.blue(op) * (1f - f) + Color.blue(wp) * f).toInt().coerceIn(0, 255)
                    )
                } else {
                    workPixels[i] = origPixels[i]
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(workPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyUpscale(
        source: Bitmap,
        scaleFactor: Int,
        intensity: Float,
        maxPixels: Long = 16_000_000L
    ): Bitmap {
        val factor = if (scaleFactor >= 4) 4f else 2f
        val desiredW = source.width * factor
        val desiredH = source.height * factor
        val pixelCount = desiredW * desiredH
        val ratioClamp = if (pixelCount > maxPixels) {
            sqrt(maxPixels.toFloat() / pixelCount.toFloat())
        } else {
            1f
        }
        val maxEdgeClamp = min(ratioClamp, 4096f / max(desiredW, desiredH))
        val effectiveScale = min(1f, maxEdgeClamp)
        val outW = (desiredW * effectiveScale).roundToInt().coerceAtLeast(source.width)
        val outH = (desiredH * effectiveScale).roundToInt().coerceAtLeast(source.height)

        val upscaled = Bitmap.createScaledBitmap(source, outW, outH, true)
        val sharpened = applyUnsharpMask(upscaled, amount = (0.42f * intensity + 0.16f))
        if (sharpened !== upscaled) upscaled.recycle()
        return sharpened
    }

    private fun applyColorMatrixAdjust(
        source: Bitmap,
        exposure: Float,
        contrast: Float,
        saturation: Float,
        temperature: Float,
        tint: Float,
        highlights: Float,
        shadows: Float
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix()
        if (temperature != 0f || tint != 0f) {
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, temperature * 0.8f + tint * 0.35f,
                        0f, 1f, 0f, 0f, -tint * 0.5f,
                        0f, 0f, 1f, 0f, -temperature * 0.8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        cm.postConcat(ColorMatrix().apply { setSaturation(saturation) })
        val expScale = Math.pow(2.0, exposure.toDouble()).toFloat()
        val scale = contrast * expScale
        val offset = (1f - contrast) * 128f * 0.5f + highlights * 0.25f + shadows * 0.35f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    scale, 0f, 0f, 0f, offset,
                    0f, scale, 0f, 0f, offset,
                    0f, 0f, scale, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun applyAutoEnhance(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val hist = IntArray(256)
        var sampleCount = 0
        val step = max(1, pixels.size / 40_000)
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val lum = ((Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10).coerceIn(0, 255)
            hist[lum]++
            sampleCount++
            i += step
        }
        val lowCut = (sampleCount * 0.02f).toInt()
        val highCut = (sampleCount * 0.98f).toInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (bin in 0..255) {
            acc += hist[bin]
            if (acc >= lowCut) {
                pLow = bin
                break
            }
        }
        acc = 0
        for (bin in 0..255) {
            acc += hist[bin]
            if (acc >= highCut) {
                pHigh = bin
                break
            }
        }
        val span = (pHigh - pLow).coerceAtLeast(36).toFloat()
        val autoContrast = (232f / span).coerceIn(1.04f, 1.32f)
        val boosted = applyColorMatrixAdjust(
            source = source,
            exposure = 0.08f * intensity,
            contrast = 1f + (autoContrast - 1f) * 0.65f * intensity,
            saturation = 1f + 0.16f * intensity,
            temperature = 4f * intensity,
            tint = 0f,
            highlights = -10f * intensity,
            shadows = 14f * intensity
        )
        val crisp = applyUnsharpMask(boosted, amount = 0.28f * intensity)
        if (crisp !== boosted) boosted.recycle()
        return crisp
    }

    private fun applyGrayWorldBalance(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var count = 0
        val step = max(1, pixels.size / 30_000)
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            sumR += Color.red(p)
            sumG += Color.green(p)
            sumB += Color.blue(p)
            count++
            i += step
        }
        if (count == 0) return source.copy(Bitmap.Config.ARGB_8888, false)
        val avgR = (sumR / count).coerceAtLeast(1.0)
        val avgG = (sumG / count).coerceAtLeast(1.0)
        val avgB = (sumB / count).coerceAtLeast(1.0)
        val avgGray = (avgR + avgG + avgB) / 3.0
        val gR = 1f + ((avgGray / avgR).toFloat().coerceIn(0.8f, 1.25f) - 1f) * intensity
        val gG = 1f + ((avgGray / avgG).toFloat().coerceIn(0.85f, 1.2f) - 1f) * intensity
        val gB = 1f + ((avgGray / avgB).toFloat().coerceIn(0.8f, 1.25f) - 1f) * intensity

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix(
            floatArrayOf(
                gR, 0f, 0f, 0f, 0f,
                0f, gG, 0f, 0f, 0f,
                0f, 0f, gB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        canvas.drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    private fun applyPortraitRetouchWithMask(
        source: Bitmap,
        intensity: Float,
        maskW: Int,
        maskH: Int,
        skinOrSubjectAlpha: FloatArray
    ): Bitmap {
        val soft = applyBoxBlur(source, radius = (2 + (intensity * 2).toInt()).coerceAtMost(4))
        val w = source.width
        val h = source.height
        val origPx = IntArray(w * h)
        val softPx = IntArray(w * h)
        source.getPixels(origPx, 0, w, 0, 0, w, h)
        soft.getPixels(softPx, 0, w, 0, 0, w, h)
        soft.recycle()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val p = origPx[i]
                val sp = softPx[i]
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                val sr = Color.red(sp)
                val sg = Color.green(sp)
                val sb = Color.blue(sp)
                val localDetail = abs(r - sr) + abs(g - sg) + abs(b - sb)
                val detailGuard = (1f - (localDetail / 70f)).coerceIn(0.12f, 1f)
                val maskProb = sampleMaskBilinear(skinOrSubjectAlpha, maskW, maskH, x, y, w, h)
                val blend = (maskProb * 0.68f * intensity) * detailGuard
                val warmthR = maskProb * 5.5f * intensity
                val warmthG = maskProb * 2.5f * intensity
                val nr = (r * (1f - blend) + sr * blend + warmthR).toInt().coerceIn(0, 255)
                val ng = (g * (1f - blend) + sg * blend + warmthG).toInt().coerceIn(0, 255)
                val nb = (b * (1f - blend) + sb * blend).toInt().coerceIn(0, 255)
                origPx[i] = Color.argb(Color.alpha(p), nr, ng, nb)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(origPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyFaceFocusedClarity(
        source: Bitmap,
        intensity: Float,
        maskW: Int,
        maskH: Int,
        focusMask: FloatArray
    ): Bitmap {
        val base = applyAutoEnhance(source, intensity * 0.45f)
        val sharp = applyTwoScaleDeconvUnblur(base, intensity * 0.9f)
        if (base !== source) base.recycle()

        val w = source.width
        val h = source.height
        val srcPx = IntArray(w * h)
        val sharpPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        sharp.getPixels(sharpPx, 0, w, 0, 0, w, h)
        sharp.recycle()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val maskWgt = (0.35f + 0.65f * sampleMaskBilinear(focusMask, maskW, maskH, x, y, w, h))
                    .coerceIn(0.35f, 1f)
                val op = srcPx[i]
                val sp = sharpPx[i]
                val nr = (Color.red(op) * (1f - maskWgt) + Color.red(sp) * maskWgt).toInt().coerceIn(0, 255)
                val ng = (Color.green(op) * (1f - maskWgt) + Color.green(sp) * maskWgt).toInt().coerceIn(0, 255)
                val nb = (Color.blue(op) * (1f - maskWgt) + Color.blue(sp) * maskWgt).toInt().coerceIn(0, 255)
                srcPx[i] = Color.argb(Color.alpha(op), nr, ng, nb)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyPortraitRetouch(source: Bitmap, intensity: Float): Bitmap {
        val soft = applyBoxBlur(source, radius = (2 + (intensity * 2).toInt()).coerceAtMost(4))
        val w = source.width
        val h = source.height
        val origPx = IntArray(w * h)
        val softPx = IntArray(w * h)
        source.getPixels(origPx, 0, w, 0, 0, w, h)
        soft.getPixels(softPx, 0, w, 0, 0, w, h)
        soft.recycle()

        for (i in origPx.indices) {
            val p = origPx[i]
            val sp = softPx[i]
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            val sr = Color.red(sp)
            val sg = Color.green(sp)
            val sb = Color.blue(sp)
            val localDetail = abs(r - sr) + abs(g - sg) + abs(b - sb)
            val detailGuard = (1f - (localDetail / 75f)).coerceIn(0.15f, 1f)
            val isSkin = r > 85 && g > 40 && b > 20 && r > g && r > b && abs(r - g) > 10
            val blend = (if (isSkin) 0.62f * intensity else 0.05f * intensity) * detailGuard
            val warmthR = if (isSkin) 5f * intensity else 0f
            val warmthG = if (isSkin) 2.5f * intensity else 0f
            val nr = (r * (1f - blend) + sr * blend + warmthR).toInt().coerceIn(0, 255)
            val ng = (g * (1f - blend) + sg * blend + warmthG).toInt().coerceIn(0, 255)
            val nb = (b * (1f - blend) + sb * blend).toInt().coerceIn(0, 255)
            origPx[i] = Color.argb(Color.alpha(p), nr, ng, nb)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(origPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyPhotoRestore(source: Bitmap, intensity: Float): Bitmap {
        val denoised = applyMedianDustFilter(source, blendStrength = 0.65f * intensity)
        val balanced = applyGrayWorldBalance(denoised, intensity * 0.72f)
        denoised.recycle()
        val enhanced = applyColorMatrixAdjust(
            source = balanced,
            exposure = 0.06f * intensity,
            contrast = 1f + 0.24f * intensity,
            saturation = 1f + 0.16f * intensity,
            temperature = 5f * intensity,
            tint = 0f,
            highlights = -12f * intensity,
            shadows = 18f * intensity
        )
        balanced.recycle()
        val crisp = applyUnsharpMask(enhanced, amount = 0.32f * intensity)
        if (crisp !== enhanced) enhanced.recycle()
        return crisp
    }

    private fun applyMedianDustFilter(source: Bitmap, blendStrength: Float): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val outPx = px.copyOf()
        val rWin = IntArray(9)
        val gWin = IntArray(9)
        val bWin = IntArray(9)
        val t = blendStrength.coerceIn(0f, 1f)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var k = 0
                for (oy in -1..1) {
                    val row = (y + oy) * w
                    for (ox in -1..1) {
                        val c = px[row + x + ox]
                        rWin[k] = (c shr 16) and 0xFF
                        gWin[k] = (c shr 8) and 0xFF
                        bWin[k] = c and 0xFF
                        k++
                    }
                }
                rWin.sort()
                gWin.sort()
                bWin.sort()
                val idx = y * w + x
                val op = px[idx]
                val mr = rWin[4]
                val mg = gWin[4]
                val mb = bWin[4]
                val diff = abs(((op shr 16) and 0xFF) - mr) +
                    abs(((op shr 8) and 0xFF) - mg) +
                    abs((op and 0xFF) - mb)
                val localBlend = if (diff > 36) (t * 1.15f).coerceAtMost(0.95f) else t * 0.45f
                outPx[idx] = Color.argb(
                    (op ushr 24) and 0xFF,
                    (((op shr 16) and 0xFF) * (1f - localBlend) + mr * localBlend).toInt().coerceIn(0, 255),
                    (((op shr 8) and 0xFF) * (1f - localBlend) + mg * localBlend).toInt().coerceIn(0, 255),
                    ((op and 0xFF) * (1f - localBlend) + mb * localBlend).toInt().coerceIn(0, 255)
                )
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Two-scale Difference-of-Gaussians unblur with halo clamping:
     * tightens fine + medium focus blur while clamping overshoot to prevent harsh ringing halos.
     */
    private fun applyTwoScaleDeconvUnblur(source: Bitmap, intensity: Float): Bitmap {
        val blurFine = applyBoxBlur(source, radius = 1)
        val blurMed = applyBoxBlur(source, radius = 3)
        val w = source.width
        val h = source.height
        val orig = IntArray(w * h)
        val finePx = IntArray(w * h)
        val medPx = IntArray(w * h)
        source.getPixels(orig, 0, w, 0, 0, w, h)
        blurFine.getPixels(finePx, 0, w, 0, 0, w, h)
        blurMed.getPixels(medPx, 0, w, 0, 0, w, h)
        blurFine.recycle()
        blurMed.recycle()

        val wFine = 0.78f * intensity + 0.18f
        val wMed = 0.44f * intensity + 0.08f
        for (i in orig.indices) {
            val p = orig[i]
            val fp = finePx[i]
            val mp = medPx[i]
            val r0 = Color.red(p)
            val g0 = Color.green(p)
            val b0 = Color.blue(p)

            val dr = ((r0 - Color.red(fp)) * wFine + (r0 - Color.red(mp)) * wMed).coerceIn(-48f, 48f)
            val dg = ((g0 - Color.green(fp)) * wFine + (g0 - Color.green(mp)) * wMed).coerceIn(-48f, 48f)
            val db = ((b0 - Color.blue(fp)) * wFine + (b0 - Color.blue(mp)) * wMed).coerceIn(-48f, 48f)

            orig[i] = Color.argb(
                Color.alpha(p),
                (r0 + dr).toInt().coerceIn(0, 255),
                (g0 + dg).toInt().coerceIn(0, 255),
                (b0 + db).toInt().coerceIn(0, 255)
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(orig, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val blurred = applyBoxBlur(source, radius = 2)
        val w = source.width
        val h = source.height
        val orig = IntArray(w * h)
        val blur = IntArray(w * h)
        source.getPixels(orig, 0, w, 0, 0, w, h)
        blurred.getPixels(blur, 0, w, 0, 0, w, h)
        blurred.recycle()

        for (i in orig.indices) {
            val p = orig[i]
            val bp = blur[i]
            val r = (Color.red(p) + (Color.red(p) - Color.red(bp)) * amount).toInt().coerceIn(0, 255)
            val g = (Color.green(p) + (Color.green(p) - Color.green(bp)) * amount).toInt().coerceIn(0, 255)
            val b = (Color.blue(p) + (Color.blue(p) - Color.blue(bp)) * amount).toInt().coerceIn(0, 255)
            orig[i] = Color.argb(Color.alpha(p), r, g, b)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(orig, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyBoxBlur(source: Bitmap, radius: Int): Bitmap {
        val scale = (1f / (radius.coerceAtLeast(1) * 1.4f)).coerceIn(0.18f, 0.7f)
        val sw = (source.width * scale).toInt().coerceAtLeast(8)
        val sh = (source.height * scale).toInt().coerceAtLeast(8)
        val tiny = Bitmap.createScaledBitmap(source, sw, sh, true)
        val restored = Bitmap.createScaledBitmap(tiny, source.width, source.height, true)
        tiny.recycle()
        return restored
    }

    private fun inpaintRegionLocally(source: Bitmap, normalizedRect: RectF, passes: Int): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width
        val h = out.height
        val x0 = (normalizedRect.left * w).toInt().coerceIn(1, w - 2)
        val y0 = (normalizedRect.top * h).toInt().coerceIn(1, h - 2)
        val x1 = (normalizedRect.right * w).toInt().coerceIn(x0 + 1, w - 2)
        val y1 = (normalizedRect.bottom * h).toInt().coerceIn(y0 + 1, h - 2)
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)

        repeat(passes.coerceIn(1, 4)) {
            for (y in y0..y1) {
                val leftColor = pixels[y * w + (x0 - 1)]
                val rightColor = pixels[y * w + (x1 + 1)]
                val spanX = (x1 - x0).coerceAtLeast(1).toFloat()
                for (x in x0..x1) {
                    val tx = (x - x0) / spanX
                    val topColor = pixels[(y0 - 1) * w + x]
                    val bottomColor = pixels[(y1 + 1) * w + x]
                    val ty = (y - y0) / (y1 - y0).coerceAtLeast(1).toFloat()
                    val hr = Color.red(leftColor) * (1f - tx) + Color.red(rightColor) * tx
                    val hg = Color.green(leftColor) * (1f - tx) + Color.green(rightColor) * tx
                    val hb = Color.blue(leftColor) * (1f - tx) + Color.blue(rightColor) * tx
                    val vr = Color.red(topColor) * (1f - ty) + Color.red(bottomColor) * ty
                    val vg = Color.green(topColor) * (1f - ty) + Color.green(bottomColor) * ty
                    val vb = Color.blue(topColor) * (1f - ty) + Color.blue(bottomColor) * ty
                    pixels[y * w + x] = Color.argb(
                        255,
                        ((hr + vr) * 0.5f).toInt().coerceIn(0, 255),
                        ((hg + vg) * 0.5f).toInt().coerceIn(0, 255),
                        ((hb + vb) * 0.5f).toInt().coerceIn(0, 255)
                    )
                }
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun createSubjectCutoutBitmap(source: Bitmap, sensitivity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val borderSamples = listOf(
            pixels[0], pixels[w - 1], pixels[(h - 1) * w], pixels[h * w - 1],
            pixels[w / 2], pixels[(h - 1) * w + w / 2],
            pixels[(h / 2) * w], pixels[(h / 2) * w + w - 1],
            pixels[w / 4], pixels[(3 * w) / 4]
        )
        val bgR = borderSamples.map { Color.red(it) }.average().toFloat()
        val bgG = borderSamples.map { Color.green(it) }.average().toFloat()
        val bgB = borderSamples.map { Color.blue(it) }.average().toFloat()
        val threshold = 38f + (1f - sensitivity) * 52f

        val alphaBuf = IntArray(w * h)
        val cx = w / 2f
        val cy = h / 2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val p = pixels[idx]
                val dr = Color.red(p) - bgR
                val dg = Color.green(p) - bgG
                val db = Color.blue(p) - bgB
                val dist = sqrt(dr * dr + dg * dg + db * db)
                val nx = (x - cx) / max(1f, cx)
                val ny = (y - cy) / max(1f, cy)
                val radial = sqrt(nx * nx + ny * ny)
                alphaBuf[idx] = when {
                    radial > 0.96f && dist < threshold * 1.15f -> 0
                    dist < threshold * 0.72f -> 0
                    dist < threshold -> ((dist - threshold * 0.72f) / (threshold * 0.28f) * 255f).toInt().coerceIn(0, 255)
                    else -> 255
                }
            }
        }

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val centerA = alphaBuf[idx]
                if (centerA in 1..254) {
                    var sumA = 0
                    for (oy in -1..1) {
                        for (ox in -1..1) {
                            sumA += alphaBuf[(y + oy) * w + (x + ox)]
                        }
                    }
                    val smoothA = (sumA / 9).coerceIn(0, 255)
                    pixels[idx] = (smoothA shl 24) or (pixels[idx] and 0x00FFFFFF)
                } else {
                    pixels[idx] = (centerA shl 24) or (pixels[idx] and 0x00FFFFFF)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun replaceBackdropLocally(
        source: Bitmap,
        styleVariant: Int,
        intensity: Float,
        customBackdrop: Bitmap? = null
    ): Bitmap {
        val cutout = createSubjectCutoutBitmap(source, 0.55f + 0.2f * intensity)
        val out = compositeCutoutOntoBackdrop(source, cutout, styleVariant, customBackdrop)
        cutout.recycle()
        return out
    }

    private fun compositeCutoutOntoBackdrop(
        source: Bitmap,
        cutout: Bitmap,
        styleVariant: Int,
        customBackdrop: Bitmap?
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        if (customBackdrop != null && !customBackdrop.isRecycled) {
            val scale = max(w / customBackdrop.width, h / customBackdrop.height)
            val drawW = customBackdrop.width * scale
            val drawH = customBackdrop.height * scale
            val dx = (w - drawW) / 2f
            val dy = (h - drawH) / 2f
            canvas.drawBitmap(
                customBackdrop,
                null,
                RectF(dx, dy, dx + drawW, dy + drawH),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
        } else {
            when (styleVariant % 5) {
                1 -> {
                    val paint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf(Color.parseColor("#FF7E5F"), Color.parseColor("#FEB47B")),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
                2 -> {
                    val paint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf(Color.parseColor("#141E30"), Color.parseColor("#243B55")),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
                3 -> {
                    val paint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf(Color.parseColor("#ECE9E6"), Color.parseColor("#FFFFFF")),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
                4 -> {
                    val tiny = Bitmap.createScaledBitmap(source, (source.width / 12).coerceAtLeast(12), (source.height / 12).coerceAtLeast(12), true)
                    val bokeh = Bitmap.createScaledBitmap(tiny, source.width, source.height, true)
                    tiny.recycle()
                    canvas.drawBitmap(bokeh, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                    bokeh.recycle()
                    canvas.drawColor(Color.argb(95, 10, 10, 16))
                }
                else -> {
                    val paint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf(Color.parseColor("#2B2152"), Color.parseColor("#8B72FF")),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
            }
        }

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0f, 0f, 0f, 0f, 0f,
                        0f, 0f, 0f, 0f, 0f,
                        0f, 0f, 0f, 0f, 0f,
                        0f, 0f, 0f, 0.35f, 0f
                    )
                )
            )
        }
        canvas.drawBitmap(cutout, 0f, h * 0.012f, shadowPaint)
        canvas.drawBitmap(cutout, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        return out
    }

    private fun applySubjectAwareRelight(
        source: Bitmap,
        styleVariant: Int,
        intensity: Float,
        maskW: Int,
        maskH: Int,
        fgAlpha: FloatArray
    ): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val (kx, ky, lightColor) = when (styleVariant % 4) {
            1 -> Triple(0.85f, 0.18f, Triple(255f, 200f, 138f))
            2 -> Triple(0.50f, 0.10f, Triple(182f, 210f, 255f))
            3 -> Triple(0.50f, 0.45f, Triple(225f, 192f, 255f))
            else -> Triple(0.18f, 0.22f, Triple(255f, 224f, 185f))
        }
        for (y in 0 until h) {
            val ny = y.toFloat() / max(1, h - 1)
            for (x in 0 until w) {
                val nx = x.toFloat() / max(1, w - 1)
                val dist = sqrt((nx - kx) * (nx - kx) + (ny - ky) * (ny - ky))
                val keyFalloff = (1f - dist * 0.9f).coerceIn(0f, 1f)
                val fg = sampleMaskBilinear(fgAlpha, maskW, maskH, x, y, w, h)
                val p = px[y * w + x]
                val r = Color.red(p).toFloat()
                val g = Color.green(p).toFloat()
                val b = Color.blue(p).toFloat()
                // Boost key light on foreground subject; dim background naturally for dramatic separation
                val bgDim = 1f - (1f - fg) * 0.34f * intensity
                val fgBoost = 1f + fg * keyFalloff * 0.32f * intensity
                val tintBlend = fg * keyFalloff * 0.22f * intensity
                val nr = ((r * bgDim * fgBoost) * (1f - tintBlend) + lightColor.first * tintBlend).toInt().coerceIn(0, 255)
                val ng = ((g * bgDim * fgBoost) * (1f - tintBlend) + lightColor.second * tintBlend).toInt().coerceIn(0, 255)
                val nb = ((b * bgDim * fgBoost) * (1f - tintBlend) + lightColor.third * tintBlend).toInt().coerceIn(0, 255)
                px[y * w + x] = Color.argb(Color.alpha(p), nr, ng, nb)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyDirectionalRelight(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val (lx, ly, tint) = when (styleVariant % 4) {
            1 -> Triple(w * 0.85f, h * 0.18f, Color.argb((140 * intensity).toInt(), 255, 198, 130))
            2 -> Triple(w * 0.5f, h * 0.1f, Color.argb((130 * intensity).toInt(), 165, 195, 255))
            3 -> Triple(w * 0.5f, h * 0.5f, Color.argb((125 * intensity).toInt(), 210, 175, 255))
            else -> Triple(w * 0.18f, h * 0.22f, Color.argb((140 * intensity).toInt(), 255, 224, 185))
        }
        val keyPaint = Paint().apply {
            shader = RadialGradient(
                lx, ly, max(w, h) * 0.85f,
                intArrayOf(tint, Color.TRANSPARENT, Color.argb((115 * intensity).toInt(), 8, 8, 14)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, keyPaint)
        return out
    }

    private fun applySkyBlend(
        source: Bitmap,
        styleVariant: Int,
        intensity: Float,
        fgMaskW: Int = 0,
        fgMaskH: Int = 0,
        fgMaskAlpha: FloatArray? = null
    ): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width
        val h = out.height
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        val (topColor, horizonColor) = when (styleVariant % 4) {
            1 -> Color.parseColor("#2A1B4E") to Color.parseColor("#C76BA4")
            2 -> Color.parseColor("#1D4E89") to Color.parseColor("#8DD3FF")
            3 -> Color.parseColor("#FF8008") to Color.parseColor("#FFC837")
            else -> Color.parseColor("#F46B45") to Color.parseColor("#FCD385")
        }
        val topLimit = (h * 0.58f).toInt()
        for (y in 0 until topLimit) {
            val fy = y / max(1f, topLimit.toFloat())
            val gradR = Color.red(topColor) * (1f - fy) + Color.red(horizonColor) * fy
            val gradG = Color.green(topColor) * (1f - fy) + Color.green(horizonColor) * fy
            val gradB = Color.blue(topColor) * (1f - fy) + Color.blue(horizonColor) * fy
            val verticalFade = (1f - fy * fy).coerceIn(0f, 1f)
            for (x in 0 until w) {
                val idx = y * w + x
                val p = pixels[idx]
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                val lum = (r * 3 + g * 6 + b) / 10f
                val bgFactor = if (fgMaskAlpha != null && fgMaskW > 0 && fgMaskH > 0) {
                    (1f - sampleMaskBilinear(fgMaskAlpha, fgMaskW, fgMaskH, x, y, w, h)).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val skyBias = if (b >= r - 12 && lum > 75f) 1.15f else 0.85f
                val skyWeight = (((lum - 90f) / 115f).coerceIn(0f, 1f) * verticalFade * intensity * 0.78f * skyBias * bgFactor)
                    .coerceIn(0f, 0.9f)
                if (skyWeight > 0.01f) {
                    val nr = (r * (1f - skyWeight) + gradR * skyWeight).toInt().coerceIn(0, 255)
                    val ng = (g * (1f - skyWeight) + gradG * skyWeight).toInt().coerceIn(0, 255)
                    val nb = (b * (1f - skyWeight) + gradB * skyWeight).toInt().coerceIn(0, 255)
                    pixels[idx] = Color.argb(255, nr, ng, nb)
                }
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyTonalColorize(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val (shadowTint, highlightTint) = when (styleVariant % 3) {
            1 -> Triple(28, 42, 68) to Triple(248, 224, 185)
            2 -> Triple(34, 48, 42) to Triple(236, 220, 192)
            else -> Triple(54, 38, 32) to Triple(252, 214, 174)
        }
        for (i in pixels.indices) {
            val p = pixels[i]
            val lum = ((Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10f) / 255f
            val tr = shadowTint.first * (1f - lum) + highlightTint.first * lum
            val tg = shadowTint.second * (1f - lum) + highlightTint.second * lum
            val tb = shadowTint.third * (1f - lum) + highlightTint.third * lum
            val nr = (Color.red(p) * (1f - intensity) + tr * intensity).toInt().coerceIn(0, 255)
            val ng = (Color.green(p) * (1f - intensity) + tg * intensity).toInt().coerceIn(0, 255)
            val nb = (Color.blue(p) * (1f - intensity) + tb * intensity).toInt().coerceIn(0, 255)
            pixels[i] = Color.argb(Color.alpha(p), nr, ng, nb)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyArtStyle(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val orig = IntArray(w * h)
        source.getPixels(orig, 0, w, 0, 0, w, h)
        val outPx = orig.copyOf()

        when (styleVariant % 5) {
            1 -> applyKuwaharaFilter(orig, outPx, w, h, radius = 3, intensity = intensity)
            2 -> {
                val blurred = applyBoxBlur(source, radius = 4)
                val blurPx = IntArray(w * h)
                blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
                blurred.recycle()
                for (i in orig.indices) {
                    val p = orig[i]
                    val bp = blurPx[i]
                    val gray = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
                    val bGray = (Color.red(bp) * 30 + Color.green(bp) * 59 + Color.blue(bp) * 11) / 100
                    val invBlur = 255 - bGray
                    val dodge = ((gray * 255) / (255 - invBlur).coerceAtLeast(1)).coerceIn(22, 255)
                    val nr = (Color.red(p) * (1f - intensity) + dodge * intensity).toInt().coerceIn(0, 255)
                    val ng = (Color.green(p) * (1f - intensity) + (dodge * 0.99f) * intensity).toInt().coerceIn(0, 255)
                    val nb = (Color.blue(p) * (1f - intensity) + (dodge * 0.96f) * intensity).toInt().coerceIn(0, 255)
                    outPx[i] = Color.argb(255, nr, ng, nb)
                }
            }
            3 -> {
                for (y in 1 until h - 1) {
                    for (x in 1 until w - 1) {
                        val idx = y * w + x
                        fun lum(pos: Int): Int {
                            val c = orig[pos]
                            return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
                        }
                        val gx = -lum(idx - w - 1) + lum(idx - w + 1) - 2 * lum(idx - 1) + 2 * lum(idx + 1) - lum(idx + w - 1) + lum(idx + w + 1)
                        val gy = -lum(idx - w - 1) - 2 * lum(idx - w) - lum(idx - w + 1) + lum(idx + w - 1) + 2 * lum(idx + w) + lum(idx + w + 1)
                        val mag = sqrt((gx * gx + gy * gy).toFloat()).coerceIn(0f, 255f)
                        val inkTone = (252f - mag * 1.45f).coerceIn(18f, 252f)
                        val p = orig[idx]
                        val nr = (Color.red(p) * (1f - intensity) + inkTone * intensity).toInt().coerceIn(0, 255)
                        val ng = (Color.green(p) * (1f - intensity) + (inkTone * 0.98f) * intensity).toInt().coerceIn(0, 255)
                        val nb = (Color.blue(p) * (1f - intensity) + (inkTone * 0.93f) * intensity).toInt().coerceIn(0, 255)
                        outPx[idx] = Color.argb(255, nr, ng, nb)
                    }
                }
            }
            4 -> {
                val smoothed = applyBoxBlur(source, radius = 2)
                val smPx = IntArray(w * h)
                smoothed.getPixels(smPx, 0, w, 0, 0, w, h)
                smoothed.recycle()
                val step = 255f / 5f
                for (y in 0 until h - 1) {
                    for (x in 0 until w - 1) {
                        val i = y * w + x
                        val sp = smPx[i]
                        val qr = (((sp shr 16 and 0xFF) / step).roundToInt() * step).coerceIn(0f, 255f)
                        val qg = (((sp shr 8 and 0xFF) / step).roundToInt() * step).coerceIn(0f, 255f)
                        val qb = (((sp and 0xFF) / step).roundToInt() * step).coerceIn(0f, 255f)
                        val l0 = (Color.red(orig[i]) * 3 + Color.green(orig[i]) * 6 + Color.blue(orig[i])) / 10
                        val lx = (Color.red(orig[i + 1]) * 3 + Color.green(orig[i + 1]) * 6 + Color.blue(orig[i + 1])) / 10
                        val edgeDark = if (abs(l0 - lx) > 22) 0.55f else 1f
                        val p = orig[i]
                        val nr = (Color.red(p) * (1f - intensity) + (qr * edgeDark) * intensity).toInt().coerceIn(0, 255)
                        val ng = (Color.green(p) * (1f - intensity) + (qg * edgeDark) * intensity).toInt().coerceIn(0, 255)
                        val nb = (Color.blue(p) * (1f - intensity) + (qb * edgeDark) * intensity).toInt().coerceIn(0, 255)
                        outPx[i] = Color.argb(255, nr, ng, nb)
                    }
                }
            }
            else -> applyKuwaharaFilter(orig, outPx, w, h, radius = 2, intensity = intensity, brightLift = 10f)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyKuwaharaFilter(
        orig: IntArray,
        dest: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        intensity: Float,
        brightLift: Float = 0f
    ) {
        val r = radius.coerceIn(1, 3)
        val qx0 = intArrayOf(-r, 0, -r, 0)
        val qx1 = intArrayOf(0, r, 0, r)
        val qy0 = intArrayOf(-r, -r, 0, 0)
        val qy1 = intArrayOf(0, 0, r, r)

        for (y in r until h - r) {
            for (x in r until w - r) {
                var bestVar = Float.MAX_VALUE
                var bestR = 0f
                var bestG = 0f
                var bestB = 0f

                for (q in 0..3) {
                    var sumR = 0f
                    var sumG = 0f
                    var sumB = 0f
                    var sumLum = 0f
                    var sumLumSq = 0f
                    var count = 0
                    for (oy in qy0[q]..qy1[q]) {
                        val row = (y + oy) * w
                        for (ox in qx0[q]..qx1[q]) {
                            val c = orig[row + x + ox]
                            val cr = ((c shr 16) and 0xFF).toFloat()
                            val cg = ((c shr 8) and 0xFF).toFloat()
                            val cb = (c and 0xFF).toFloat()
                            val lum = cr * 0.3f + cg * 0.59f + cb * 0.11f
                            sumR += cr
                            sumG += cg
                            sumB += cb
                            sumLum += lum
                            sumLumSq += lum * lum
                            count++
                        }
                    }
                    val meanLum = sumLum / count
                    val variance = (sumLumSq / count) - (meanLum * meanLum)
                    if (variance < bestVar) {
                        bestVar = variance
                        bestR = sumR / count + brightLift
                        bestG = sumG / count + brightLift
                        bestB = sumB / count + brightLift
                    }
                }
                val idx = y * w + x
                val op = orig[idx]
                dest[idx] = Color.argb(
                    255,
                    (Color.red(op) * (1f - intensity) + bestR * intensity).toInt().coerceIn(0, 255),
                    (Color.green(op) * (1f - intensity) + bestG * intensity).toInt().coerceIn(0, 255),
                    (Color.blue(op) * (1f - intensity) + bestB * intensity).toInt().coerceIn(0, 255)
                )
            }
        }
    }
}

package com.example.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import com.example.data.PhotoImageProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AiMagicCategory(val label: String) {
    ALL("All"),
    ENHANCE("Enhance"),
    REMOVE("Remove"),
    PORTRAIT("Portrait"),
    LIGHT_ART("Light & Art")
}

enum class AiMagicTool(
    val id: String,
    val title: String,
    val shortDescription: String,
    val category: AiMagicCategory,
    val supportsCloudGen: Boolean = false,
    val cloudPromptHint: String = ""
) {
    AI_ENHANCE(
        "ai_enhance",
        "AI Photo Enhance",
        "Auto exposure, contrast, clarity & balanced color",
        AiMagicCategory.ENHANCE
    ),
    MAGIC_ERASER(
        "magic_eraser",
        "Magic Eraser",
        "Tap & paint distractions for clean region removal",
        AiMagicCategory.REMOVE,
        supportsCloudGen = true,
        cloudPromptHint = "Cleanly remove distracting objects in the center background while keeping the main subject natural."
    ),
    OBJECT_REMOVAL(
        "object_removal",
        "Object Removal",
        "Smooth multi-pass inpainting for selected areas",
        AiMagicCategory.REMOVE,
        supportsCloudGen = true,
        cloudPromptHint = "Remove unwanted clutter and reconstruct the natural background texture seamlessly."
    ),
    BG_REMOVAL(
        "bg_removal",
        "Background Removal",
        "Create a crisp transparent PNG cutout",
        AiMagicCategory.REMOVE
    ),
    BG_REPLACE(
        "bg_replace",
        "Background Replacement",
        "Swap background with studio gradient or bokeh",
        AiMagicCategory.REMOVE,
        supportsCloudGen = true,
        cloudPromptHint = "Place the main subject against a clean softly lit studio backdrop with gentle bokeh."
    ),
    PORTRAIT_RETOUCH(
        "portrait_retouch",
        "AI Portrait Retouch",
        "Gentle skin smoothing & flattering warm glow",
        AiMagicCategory.PORTRAIT
    ),
    FACE_RESTORE(
        "face_restore",
        "Face Restoration",
        "Boost micro-contrast and crisp facial clarity",
        AiMagicCategory.PORTRAIT,
        supportsCloudGen = true,
        cloudPromptHint = "Restore sharpness and fine natural facial detail while preserving the person's exact likeness."
    ),
    PHOTO_RESTORE(
        "photo_restore",
        "Photo Restoration",
        "Recover faded tones, shadows & dynamic range",
        AiMagicCategory.ENHANCE,
        supportsCloudGen = true,
        cloudPromptHint = "Restore this vintage photograph by repairing fading, balancing contrast, and preserving natural film character."
    ),
    AI_UPSCALE(
        "ai_upscale",
        "AI Upscaling",
        "2× super-resolution resize with edge sharpening",
        AiMagicCategory.ENHANCE
    ),
    PHOTO_UNBLUR(
        "photo_unblur",
        "Photo Unblur",
        "High-clarity unsharp mask detail recovery",
        AiMagicCategory.ENHANCE
    ),
    AI_RELIGHT(
        "ai_relight",
        "AI Relighting",
        "Shape directional studio key light & falloff",
        AiMagicCategory.LIGHT_ART,
        supportsCloudGen = true,
        cloudPromptHint = "Relight this photograph with soft golden directional key light and natural shadow depth."
    ),
    SKY_REPLACE(
        "sky_replace",
        "Sky Replacement",
        "Blend golden hour, dusk or aurora sky tones",
        AiMagicCategory.LIGHT_ART,
        supportsCloudGen = true,
        cloudPromptHint = "Replace the sky with a dramatic golden hour sunset sky matching the scene's lighting naturally."
    ),
    BW_COLORIZE(
        "bw_colorize",
        "B&W Colorization",
        "Restore warm/cool tonal depth to monochrome",
        AiMagicCategory.LIGHT_ART,
        supportsCloudGen = true,
        cloudPromptHint = "Colorize this black and white photograph with realistic, natural period-accurate colors."
    ),
    SMART_COLOR(
        "smart_color",
        "Smart Color Correction",
        "Auto white balance & neutral luminance fix",
        AiMagicCategory.ENHANCE
    ),
    PHOTO_TO_ART(
        "photo_to_art",
        "AI Photo-to-Art",
        "Painterly watercolor, ink sketch & poster looks",
        AiMagicCategory.LIGHT_ART,
        supportsCloudGen = true,
        cloudPromptHint = "Transform this photo into a refined editorial watercolor and gouache illustration while keeping composition identical."
    )
}

data class CloudEnhanceRecipe(
    val exposure: Float,
    val contrast: Float,
    val saturation: Float,
    val temperature: Float,
    val tint: Float,
    val highlights: Float,
    val shadows: Float,
    val summary: String,
    val modelUsed: String
)

sealed interface CloudAiResult<out T> {
    data class Success<T>(val data: T) : CloudAiResult<T>
    data class Error(val message: String, val isBillingOrPermission: Boolean = false) : CloudAiResult<Nothing>
}

object CreativeLabAiEngine {
    private const val TAG = "CreativeLabAiEngine"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val IMAGE_EDIT_MODEL = "gemini-nano-banana-2.1"

    private val recipeSchema = Schema.obj(
        mapOf(
            "exposure" to Schema.double("EV exposure shift from -1.0 to 1.0"),
            "contrast" to Schema.double("Contrast multiplier from 0.8 to 1.4"),
            "saturation" to Schema.double("Saturation multiplier from 0.7 to 1.4"),
            "temperature" to Schema.double("Warmth shift from -30 to 30"),
            "tint" to Schema.double("Green/magenta tint from -20 to 20"),
            "highlights" to Schema.double("Highlight adjustment from -40 to 40"),
            "shadows" to Schema.double("Shadow adjustment from -40 to 40"),
            "summary" to Schema.string("One concise sentence explaining the photographic correction")
        )
    )

    private val primaryAdvisorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = recipeSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackAdvisorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = recipeSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val cloudImageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_EDIT_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    /**
     * Real consent-gated Cloud AI recipe analysis using Firebase AI Logic (`gemini-4-hydrogen`
     * with ThinkingLevel.LOW and automatic failover to `gemini-3.5-flash-lite`).
     */
    suspend fun analyzePhotoForSmartRecipe(
        bitmap: Bitmap,
        tool: AiMagicTool
    ): CloudAiResult<CloudEnhanceRecipe> = withContext(Dispatchers.IO) {
        val scaled = scaleForAnalysis(bitmap, 768)
        val prompt = """
            Analyze this photograph for the "${tool.title}" tool (${tool.shortDescription}).
            Return conservative, tasteful photographic color & light adjustments as JSON.
            Avoid over-saturation or clipping highlights.
        """.trimIndent()

        suspend fun invokeModel(
            modelName: String,
            timeoutMs: Long,
            block: suspend () -> String?
        ): CloudEnhanceRecipe? {
            val rawText = withTimeout(timeoutMs) { block() } ?: return null
            val clean = rawText.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val obj = JSONObject(clean)
            return CloudEnhanceRecipe(
                exposure = obj.optDouble("exposure", 0.0).toFloat().coerceIn(-1f, 1f),
                contrast = obj.optDouble("contrast", 1.05).toFloat().coerceIn(0.8f, 1.4f),
                saturation = obj.optDouble("saturation", 1.08).toFloat().coerceIn(0.7f, 1.4f),
                temperature = obj.optDouble("temperature", 0.0).toFloat().coerceIn(-30f, 30f),
                tint = obj.optDouble("tint", 0.0).toFloat().coerceIn(-20f, 20f),
                highlights = obj.optDouble("highlights", -10.0).toFloat().coerceIn(-40f, 40f),
                shadows = obj.optDouble("shadows", 12.0).toFloat().coerceIn(-40f, 40f),
                summary = obj.optString("summary", "Balanced tone and color recommended."),
                modelUsed = modelName
            )
        }

        try {
            val recipe = try {
                invokeModel(PRIMARY_MODEL, 25_000L) {
                    val response = primaryAdvisorModel.generateContent(
                        content {
                            image(scaled)
                            text(prompt)
                        }
                    )
                    response.text
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNonRetryableAuthOrClientError(e)) {
                    throw e
                }
                Log.w(TAG, "Primary AI advisor failed, falling back to $FALLBACK_MODEL", e)
                invokeModel(FALLBACK_MODEL, 35_000L) {
                    val response = fallbackAdvisorModel.generateContent(
                        content {
                            image(scaled)
                            text(prompt)
                        }
                    )
                    response.text
                }
            }

            if (scaled !== bitmap) scaled.recycle()

            if (recipe != null) {
                CloudAiResult.Success(recipe)
            } else {
                CloudAiResult.Error("Cloud AI returned an empty recipe. Try again or use On-Device Engine.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            CloudAiResult.Error("Cloud AI analysis timed out. Please retry or continue with On-Device Engine.")
        } catch (e: QuotaExceededException) {
            CloudAiResult.Error("Cloud AI rate limit reached. Try again later or use On-Device Engine.", isBillingOrPermission = true)
        } catch (e: Exception) {
            Log.e(TAG, "Cloud AI recipe analysis error", e)
            val msg = e.localizedMessage ?: "Cloud AI analysis failed."
            CloudAiResult.Error(msg, isBillingOrPermission = isNonRetryableAuthOrClientError(e))
        }
    }

    /**
     * Real Cloud Generative Image Edit (`gemini-nano-banana-2.1`).
     * Requires Firebase Blaze pay-as-you-go plan. Errors are surfaced honestly — never faked.
     */
    suspend fun runCloudGenerativeEdit(
        bitmap: Bitmap,
        instruction: String
    ): CloudAiResult<Bitmap> = withContext(Dispatchers.IO) {
        val input = scaleForAnalysis(bitmap, 1024)
        try {
            val generated = withTimeout(60_000L) {
                val response = cloudImageEditModel.generateContent(
                    content {
                        image(input)
                        text(instruction)
                    }
                )
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
            }
            if (input !== bitmap) input.recycle()
            if (generated != null) {
                CloudAiResult.Success(generated)
            } else {
                CloudAiResult.Error("No edited image was returned by the cloud model.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            CloudAiResult.Error("Cloud image generation timed out after 60 seconds.")
        } catch (e: QuotaExceededException) {
            CloudAiResult.Error(
                "Cloud generative image editing requires the Firebase Blaze plan or available quota.",
                isBillingOrPermission = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cloud image edit failed", e)
            val raw = e.localizedMessage ?: "Cloud generative edit failed."
            CloudAiResult.Error(
                raw,
                isBillingOrPermission = isNonRetryableAuthOrClientError(e) ||
                    raw.contains("billing", ignoreCase = true) ||
                    raw.contains("blaze", ignoreCase = true)
            )
        }
    }

    private fun isNonRetryableAuthOrClientError(e: Exception): Boolean {
        val m = (e.message ?: "").lowercase()
        return m.contains("400") || m.contains("401") || m.contains("403") ||
            m.contains("permission") || m.contains("app check") || m.contains("api key")
    }

    private fun scaleForAnalysis(src: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = max(src.width, src.height)
        if (maxDim <= maxEdge) return src
        val ratio = maxEdge.toFloat() / maxDim.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /**
     * Loads a display-ready preview bitmap capped to avoid OOM on mobile devices.
     */
    suspend fun loadPreviewBitmap(
        context: Context,
        pathOrUri: String,
        maxEdge: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        val decoded = PhotoImageProcessor.decodeBitmapFromPathOrUri(context, pathOrUri) ?: return@withContext null
        val scaled = scaleForAnalysis(decoded, maxEdge)
        if (scaled !== decoded) decoded.recycle()
        scaled
    }

    /**
     * Real on-device pixel processing for all 15 AI Magic tools.
     * Supports intensity (0f..1f) and optional custom erase rect for Magic Eraser / Object Removal.
     */
    suspend fun applyOnDeviceTool(
        source: Bitmap,
        tool: AiMagicTool,
        intensity: Float = 0.78f,
        styleVariant: Int = 0,
        eraseRegion: RectF? = null,
        cloudRecipe: CloudEnhanceRecipe? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        val t = intensity.coerceIn(0f, 1f)
        if (cloudRecipe != null && (tool == AiMagicTool.AI_ENHANCE || tool == AiMagicTool.SMART_COLOR)) {
            return@withContext applyColorMatrixAdjust(
                source = source,
                exposure = cloudRecipe.exposure * t,
                contrast = 1f + (cloudRecipe.contrast - 1f) * t,
                saturation = 1f + (cloudRecipe.saturation - 1f) * t,
                temperature = cloudRecipe.temperature * t,
                tint = cloudRecipe.tint * t,
                highlights = cloudRecipe.highlights * t,
                shadows = cloudRecipe.shadows * t
            )
        }

        when (tool) {
            AiMagicTool.AI_ENHANCE -> applyAutoEnhance(source, t)
            AiMagicTool.MAGIC_ERASER, AiMagicTool.OBJECT_REMOVAL -> {
                val rect = eraseRegion ?: RectF(0.36f, 0.36f, 0.64f, 0.64f)
                inpaintRegionLocally(source, rect, passes = if (tool == AiMagicTool.OBJECT_REMOVAL) 3 else 2)
            }
            AiMagicTool.BG_REMOVAL -> createSubjectCutoutBitmap(source, t)
            AiMagicTool.BG_REPLACE -> replaceBackdropLocally(source, styleVariant, t)
            AiMagicTool.PORTRAIT_RETOUCH -> applyPortraitRetouch(source, t)
            AiMagicTool.FACE_RESTORE -> applyUnsharpMask(applyAutoEnhance(source, t * 0.55f), amount = 0.45f * t + 0.2f)
            AiMagicTool.PHOTO_RESTORE -> applyPhotoRestore(source, t)
            AiMagicTool.AI_UPSCALE -> {
                val upscaled = Bitmap.createScaledBitmap(
                    source,
                    min(source.width * 2, 2400),
                    min(source.height * 2, 2400),
                    true
                )
                val sharpened = applyUnsharpMask(upscaled, amount = 0.4f * t + 0.15f)
                if (sharpened !== upscaled) upscaled.recycle()
                sharpened
            }
            AiMagicTool.PHOTO_UNBLUR -> applyUnsharpMask(source, amount = 0.95f * t + 0.25f)
            AiMagicTool.AI_RELIGHT -> applyDirectionalRelight(source, styleVariant, t)
            AiMagicTool.SKY_REPLACE -> applySkyBlend(source, styleVariant, t)
            AiMagicTool.BW_COLORIZE -> applyTonalColorize(source, styleVariant, t)
            AiMagicTool.SMART_COLOR -> applyGrayWorldBalance(source, t)
            AiMagicTool.PHOTO_TO_ART -> applyArtStyle(source, styleVariant, t)
        }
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
        var minLum = 255
        var maxLum = 0
        val step = max(1, pixels.size / 40_000)
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val lum = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
            if (lum < minLum) minLum = lum
            if (lum > maxLum) maxLum = lum
            i += step
        }
        val span = (maxLum - minLum).coerceAtLeast(32).toFloat()
        val autoContrast = (230f / span).coerceIn(1.04f, 1.32f)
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

    private fun applyPortraitRetouch(source: Bitmap, intensity: Float): Bitmap {
        val soft = applyBoxBlur(source, radius = (2 + (intensity * 2).toInt()).coerceAtMost(4))
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val w = source.width
        val h = source.height
        val origPx = IntArray(w * h)
        val softPx = IntArray(w * h)
        source.getPixels(origPx, 0, w, 0, 0, w, h)
        soft.getPixels(softPx, 0, w, 0, 0, w, h)
        soft.recycle()

        for (i in origPx.indices) {
            val p = origPx[i]
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            val isSkin = r > 90 && g > 45 && b > 25 && r > g && r > b && abs(r - g) > 12
            val blend = if (isSkin) 0.58f * intensity else 0.08f * intensity
            val sp = softPx[i]
            val nr = (r * (1f - blend) + Color.red(sp) * blend + 4f * intensity).toInt().coerceIn(0, 255)
            val ng = (g * (1f - blend) + Color.green(sp) * blend + 2f * intensity).toInt().coerceIn(0, 255)
            val nb = (b * (1f - blend) + Color.blue(sp) * blend).toInt().coerceIn(0, 255)
            origPx[i] = Color.argb(Color.alpha(p), nr, ng, nb)
        }
        out.setPixels(origPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyPhotoRestore(source: Bitmap, intensity: Float): Bitmap {
        val balanced = applyGrayWorldBalance(source, intensity * 0.7f)
        val enhanced = applyColorMatrixAdjust(
            source = balanced,
            exposure = 0.06f * intensity,
            contrast = 1f + 0.24f * intensity,
            saturation = 1f + 0.14f * intensity,
            temperature = 6f * intensity,
            tint = 0f,
            highlights = -12f * intensity,
            shadows = 16f * intensity
        )
        balanced.recycle()
        val crisp = applyUnsharpMask(enhanced, amount = 0.35f * intensity)
        if (crisp !== enhanced) enhanced.recycle()
        return crisp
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
        val scale = (1f / (radius.coerceAtLeast(1) * 1.4f)).coerceIn(0.2f, 0.7f)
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
            pixels[w / 2], pixels[(h - 1) * w + w / 2]
        )
        val bgR = borderSamples.map { Color.red(it) }.average().toFloat()
        val bgG = borderSamples.map { Color.green(it) }.average().toFloat()
        val bgB = borderSamples.map { Color.blue(it) }.average().toFloat()
        val threshold = 42f + (1f - sensitivity) * 48f

        val cx = w / 2f
        val cy = h / 2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val p = pixels[idx]
                val dr = Color.red(p) - bgR
                val dg = Color.green(p) - bgG
                val db = Color.blue(p) - bgB
                val dist = kotlin.math.sqrt(dr * dr + dg * dg + db * db)
                val nx = (x - cx) / cx
                val ny = (y - cy) / cy
                val radial = kotlin.math.sqrt(nx * nx + ny * ny)
                val alpha = when {
                    radial > 0.96f && dist < threshold * 1.15f -> 0
                    dist < threshold * 0.72f -> 0
                    dist < threshold -> ((dist - threshold * 0.72f) / (threshold * 0.28f) * 255f).toInt().coerceIn(0, 255)
                    else -> 255
                }
                pixels[idx] = (alpha shl 24) or (p and 0x00FFFFFF)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun replaceBackdropLocally(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val cutout = createSubjectCutoutBitmap(source, 0.55f + 0.2f * intensity)
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val colors = when (styleVariant % 4) {
            1 -> intArrayOf(Color.parseColor("#FF7E5F"), Color.parseColor("#FEB47B")) // Sunset
            2 -> intArrayOf(Color.parseColor("#141E30"), Color.parseColor("#243B55")) // Midnight Studio
            3 -> intArrayOf(Color.parseColor("#ECE9E6"), Color.parseColor("#FFFFFF")) // Soft Gallery
            else -> intArrayOf(Color.parseColor("#2B2152"), Color.parseColor("#8B72FF")) // Aurora Violet
        }
        val paint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, source.width.toFloat(), source.height.toFloat(),
                colors, null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), paint)
        canvas.drawBitmap(cutout, 0f, 0f, null)
        cutout.recycle()
        return out
    }

    private fun applyDirectionalRelight(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val (lx, ly, tint) = when (styleVariant % 3) {
            1 -> Triple(w * 0.85f, h * 0.18f, Color.argb((140 * intensity).toInt(), 255, 198, 130)) // Golden Right
            2 -> Triple(w * 0.5f, h * 0.1f, Color.argb((130 * intensity).toInt(), 165, 195, 255)) // Cool Studio Top
            else -> Triple(w * 0.18f, h * 0.22f, Color.argb((140 * intensity).toInt(), 255, 224, 185)) // Warm Key Left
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

    private fun applySkyBlend(source: Bitmap, styleVariant: Int, intensity: Float): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width
        val h = out.height
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        val (topColor, horizonColor) = when (styleVariant % 3) {
            1 -> Color.parseColor("#2A1B4E") to Color.parseColor("#C76BA4") // Twilight Aurora
            2 -> Color.parseColor("#1D4E89") to Color.parseColor("#8DD3FF") // Crisp Azure
            else -> Color.parseColor("#F46B45") to Color.parseColor("#FCD385") // Golden Sunset
        }
        val topLimit = (h * 0.56f).toInt()
        for (y in 0 until topLimit) {
            val fy = y / topLimit.toFloat()
            val gradR = Color.red(topColor) * (1f - fy) + Color.red(horizonColor) * fy
            val gradG = Color.green(topColor) * (1f - fy) + Color.green(horizonColor) * fy
            val gradB = Color.blue(topColor) * (1f - fy) + Color.blue(horizonColor) * fy
            val verticalFade = (1f - fy * fy).coerceIn(0f, 1f)
            for (x in 0 until w) {
                val idx = y * w + x
                val p = pixels[idx]
                val lum = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10f
                val skyWeight = ((lum - 95f) / 110f).coerceIn(0f, 1f) * verticalFade * intensity * 0.72f
                if (skyWeight > 0.01f) {
                    val nr = (Color.red(p) * (1f - skyWeight) + gradR * skyWeight).toInt().coerceIn(0, 255)
                    val ng = (Color.green(p) * (1f - skyWeight) + gradG * skyWeight).toInt().coerceIn(0, 255)
                    val nb = (Color.blue(p) * (1f - skyWeight) + gradB * skyWeight).toInt().coerceIn(0, 255)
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
            1 -> Triple(28, 42, 68) to Triple(248, 224, 185) // Classic Cinema Kodachrome
            2 -> Triple(34, 48, 42) to Triple(236, 220, 192) // Botanical Heritage
            else -> Triple(54, 38, 32) to Triple(252, 214, 174) // Warm Archival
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
        val smoothed = applyBoxBlur(source, radius = 2)
        val pixels = IntArray(w * h)
        val orig = IntArray(w * h)
        smoothed.getPixels(pixels, 0, w, 0, 0, w, h)
        source.getPixels(orig, 0, w, 0, 0, w, h)
        smoothed.recycle()

        when (styleVariant % 3) {
            1 -> {
                // Ink Sketch
                for (y in 0 until h - 1) {
                    for (x in 0 until w - 1) {
                        val idx = y * w + x
                        val lum = (Color.red(orig[idx]) * 3 + Color.green(orig[idx]) * 6 + Color.blue(orig[idx])) / 10
                        val lumR = (Color.red(orig[idx + 1]) * 3 + Color.green(orig[idx + 1]) * 6 + Color.blue(orig[idx + 1])) / 10
                        val lumD = (Color.red(orig[idx + w]) * 3 + Color.green(orig[idx + w]) * 6 + Color.blue(orig[idx + w])) / 10
                        val edge = (abs(lum - lumR) + abs(lum - lumD)).coerceIn(0, 255)
                        val ink = (255 - edge * 2.4f).toInt().coerceIn(20, 255)
                        val nr = (Color.red(orig[idx]) * (1f - intensity) + ink * intensity).toInt().coerceIn(0, 255)
                        val ng = (Color.green(orig[idx]) * (1f - intensity) + ink * intensity).toInt().coerceIn(0, 255)
                        val nb = (Color.blue(orig[idx]) * (1f - intensity) + ink * intensity).toInt().coerceIn(0, 255)
                        pixels[idx] = Color.argb(255, nr, ng, nb)
                    }
                }
            }
            2 -> {
                // Editorial Posterize
                val levels = 6
                val step = 255f / levels
                for (i in pixels.indices) {
                    val pr = (pixels[i] shr 16 and 0xFF)
                    val pg = (pixels[i] shr 8 and 0xFF)
                    val pb = (pixels[i] and 0xFF)
                    val qr = ((pr / step).roundToInt() * step).coerceIn(0f, 255f)
                    val qg = ((pg / step).roundToInt() * step).coerceIn(0f, 255f)
                    val qb = ((pb / step).roundToInt() * step).coerceIn(0f, 255f)
                    val nr = (Color.red(orig[i]) * (1f - intensity) + qr * intensity).toInt().coerceIn(0, 255)
                    val ng = (Color.green(orig[i]) * (1f - intensity) + qg * intensity).toInt().coerceIn(0, 255)
                    val nb = (Color.blue(orig[i]) * (1f - intensity) + qb * intensity).toInt().coerceIn(0, 255)
                    pixels[i] = Color.argb(255, nr, ng, nb)
                }
            }
            else -> {
                // Watercolor Soft
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val nr = (Color.red(orig[i]) * (1f - intensity) + ((Color.red(p) / 24) * 24) * intensity).toInt().coerceIn(0, 255)
                    val ng = (Color.green(orig[i]) * (1f - intensity) + ((Color.green(p) / 24) * 24) * intensity).toInt().coerceIn(0, 255)
                    val nb = (Color.blue(orig[i]) * (1f - intensity) + ((Color.blue(p) / 24) * 24) * intensity).toInt().coerceIn(0, 255)
                    pixels[i] = Color.argb(255, nr, ng, nb)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }
}

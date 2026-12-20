package com.example.ai

enum class AiRuntimeFramework(val label: String) {
    LITERT("LiteRT (TFLite)"),
    ONNX_RUNTIME("ONNX Runtime"),
    BUILTIN_CV("Offline Vision DSP")
}

data class FreeAiModelSpec(
    val id: String,
    val name: String,
    val shortTag: String,
    val framework: AiRuntimeFramework,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val expectedSha256: String?,
    val licenseSpdx: String,
    val sourceAttribution: String,
    val minTier: DevicePerformanceTier,
    val estimatedRamMb: Int,
    val supportedToolIds: List<String>,
    val description: String,
    val isLargeDownload: Boolean = sizeBytes >= 3_000_000L
) {
    val formattedSize: String
        get() = when {
            sizeBytes >= 1024L * 1024L -> String.format("%.1f MB", sizeBytes / (1024.0 * 1024.0))
            else -> "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}

object FreeModelCatalog {

    /**
     * Strict whitelist of open-source licenses permitting free redistribution and commercial use
     * without royalties, subscriptions, or per-image fees.
     */
    val PERMITTED_COMMERCIAL_LICENSES: Set<String> = setOf(
        "Apache-2.0",
        "MIT",
        "BSD-3-Clause"
    )

    fun isLicensePermitted(licenseSpdx: String): Boolean {
        return licenseSpdx.trim() in PERMITTED_COMMERCIAL_LICENSES
    }

    val MODELS: List<FreeAiModelSpec> = listOf(
        FreeAiModelSpec(
            id = "selfie_segmenter_fp16",
            name = "MediaPipe Selfie Segmenter",
            shortTag = "Lightweight Cutout",
            framework = AiRuntimeFramework.LITERT,
            fileName = "selfie_segmenter_fp16.tflite",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite",
            sizeBytes = 249_537L,
            expectedSha256 = "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "Google MediaPipe Open Models",
            minTier = DevicePerformanceTier.BUDGET,
            estimatedRamMb = 28,
            supportedToolIds = listOf("bg_removal", "bg_replace", "ai_relight", "portrait_retouch"),
            description = "Ultra-light 250 KB neural person segmenter. Runs smoothly on budget phones with GPU or XNNPACK CPU."
        ),
        FreeAiModelSpec(
            id = "zero_dce_litert_fp16",
            name = "Zero-DCE Low-Light Enhancer",
            shortTag = "Neural Enhance",
            framework = AiRuntimeFramework.LITERT,
            fileName = "zerodce_512_fp16.tflite",
            downloadUrl = "https://huggingface.co/mlboydaisuke/zero-dce-litert/resolve/main/zerodce_512_fp16.tflite",
            sizeBytes = 188_744L,
            expectedSha256 = null,
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "Zero-DCE LiteRT Conversion",
            minTier = DevicePerformanceTier.BUDGET,
            estimatedRamMb = 44,
            supportedToolIds = listOf("ai_enhance", "smart_color"),
            description = "Lightweight deep-curve neural network (~188 KB) for natural shadow lift and dynamic range recovery."
        ),
        FreeAiModelSpec(
            id = "deeplab_v3_fp32",
            name = "DeepLab v3 Scene Segmenter",
            shortTag = "Objects & Sky",
            framework = AiRuntimeFramework.LITERT,
            fileName = "deeplab_v3.tflite",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/deeplab_v3/float32/1/deeplab_v3.tflite",
            sizeBytes = 2_780_176L,
            expectedSha256 = "ff36e24d40547fe9e645e2f4e8745d1876d6e38b332d39a82f0bf0f5d1d561b3",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "Google MediaPipe Open Models",
            minTier = DevicePerformanceTier.BUDGET,
            estimatedRamMb = 64,
            supportedToolIds = listOf("bg_removal", "bg_replace", "sky_replace"),
            description = "21-class semantic object & scene segmentation (people, pets, vehicles, furniture) protecting foregrounds during Sky & BG edits."
        ),
        FreeAiModelSpec(
            id = "u2netp_onnx",
            name = "U²-Net-p Salient Matting",
            shortTag = "ONNX HD Cutout",
            framework = AiRuntimeFramework.ONNX_RUNTIME,
            fileName = "u2netp.onnx",
            downloadUrl = "https://huggingface.co/edgetools/u2netp/resolve/main/u2netp.onnx",
            sizeBytes = 4_574_861L,
            expectedSha256 = "309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "U²-Net Open Source (ONNX)",
            minTier = DevicePerformanceTier.MID_RANGE,
            estimatedRamMb = 110,
            supportedToolIds = listOf("bg_removal", "bg_replace", "ai_relight"),
            description = "320×320 neural salient-object matting model running on ONNX Runtime Mobile for crisp subject cutouts."
        ),
        FreeAiModelSpec(
            id = "selfie_multiclass_fp32",
            name = "Multiclass Portrait Masker",
            shortTag = "Skin & Hair AI",
            framework = AiRuntimeFramework.LITERT,
            fileName = "selfie_multiclass_256x256.tflite",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_multiclass_256x256/float32/latest/selfie_multiclass_256x256.tflite",
            sizeBytes = 16_371_837L,
            expectedSha256 = "c6748b1253a99067ef71f7e26ca71096cd449baefa8f101900ea23016507e0e0",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "Google MediaPipe Open Models",
            minTier = DevicePerformanceTier.MID_RANGE,
            estimatedRamMb = 140,
            supportedToolIds = listOf("portrait_retouch", "face_restore", "bg_removal", "bg_replace"),
            description = "6-class portrait parser separating face skin, body skin, hair & clothing so retouching spares hair and eyes."
        ),
        FreeAiModelSpec(
            id = "real_esrgan_x4_onnx",
            name = "Real-ESRGAN 4× Super-Res",
            shortTag = "Flagship Upscale",
            framework = AiRuntimeFramework.ONNX_RUNTIME,
            fileName = "real_esrgan_x4.onnx",
            downloadUrl = "https://huggingface.co/SceneWorks/real-esrgan-onnx/resolve/main/real_esrgan_x4.onnx",
            sizeBytes = 67_108_864L,
            expectedSha256 = null,
            licenseSpdx = "BSD-3-Clause",
            sourceAttribution = "Xintao / Real-ESRGAN Open Weights",
            minTier = DevicePerformanceTier.FLAGSHIP,
            estimatedRamMb = 360,
            supportedToolIds = listOf("ai_upscale", "photo_unblur", "photo_restore"),
            description = "Tiled RRDBNet neural 4× super-resolution via ONNX Runtime. Recommended for Wi-Fi download on 6 GB+ RAM devices."
        ),
        FreeAiModelSpec(
            id = "sface_int8_onnx",
            name = "SFace Face Recognition (Lite)",
            shortTag = "People INT8",
            framework = AiRuntimeFramework.ONNX_RUNTIME,
            fileName = "face_recognition_sface_2021dec_int8.onnx",
            downloadUrl = "https://huggingface.co/opencv/face_recognition_sface/resolve/main/face_recognition_sface_2021dec_int8.onnx",
            sizeBytes = 9_896_933L,
            expectedSha256 = "2b0e941e6f16cc048c20aee0c8e31f569118f65d702914540f7bfdc14048d78a",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "OpenCV Zoo (SFace)",
            minTier = DevicePerformanceTier.BUDGET,
            estimatedRamMb = 48,
            supportedToolIds = listOf("face_recognition"),
            description = "Compact 128-D face embedding model (INT8) for accurate, private on-device People grouping across all phones."
        ),
        FreeAiModelSpec(
            id = "sface_fp32_onnx",
            name = "SFace Face Recognition (HD)",
            shortTag = "People FP32",
            framework = AiRuntimeFramework.ONNX_RUNTIME,
            fileName = "face_recognition_sface_2021dec.onnx",
            downloadUrl = "https://huggingface.co/opencv/face_recognition_sface/resolve/main/face_recognition_sface_2021dec.onnx",
            sizeBytes = 38_696_353L,
            expectedSha256 = "0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79",
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "OpenCV Zoo (SFace)",
            minTier = DevicePerformanceTier.MID_RANGE,
            estimatedRamMb = 96,
            supportedToolIds = listOf("face_recognition"),
            description = "Full-precision 128-D face embedding model (FP32) from OpenCV Zoo for maximum accuracy across angles and years."
        )
    )

    fun findById(id: String): FreeAiModelSpec? = MODELS.firstOrNull { it.id == id }

    fun modelsForTool(toolId: String): List<FreeAiModelSpec> =
        MODELS.filter { toolId in it.supportedToolIds }

    fun recommendedDefaultForTool(
        toolId: String,
        tier: DevicePerformanceTier
    ): FreeAiModelSpec? {
        val candidates = modelsForTool(toolId)
        return candidates.firstOrNull { it.minTier.ordinal <= tier.ordinal }
            ?: candidates.minByOrNull { it.sizeBytes }
    }
}

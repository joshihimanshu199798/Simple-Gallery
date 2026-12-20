package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiRuntimeFramework
import com.example.ai.DeviceCapabilityProfiler
import com.example.ai.DevicePerformanceTier
import com.example.ai.FreeAiModelSpec
import com.example.ai.FreeModelCatalog
import com.example.ai.FreeModelManager
import com.example.ai.ModelInstallState
import com.example.ui.studio.AiMagicTool
import com.example.ui.studio.CreativeLabAiEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FreeAiSystemTest {

    private val createdTempDirs = mutableListOf<File>()

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun tempWorkDir(name: String): File {
        val dir = File(appContext().cacheDir, "free_ai_test_${name}_${System.nanoTime()}")
        dir.mkdirs()
        createdTempDirs.add(dir)
        return dir
    }

    @After
    fun cleanup() {
        createdTempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun deviceCapabilityProfiler_classifiesBudgetMidRangeAndFlagshipTiers() {
        assertEquals(
            DevicePerformanceTier.BUDGET,
            DeviceCapabilityProfiler.classifyTier(totalRamMb = 2048L, isLowRamDevice = true, cpuCores = 4)
        )
        assertEquals(
            DevicePerformanceTier.BUDGET,
            DeviceCapabilityProfiler.classifyTier(totalRamMb = 3072L, isLowRamDevice = false, cpuCores = 8)
        )
        assertEquals(
            DevicePerformanceTier.MID_RANGE,
            DeviceCapabilityProfiler.classifyTier(totalRamMb = 4096L, isLowRamDevice = false, cpuCores = 8)
        )
        assertEquals(
            DevicePerformanceTier.FLAGSHIP,
            DeviceCapabilityProfiler.classifyTier(totalRamMb = 8192L, isLowRamDevice = false, cpuCores = 8)
        )
    }

    @Test
    fun freeModelCatalog_containsOnlyCommercialSafeOpenSourceLicenses() {
        assertTrue(FreeModelCatalog.MODELS.isNotEmpty())
        FreeModelCatalog.MODELS.forEach { spec ->
            assertTrue(
                "Model ${spec.id} must have commercial-compatible open-source SPDX license",
                FreeModelCatalog.isLicensePermitted(spec.licenseSpdx)
            )
            assertTrue(spec.sizeBytes > 0L)
            assertTrue(spec.supportedToolIds.isNotEmpty())
            assertTrue(spec.downloadUrl.startsWith("https://"))
        }

        // Verify restricted non-commercial / proprietary licenses are rejected
        assertFalse(FreeModelCatalog.isLicensePermitted("CC-BY-NC-4.0"))
        assertFalse(FreeModelCatalog.isLicensePermitted("Proprietary"))
    }

    @Test
    fun freeModelManager_verifiesHeaderLicenseSha256AndSupportsDelete() {
        val dir = tempWorkDir("verify_sha")

        // Create a synthetic 2048-byte valid TFLite FlatBuffer header ("TFL3" at bytes 4..7)
        val validBytes = ByteArray(2048) { (it % 251).toByte() }
        validBytes[4] = 'T'.code.toByte()
        validBytes[5] = 'F'.code.toByte()
        validBytes[6] = 'L'.code.toByte()
        validBytes[7] = '3'.code.toByte()

        val tempForHash = File(dir, "hash_ref.tflite").apply { writeBytes(validBytes) }
        val expectedSha = FreeModelManager.computeSha256(tempForHash)

        val validSpec = FreeAiModelSpec(
            id = "test_valid_litert",
            name = "Test LiteRT Model",
            shortTag = "Test",
            framework = AiRuntimeFramework.LITERT,
            fileName = "test_valid.tflite",
            downloadUrl = "https://example.invalid/test.tflite",
            sizeBytes = validBytes.size.toLong(),
            expectedSha256 = expectedSha,
            licenseSpdx = "Apache-2.0",
            sourceAttribution = "Unit Test",
            minTier = DevicePerformanceTier.BUDGET,
            estimatedRamMb = 16,
            supportedToolIds = listOf("ai_enhance"),
            description = "Unit test spec"
        )

        // 1. Corrupt SHA-256 must fail and clean up part file
        val partBadHash = File(dir, "bad_hash.tflite.part").apply { writeBytes(validBytes.copyOf().also { it[100] = (it[100] + 1).toByte() }) }
        val finalBad = File(dir, "bad_hash.tflite")
        val shaBad = File(dir, "bad_hash.tflite.sha256")
        val failHashState = FreeModelManager.verifyAndPromote(validSpec, partBadHash, finalBad, shaBad)
        assertTrue(failHashState is ModelInstallState.Error)
        assertFalse(partBadHash.exists())
        assertFalse(finalBad.exists())

        // 2. HTML error page masquerading as ONNX model must be rejected
        val onnxSpec = validSpec.copy(
            id = "test_onnx",
            framework = AiRuntimeFramework.ONNX_RUNTIME,
            fileName = "test.onnx",
            expectedSha256 = null
        )
        val htmlPart = File(dir, "html.onnx.part").apply {
            writeBytes(("<!DOCTYPE html><html><body>404</body></html>" + " ".repeat(1500)).toByteArray())
        }
        val htmlState = FreeModelManager.verifyAndPromote(onnxSpec, htmlPart, File(dir, "html.onnx"), File(dir, "html.onnx.sha256"))
        assertTrue(htmlState is ModelInstallState.Error)
        assertFalse(htmlPart.exists())

        // 3. Disallowed non-commercial license must be rejected even with valid header
        val ncSpec = validSpec.copy(licenseSpdx = "CC-BY-NC-4.0")
        val ncPart = File(dir, "nc.tflite.part").apply { writeBytes(validBytes) }
        val ncState = FreeModelManager.verifyAndPromote(ncSpec, ncPart, File(dir, "nc.tflite"), File(dir, "nc.tflite.sha256"))
        assertTrue(ncState is ModelInstallState.Error)
        assertFalse(ncPart.exists())

        // 4. Valid header + matching SHA-256 + Apache-2.0 succeeds and writes .sha256 sidecar
        val goodPart = File(dir, "good.tflite.part").apply { writeBytes(validBytes) }
        val goodFinal = File(dir, "good.tflite")
        val goodSha = File(dir, "good.tflite.sha256")
        val readyState = FreeModelManager.verifyAndPromote(validSpec, goodPart, goodFinal, goodSha)
        assertTrue(readyState is ModelInstallState.Ready)
        assertTrue(goodFinal.exists())
        assertTrue(goodSha.exists())
        assertEquals(expectedSha, goodSha.readText().trim())
        assertFalse(goodPart.exists())
    }

    @Test
    fun creativeLabAiEngine_all15ToolsExecuteFreeOnDeviceWithEngineLabels() = runBlocking {
        val ctx = appContext()
        FreeModelManager.ensureInitialized(ctx)
        assertEquals(15, AiMagicTool.entries.size)

        val sample = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            c.drawColor(Color.rgb(220, 225, 235))
            c.drawCircle(24f, 24f, 12f, Paint().apply { color = Color.rgb(60, 110, 190) })
        }

        AiMagicTool.entries.forEach { tool ->
            val result = CreativeLabAiEngine.executeFreeOnDeviceTool(
                context = ctx,
                source = sample,
                tool = tool,
                intensity = 0.75f,
                upscaleFactor = 2
            )
            assertNotNull("Null bitmap for ${tool.id}", result.bitmap)
            assertTrue("Engine label missing for ${tool.id}", result.engineLabel.isNotBlank())
            assertTrue("Output width invalid for ${tool.id}", result.bitmap.width >= sample.width)
            assertTrue("Output height invalid for ${tool.id}", result.bitmap.height >= sample.height)
        }

        // Deleting a non-downloaded model should keep state as NotDownloaded cleanly
        val firstModel = FreeModelCatalog.MODELS.first()
        FreeModelManager.deleteModel(ctx, firstModel.id)
        assertNull(FreeModelManager.getReadyModelFile(ctx, firstModel.id))
    }
}

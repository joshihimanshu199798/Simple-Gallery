package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.data.PhotoImageProcessor
import com.example.ui.studio.AiMagicTool
import com.example.ui.studio.AiMaskPoint
import com.example.ui.studio.AiMaskStroke
import com.example.ui.studio.CreativeLabAiEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioImageProcessingTest {

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun createSubjectBitmap(w: Int = 80, h: Int = 80): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(245, 245, 245))
        val subjectPaint = Paint().apply { color = Color.rgb(40, 90, 180) }
        canvas.drawRect(w * 0.25f, h * 0.25f, w * 0.75f, h * 0.75f, subjectPaint)
        return bmp
    }

    @Test
    fun decodeEditableBitmap_respectsExifOrientationAndMaxDimension() {
        val ctx = appContext()
        val tempFile = File(ctx.cacheDir, "test_exif_rot90.jpg")
        try {
            val raw = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
            raw.eraseColor(Color.rgb(60, 120, 200))
            FileOutputStream(tempFile).use { out ->
                raw.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            raw.recycle()

            val exif = ExifInterface(tempFile.absolutePath)
            exif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString()
            )
            exif.saveAttributes()

            val rotated = PhotoImageProcessor.decodeEditableBitmap(
                context = ctx,
                pathOrUri = tempFile.absolutePath,
                maxDimension = 2048
            )
            assertNotNull(rotated)
            assertEquals(80, rotated!!.width)
            assertEquals(160, rotated.height)

            val scaled = PhotoImageProcessor.decodeEditableBitmap(
                context = ctx,
                pathOrUri = tempFile.absolutePath,
                maxDimension = 100
            )
            assertNotNull(scaled)
            assertTrue(scaled!!.width <= 100 && scaled.height <= 100)
            assertEquals(50, scaled.width)
            assertEquals(100, scaled.height)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun inpaintMaskStrokesLocally_modifiesMaskedAreaOnlyAndRejectsEmptyMask() {
        assertFalse(CreativeLabAiEngine.hasValidMask(emptyList()))

        val source = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        canvas.drawColor(Color.rgb(30, 80, 200))
        val spotPaint = Paint().apply { color = Color.rgb(240, 20, 20) }
        canvas.drawRect(34f, 34f, 46f, 46f, spotPaint)

        val cornerBefore = source.getPixel(2, 2)
        val centerBefore = source.getPixel(40, 40)
        assertTrue(Color.red(centerBefore) > 200)

        val strokes = listOf(
            AiMaskStroke(
                points = listOf(AiMaskPoint(0.46f, 0.50f), AiMaskPoint(0.54f, 0.50f)),
                normalizedRadius = 0.08f
            )
        )
        assertTrue(CreativeLabAiEngine.hasValidMask(strokes))

        val inpainted = CreativeLabAiEngine.inpaintMaskStrokesLocally(source, strokes, smoothPasses = 2)
        val cornerAfter = inpainted.getPixel(2, 2)
        val centerAfter = inpainted.getPixel(40, 40)

        assertEquals(cornerBefore, cornerAfter)
        assertTrue(
            "Center red spot should blend toward surrounding blue",
            Color.red(centerAfter) < Color.red(centerBefore)
        )
        assertTrue(
            "Center blue channel should rise from surrounding blue",
            Color.blue(centerAfter) > Color.blue(centerBefore)
        )
    }

    @Test
    fun bgRemovalAndBgReplace_produceTransparentCutoutAndCustomBackdropComposite() = runBlocking {
        val subject = createSubjectBitmap(80, 80)

        val cutout = CreativeLabAiEngine.applyOnDeviceTool(
            source = subject,
            tool = AiMagicTool.BG_REMOVAL,
            intensity = 0.8f
        )
        assertEquals(80, cutout.width)
        assertEquals(80, cutout.height)
        assertEquals(0, Color.alpha(cutout.getPixel(1, 1)))
        assertTrue(Color.alpha(cutout.getPixel(40, 40)) > 200)

        val greenBackdrop = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 190, 60))
        }
        val replaced = CreativeLabAiEngine.applyOnDeviceTool(
            source = subject,
            tool = AiMagicTool.BG_REPLACE,
            intensity = 0.8f,
            styleVariant = 0,
            customBackdrop = greenBackdrop
        )
        val cornerPixel = replaced.getPixel(2, 2)
        assertTrue(Color.green(cornerPixel) > Color.red(cornerPixel))
        assertTrue(Color.green(cornerPixel) > Color.blue(cornerPixel))
    }

    @Test
    fun aiUpscaleAndAllOtherOnDeviceTools_produceValidOutputs() = runBlocking {
        val small = createSubjectBitmap(40, 30)

        val upscaled2x = CreativeLabAiEngine.applyOnDeviceTool(
            source = small,
            tool = AiMagicTool.AI_UPSCALE,
            intensity = 0.8f,
            upscaleFactor = 2
        )
        assertEquals(80, upscaled2x.width)
        assertEquals(60, upscaled2x.height)

        val upscaled4x = CreativeLabAiEngine.applyOnDeviceTool(
            source = small,
            tool = AiMagicTool.AI_UPSCALE,
            intensity = 0.8f,
            upscaleFactor = 4
        )
        assertEquals(160, upscaled4x.width)
        assertEquals(120, upscaled4x.height)

        val singlePassTools = AiMagicTool.entries.filter {
            it != AiMagicTool.BG_REMOVAL &&
                it != AiMagicTool.AI_UPSCALE &&
                it != AiMagicTool.MAGIC_ERASER &&
                it != AiMagicTool.OBJECT_REMOVAL
        }
        singlePassTools.forEach { tool ->
            val out = CreativeLabAiEngine.applyOnDeviceTool(
                source = small,
                tool = tool,
                intensity = 0.75f,
                styleVariant = 2
            )
            assertEquals("Width mismatch for ${tool.name}", small.width, out.width)
            assertEquals("Height mismatch for ${tool.name}", small.height, out.height)
        }

        // Verify all 5 art styles execute without error
        for (variant in 0..4) {
            val art = CreativeLabAiEngine.applyOnDeviceTool(
                source = small,
                tool = AiMagicTool.PHOTO_TO_ART,
                intensity = 0.85f,
                styleVariant = variant
            )
            assertEquals(small.width, art.width)
            assertEquals(small.height, art.height)
        }
    }

    @Test
    fun aiMagicToolMetadata_flagsMaskToolsAndDocumentsCapabilities() {
        assertTrue(AiMagicTool.MAGIC_ERASER.requiresMask)
        assertTrue(AiMagicTool.OBJECT_REMOVAL.requiresMask)
        assertFalse(AiMagicTool.AI_ENHANCE.requiresMask)
        assertTrue(AiMagicTool.entries.all { it.capabilityNote.isNotBlank() })
    }
}

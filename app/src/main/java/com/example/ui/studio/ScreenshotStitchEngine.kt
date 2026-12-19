package com.example.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import com.example.data.PhotoImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class StitchLayoutMode(val label: String) {
    VERTICAL("Vertical Stitch"),
    HORIZONTAL("Horizontal Stitch"),
    GRID("Grid")
}

enum class StitchAlignment(val label: String) {
    START("Start"),
    CENTER("Center"),
    END("End"),
    FIT("Match Size")
}

data class StitchConfig(
    val layoutMode: StitchLayoutMode = StitchLayoutMode.VERTICAL,
    val spacingPx: Int = 12,
    val alignment: StitchAlignment = StitchAlignment.FIT,
    val backgroundColorInt: Int = 0xFF0E0E10.toInt()
)

data class StitchExportResult(
    val file: File,
    val width: Int,
    val height: Int
)

/**
 * Off-main-thread screenshot stitching engine supporting Vertical Stitch, Horizontal Stitch,
 * and 2-column Grid layouts with adjustable spacing and alignment.
 */
object ScreenshotStitchEngine {

    /**
     * Renders a fast, downscaled live-preview bitmap on [Dispatchers.Default] so the UI stays at 60fps.
     */
    suspend fun renderPreviewBitmap(
        context: Context,
        photoPaths: List<String>,
        config: StitchConfig
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (photoPaths.size < 2) return@withContext null
        val bitmaps = ArrayList<Bitmap>(photoPaths.size)
        try {
            val perItemCap = when (config.layoutMode) {
                StitchLayoutMode.VERTICAL -> 480
                StitchLayoutMode.HORIZONTAL -> 420
                StitchLayoutMode.GRID -> 420
            }
            for (path in photoPaths) {
                currentCoroutineContext().ensureActive()
                val bmp = decodeSampledOrientedBitmap(context, path, perItemCap) ?: continue
                bitmaps.add(bmp)
            }
            if (bitmaps.size < 2) return@withContext null
            currentCoroutineContext().ensureActive()
            stitchBitmaps(
                bitmaps = bitmaps,
                config = config,
                spacingScale = 0.45f,
                maxCanvasDim = 1400
            )
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Renders and writes a full-resolution combined screenshot copy on [Dispatchers.IO].
     */
    suspend fun exportCombinedImage(
        context: Context,
        photoPaths: List<String>,
        targetFile: File,
        config: StitchConfig
    ): StitchExportResult? = withContext(Dispatchers.IO) {
        if (photoPaths.size < 2) return@withContext null
        val bitmaps = ArrayList<Bitmap>(photoPaths.size)
        var stitched: Bitmap? = null
        try {
            val perItemCap = when {
                photoPaths.size >= 8 -> 1080
                photoPaths.size >= 5 -> 1280
                else -> 1600
            }
            for (path in photoPaths) {
                currentCoroutineContext().ensureActive()
                val bmp = decodeSampledOrientedBitmap(context, path, perItemCap) ?: continue
                bitmaps.add(bmp)
            }
            if (bitmaps.size < 2) return@withContext null
            currentCoroutineContext().ensureActive()

            stitched = stitchBitmaps(
                bitmaps = bitmaps,
                config = config,
                spacingScale = 1f,
                maxCanvasDim = 8192
            ) ?: return@withContext null

            val outWidth = stitched.width
            val outHeight = stitched.height
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { fos ->
                stitched.compress(Bitmap.CompressFormat.JPEG, 95, fos)
            }
            if (!targetFile.exists() || targetFile.length() == 0L) return@withContext null
            StitchExportResult(file = targetFile, width = outWidth, height = outHeight)
        } catch (_: Throwable) {
            null
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            if (stitched != null && !stitched.isRecycled) stitched.recycle()
        }
    }

    private fun stitchBitmaps(
        bitmaps: List<Bitmap>,
        config: StitchConfig,
        spacingScale: Float,
        maxCanvasDim: Int
    ): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val gap = (config.spacingPx * spacingScale).roundToInt().coerceAtLeast(0)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        return when (config.layoutMode) {
            StitchLayoutMode.VERTICAL -> stitchVertical(bitmaps, gap, config.alignment, config.backgroundColorInt, maxCanvasDim, paint)
            StitchLayoutMode.HORIZONTAL -> stitchHorizontal(bitmaps, gap, config.alignment, config.backgroundColorInt, maxCanvasDim, paint)
            StitchLayoutMode.GRID -> stitchGrid(bitmaps, gap, config.alignment, config.backgroundColorInt, maxCanvasDim, paint)
        }
    }

    private fun stitchVertical(
        bitmaps: List<Bitmap>,
        gap: Int,
        alignment: StitchAlignment,
        bgColor: Int,
        maxCanvasDim: Int,
        paint: Paint
    ): Bitmap? {
        val targetWidth = bitmaps.maxOf { it.width }.coerceAtMost(maxCanvasDim)
        val scaledDims = bitmaps.map { bmp ->
            if (alignment == StitchAlignment.FIT && bmp.width > 0) {
                val scale = targetWidth.toFloat() / bmp.width.toFloat()
                targetWidth to max(1, (bmp.height * scale).roundToInt())
            } else {
                val w = min(bmp.width, targetWidth)
                val h = if (bmp.width > 0 && w != bmp.width) {
                    max(1, (bmp.height * (w.toFloat() / bmp.width)).roundToInt())
                } else {
                    bmp.height
                }
                w to h
            }
        }

        val rawTotalHeight = scaledDims.sumOf { it.second } + gap * (bitmaps.size - 1)
        val canvasScale = if (rawTotalHeight > maxCanvasDim) {
            maxCanvasDim.toFloat() / rawTotalHeight.toFloat()
        } else {
            1f
        }
        val finalWidth = max(1, (targetWidth * canvasScale).roundToInt())
        val finalHeight = max(1, (rawTotalHeight * canvasScale).roundToInt())
        val scaledGap = (gap * canvasScale).roundToInt()

        val output = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(bgColor)

        var currentY = 0f
        bitmaps.forEachIndexed { index, bmp ->
            val (origW, origH) = scaledDims[index]
            val drawW = origW * canvasScale
            val drawH = origH * canvasScale
            val drawX = when (alignment) {
                StitchAlignment.START, StitchAlignment.FIT -> 0f
                StitchAlignment.CENTER -> (finalWidth - drawW) / 2f
                StitchAlignment.END -> (finalWidth - drawW)
            }
            val destRect = RectF(drawX, currentY, drawX + drawW, currentY + drawH)
            canvas.drawBitmap(bmp, null, destRect, paint)
            currentY += drawH + scaledGap
        }
        return output
    }

    private fun stitchHorizontal(
        bitmaps: List<Bitmap>,
        gap: Int,
        alignment: StitchAlignment,
        bgColor: Int,
        maxCanvasDim: Int,
        paint: Paint
    ): Bitmap? {
        val targetHeight = bitmaps.maxOf { it.height }.coerceAtMost(maxCanvasDim)
        val scaledDims = bitmaps.map { bmp ->
            if (alignment == StitchAlignment.FIT && bmp.height > 0) {
                val scale = targetHeight.toFloat() / bmp.height.toFloat()
                max(1, (bmp.width * scale).roundToInt()) to targetHeight
            } else {
                val h = min(bmp.height, targetHeight)
                val w = if (bmp.height > 0 && h != bmp.height) {
                    max(1, (bmp.width * (h.toFloat() / bmp.height)).roundToInt())
                } else {
                    bmp.width
                }
                w to h
            }
        }

        val rawTotalWidth = scaledDims.sumOf { it.first } + gap * (bitmaps.size - 1)
        val canvasScale = if (rawTotalWidth > maxCanvasDim) {
            maxCanvasDim.toFloat() / rawTotalWidth.toFloat()
        } else {
            1f
        }
        val finalWidth = max(1, (rawTotalWidth * canvasScale).roundToInt())
        val finalHeight = max(1, (targetHeight * canvasScale).roundToInt())
        val scaledGap = (gap * canvasScale).roundToInt()

        val output = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(bgColor)

        var currentX = 0f
        bitmaps.forEachIndexed { index, bmp ->
            val (origW, origH) = scaledDims[index]
            val drawW = origW * canvasScale
            val drawH = origH * canvasScale
            val drawY = when (alignment) {
                StitchAlignment.START, StitchAlignment.FIT -> 0f
                StitchAlignment.CENTER -> (finalHeight - drawH) / 2f
                StitchAlignment.END -> (finalHeight - drawH)
            }
            val destRect = RectF(currentX, drawY, currentX + drawW, drawY + drawH)
            canvas.drawBitmap(bmp, null, destRect, paint)
            currentX += drawW + scaledGap
        }
        return output
    }

    private fun stitchGrid(
        bitmaps: List<Bitmap>,
        gap: Int,
        alignment: StitchAlignment,
        bgColor: Int,
        maxCanvasDim: Int,
        paint: Paint
    ): Bitmap? {
        val cols = if (bitmaps.size <= 4) 2 else if (bitmaps.size <= 9) 3 else 4
        val rows = ceil(bitmaps.size / cols.toFloat()).toInt().coerceAtLeast(1)

        val cellW = (bitmaps.maxOf { it.width }).coerceIn(200, maxCanvasDim / cols)
        val avgAspect = bitmaps.map {
            if (it.width > 0) it.height.toFloat() / it.width.toFloat() else 1.5f
        }.average().toFloat().coerceIn(0.6f, 2.2f)
        val cellH = (cellW * avgAspect).roundToInt().coerceIn(200, maxCanvasDim / rows)

        val rawW = cols * cellW + gap * (cols - 1)
        val rawH = rows * cellH + gap * (rows - 1)
        val canvasScale = min(
            if (rawW > maxCanvasDim) maxCanvasDim.toFloat() / rawW else 1f,
            if (rawH > maxCanvasDim) maxCanvasDim.toFloat() / rawH else 1f
        )

        val finalW = max(1, (rawW * canvasScale).roundToInt())
        val finalH = max(1, (rawH * canvasScale).roundToInt())
        val sCellW = cellW * canvasScale
        val sCellH = cellH * canvasScale
        val sGap = gap * canvasScale

        val output = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(bgColor)

        bitmaps.forEachIndexed { index, bmp ->
            val col = index % cols
            val row = index / cols
            val cellLeft = col * (sCellW + sGap)
            val cellTop = row * (sCellH + sGap)

            if (alignment == StitchAlignment.FIT) {
                // Center-crop cleanly to fill cell uniformly
                val srcAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                val cellAspect = sCellW / sCellH.coerceAtLeast(1f)
                val srcRect = if (srcAspect > cellAspect) {
                    val newW = (bmp.height * cellAspect).roundToInt().coerceAtMost(bmp.width)
                    val offset = (bmp.width - newW) / 2
                    Rect(offset, 0, offset + newW, bmp.height)
                } else {
                    val newH = (bmp.width / cellAspect).roundToInt().coerceAtMost(bmp.height)
                    val offset = (bmp.height - newH) / 2
                    Rect(0, offset, bmp.width, offset + newH)
                }
                val destRect = RectF(cellLeft, cellTop, cellLeft + sCellW, cellTop + sCellH)
                canvas.drawBitmap(bmp, srcRect, destRect, paint)
            } else {
                // Aspect-fit inside cell respecting Start / Center / End alignment
                val scale = min(sCellW / bmp.width.coerceAtLeast(1), sCellH / bmp.height.coerceAtLeast(1))
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = when (alignment) {
                    StitchAlignment.START -> cellLeft
                    StitchAlignment.CENTER -> cellLeft + (sCellW - drawW) / 2f
                    StitchAlignment.END -> cellLeft + (sCellW - drawW)
                    StitchAlignment.FIT -> cellLeft
                }
                val dy = when (alignment) {
                    StitchAlignment.START -> cellTop
                    StitchAlignment.CENTER -> cellTop + (sCellH - drawH) / 2f
                    StitchAlignment.END -> cellTop + (sCellH - drawH)
                    StitchAlignment.FIT -> cellTop
                }
                canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + drawW, dy + drawH), paint)
            }
        }
        return output
    }

    private fun decodeSampledOrientedBitmap(
        context: Context,
        pathOrUri: String,
        maxSidePx: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        PhotoImageProcessor.decodeBitmapFromPathOrUri(context, pathOrUri, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        while ((maxDim / (inSampleSize * 2)) >= maxSidePx) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = PhotoImageProcessor.decodeBitmapFromPathOrUri(context, pathOrUri, decodeOpts)
            ?: return null

        val exif = PhotoImageProcessor.readExifFromPathOrUri(context, pathOrUri)
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return raw
        }

        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw && !raw.isRecycled) {
            raw.recycle()
        }
        return rotated
    }
}

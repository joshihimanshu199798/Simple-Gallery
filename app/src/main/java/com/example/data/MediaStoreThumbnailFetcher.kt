package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.pxOrElse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlin.math.max

/**
 * Hardware-accelerated Coil [Fetcher] for Android MediaStore image/video thumbnails.
 *
 * - On Android 10+ (API 29+), reads OS-cached/EXIF thumbnails via [ContentResolver.loadThumbnail]
 *   with cooperative [CancellationSignal] so items scrolled out of view cancel immediately.
 * - Falls back to subsampled RGB_565 decoding with EXIF orientation normalization so rotated
 *   photographs never appear sideways.
 * - Delegates in-memory caching exclusively to Coil's [coil.memory.MemoryCache] using unified
 *   tier keys (`thumb_160_*` / `thumb_220_*`), eliminating double-caching of Bitmaps in RAM.
 */
class MediaStoreThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val targetWidth: Int,
    private val targetHeight: Int
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        // 1. Android 10+ hardware-accelerated OS thumbnail lookup (~1-3ms)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cancelSignal = CancellationSignal()
            val handle = currentCoroutineContext().job.invokeOnCompletion { cause ->
                if (cause != null) {
                    cancelSignal.cancel()
                }
            }
            try {
                val osThumb = context.contentResolver.loadThumbnail(
                    uri,
                    Size(targetWidth, targetHeight),
                    cancelSignal
                )
                if (!osThumb.isRecycled && osThumb.width > 0 && osThumb.height > 0) {
                    return DrawableResult(
                        drawable = BitmapDrawable(context.resources, osThumb),
                        isSampled = true,
                        dataSource = DataSource.DISK
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Fall through to fast EXIF-aware sampled stream decode below
            } finally {
                handle.dispose()
            }
        }

        // 2. Fast subsampled RGB_565 fallback decode with EXIF orientation correction
        val decoded = decodeFastSampledThumbnail(context, uri, targetWidth, targetHeight) ?: return null
        return DrawableResult(
            drawable = BitmapDrawable(context.resources, decoded),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun decodeFastSampledThumbnail(
        context: Context,
        uri: Uri,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            val targetMax = max(reqW, reqH).coerceAtLeast(120)
            val srcMin = minOf(bounds.outWidth, bounds.outHeight)
            while ((srcMin / (sample * 2)) >= targetMax) {
                sample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            applyExifOrientation(raw, orientation)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        internal fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(-90f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return bitmap
            }
            return try {
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (rotated !== bitmap) bitmap.recycle()
                rotated
            } catch (_: Throwable) {
                bitmap
            }
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != ContentResolver.SCHEME_CONTENT) return null
            if (data.authority != MediaStore.AUTHORITY) return null

            val width = options.size.width.pxOrElse { Int.MAX_VALUE }
            val height = options.size.height.pxOrElse { Int.MAX_VALUE }

            // Fast MediaStore thumbnail path strictly for grid/strip thumbnails (<= 320px).
            // Full-resolution lightbox & export requests decode the full image directly.
            if (width > 320 || height > 320) return null

            return MediaStoreThumbnailFetcher(
                context = context.applicationContext,
                uri = data,
                targetWidth = width.coerceIn(120, 320),
                targetHeight = height.coerceIn(120, 320)
            )
        }
    }
}

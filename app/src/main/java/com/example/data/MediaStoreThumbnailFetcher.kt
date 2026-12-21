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
import coil.annotation.ExperimentalCoilApi
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.pxOrElse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import okio.buffer
import okio.source
import java.io.File
import kotlin.math.max

/**
 * Hardware-accelerated Coil [Fetcher] for Android MediaStore image/video thumbnails
 * with **true persistent DiskCache read & write**.
 *
 * Previously, returning [DrawableResult] bypassed Coil's DiskCache completely, causing
 * every cold start / process death to repeat OS binder IPC and bitmap decoding.
 *
 * Now:
 * 1. Checks Coil's persistent [coil.disk.DiskCache] first using the stable versioned `diskCacheKey`.
 *    On cache hit, returns [SourceResult] immediately from disk with zero MediaStore IPC.
 * 2. On miss, reads Android 10+ OS-cached thumbnails via [ContentResolver.loadThumbnail]
 *    (with cooperative [CancellationSignal]) or falls back to subsampled EXIF-aware RGB_565 decode.
 * 3. Persists the fetched thumbnail into Coil's DiskCache (JPEG q82, ~4-12 KB) so subsequent
 *    launches and process restarts load instantaneously from persistent disk storage.
 */
@OptIn(ExperimentalCoilApi::class)
class MediaStoreThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val targetWidth: Int,
    private val targetHeight: Int,
    private val diskCacheKey: String,
    private val imageLoader: ImageLoader,
    private val readDiskCache: Boolean,
    private val writeDiskCache: Boolean
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val diskCache = imageLoader.diskCache

        // 1. Persistent disk cache lookup (survives process death & app restart)
        if (readDiskCache && diskCache != null) {
            val snapshot = runCatching { diskCache.openSnapshot(diskCacheKey) }.getOrNull()
            if (snapshot != null) {
                GalleryDiagnostics.recordThumbnailDiskHit()
                return SourceResult(
                    source = ImageSource(
                        file = snapshot.data,
                        diskCacheKey = diskCacheKey,
                        closeable = snapshot
                    ),
                    mimeType = "image/jpeg",
                    dataSource = DataSource.DISK
                )
            }
        }

        GalleryDiagnostics.recordThumbnailMiss()

        // 2. Android 10+ hardware-accelerated OS thumbnail lookup (~1-3ms)
        var bitmap: Bitmap? = null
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
                    bitmap = osThumb
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Fall through to fast EXIF-aware sampled stream decode below
            } finally {
                handle.dispose()
            }
        }

        // 3. Fast subsampled RGB_565 fallback decode with EXIF orientation correction
        if (bitmap == null) {
            bitmap = decodeFastSampledThumbnail(context, uri, targetWidth, targetHeight) ?: return null
        }

        // 4. Persist fetched thumbnail to Coil's DiskCache so future launches never re-decode
        if (writeDiskCache && diskCache != null && !bitmap.isRecycled) {
            persistToDiskCache(diskCache, diskCacheKey, bitmap)
        }

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun persistToDiskCache(
        diskCache: coil.disk.DiskCache,
        key: String,
        bitmap: Bitmap
    ) {
        val editor = runCatching { diskCache.openEditor(key) }.getOrNull() ?: return
        var committed = false
        try {
            val outFile = editor.data.toFile()
            outFile.outputStream().buffered().use { stream ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                stream.flush()
                if (!ok) {
                    editor.abort()
                    return
                }
            }
            editor.commit()
            committed = true
        } catch (_: Throwable) {
            // Do not crash rendering if disk is full or transiently unavailable
        } finally {
            if (!committed) {
                runCatching { editor.abort() }
            }
        }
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

        internal fun resolveDiskCacheKey(uri: Uri, targetWidth: Int, targetHeight: Int, explicitKey: String?): String {
            if (!explicitKey.isNullOrBlank()) return explicitKey
            val tier = if (maxOf(targetWidth, targetHeight) <= 180) 160 else 220
            return "thumb_${tier}_$uri"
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

            val clampedW = width.coerceIn(120, 320)
            val clampedH = height.coerceIn(120, 320)
            val resolvedKey = resolveDiskCacheKey(data, clampedW, clampedH, options.diskCacheKey)

            return MediaStoreThumbnailFetcher(
                context = context.applicationContext,
                uri = data,
                targetWidth = clampedW,
                targetHeight = clampedH,
                diskCacheKey = resolvedKey,
                imageLoader = imageLoader,
                readDiskCache = options.diskCachePolicy.readEnabled,
                writeDiskCache = options.diskCachePolicy.writeEnabled
            )
        }
    }
}

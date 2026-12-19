package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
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
 * On Android 10+ (API 29+), [ContentResolver.loadThumbnail] reads the OS-cached or EXIF-embedded
 * hardware thumbnail directly in ~1-3ms instead of opening and decoding a full 12MP-50MP source file.
 * Supports instant cooperative cancellation via [CancellationSignal] when items scroll out of view,
 * backed by [ThumbnailMemoryCache] for instantaneous back-scroll hits.
 */
class MediaStoreThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val options: Options,
    private val targetWidth: Int,
    private val targetHeight: Int
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val cacheKey = "ms_thumb_${targetWidth}x${targetHeight}_$uri"

        // 1. Instantaneous in-memory LRU hit (< 0.1ms)
        ThumbnailMemoryCache.get(cacheKey)?.let { cached ->
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, cached),
                isSampled = true,
                dataSource = DataSource.MEMORY_CACHE
            )
        }

        // 2. Android 10+ hardware-accelerated OS thumbnail lookup (~1-3ms)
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
                    ThumbnailMemoryCache.put(cacheKey, osThumb)
                    return DrawableResult(
                        drawable = BitmapDrawable(context.resources, osThumb),
                        isSampled = true,
                        dataSource = DataSource.DISK
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Fall through to fast sampled stream decode below
            } finally {
                handle.dispose()
            }
        }

        // 3. Fast subsampled RGB_565 fallback decode
        val decoded = decodeFastSampledThumbnail(context, uri, targetWidth, targetHeight) ?: return null
        ThumbnailMemoryCache.put(cacheKey, decoded)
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
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != ContentResolver.SCHEME_CONTENT) return null
            if (data.authority != MediaStore.AUTHORITY) return null

            val width = options.size.width.pxOrElse { Int.MAX_VALUE }
            val height = options.size.height.pxOrElse { Int.MAX_VALUE }

            // Use the ultra-fast MediaStore thumbnail pipeline only for small grid/strip thumbnails (<= 320px)
            // Full-resolution lightbox & export requests bypass this and decode the original image cleanly.
            if (width > 320 || height > 320) return null

            return MediaStoreThumbnailFetcher(
                context = context.applicationContext,
                uri = data,
                options = options,
                targetWidth = width.coerceIn(120, 320),
                targetHeight = height.coerceIn(120, 320)
            )
        }
    }
}

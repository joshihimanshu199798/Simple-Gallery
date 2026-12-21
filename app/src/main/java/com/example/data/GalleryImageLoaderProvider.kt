package com.example.data

import android.content.Context
import android.graphics.Bitmap
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.Dispatchers

/**
 * Process-scoped Coil [ImageLoader] singleton.
 * Prevents Activity recreation (rotation, theme switch, configuration change) from replacing
 * the ImageLoader and wiping the hot in-memory thumbnail cache.
 */
object GalleryImageLoaderProvider {
    @Volatile
    private var INSTANCE: ImageLoader? = null

    fun getOrCreate(context: Context): ImageLoader {
        INSTANCE?.let { return it }
        return synchronized(this) {
            INSTANCE?.let { return it }
            val appContext = context.applicationContext
            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
            val decodeDispatcher = Dispatchers.IO.limitedParallelism(cpuCores.coerceIn(2, 4))
            val fetchDispatcher = Dispatchers.IO.limitedParallelism(cpuCores.coerceIn(3, 5))
            val built = ImageLoader.Builder(appContext)
                .components {
                    add(MediaStoreThumbnailFetcher.Factory(appContext))
                }
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(0.25)
                        .strongReferencesEnabled(true)
                        .weakReferencesEnabled(true)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appContext.cacheDir.resolve("image_cache"))
                        .maxSizeBytes(200L * 1024 * 1024)
                        .build()
                }
                .fetcherDispatcher(fetchDispatcher)
                .decoderDispatcher(decodeDispatcher)
                .allowHardware(true)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .respectCacheHeaders(false)
                .crossfade(false)
                .build()
            INSTANCE = built
            Coil.setImageLoader(built)
            built
        }
    }
}

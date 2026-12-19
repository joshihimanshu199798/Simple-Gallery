package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil.Coil
import coil.request.Disposable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Fast in-memory LRU cache for decoded thumbnail & preview bitmaps, complementing Coil's
 * memory + persistent disk caches so previously viewed items render instantaneously on scroll.
 */
object ThumbnailMemoryCache {
    private val maxCacheKb: Int = run {
        val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemoryKb / 8).coerceIn(16 * 1024, 48 * 1024)
    }

    private val lruCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: String): Bitmap? {
        val cached = lruCache.get(key)
        return if (cached != null && !cached.isRecycled) cached else null
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            lruCache.put(key, bitmap)
        }
    }

    fun remove(key: String) {
        lruCache.remove(key)
    }

    fun clear() {
        lruCache.evictAll()
    }
}

/**
 * Viewport overscan prefetcher for virtualized [LazyVerticalGrid] feeds.
 * Preloads the next [overscanCount] thumbnails ahead of the visible window into Coil's
 * memory + disk cache and cancels in-flight prefetch requests that scrolled out of range.
 */
@Composable
fun PrefetchGridThumbnails(
    gridState: LazyGridState,
    photoPaths: List<String>,
    thumbSizePx: Int,
    headerItemOffset: Int = 0,
    overscanCount: Int = 18
) {
    val context = LocalContext.current
    val activeDisposables = remember { LinkedHashMap<String, Disposable>() }

    LaunchedEffect(gridState, photoPaths, thumbSizePx, headerItemOffset) {
        if (photoPaths.isEmpty()) return@LaunchedEffect
        val imageLoader = Coil.imageLoader(context)

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                0 to 0
            } else {
                visible.first().index to visible.last().index
            }
        }
            .distinctUntilChanged()
            .map { (firstGridIndex, lastGridIndex) ->
                val firstPhotoIdx = (firstGridIndex - headerItemOffset).coerceAtLeast(0)
                val lastPhotoIdx = (lastGridIndex - headerItemOffset).coerceAtLeast(0)
                val startPrefetch = (firstPhotoIdx - 6).coerceAtLeast(0)
                val endPrefetch = (lastPhotoIdx + overscanCount).coerceAtMost(photoPaths.lastIndex)
                startPrefetch..endPrefetch
            }
            .distinctUntilChanged()
            .collect { window ->
                val targetKeys = HashSet<String>((window.last - window.first + 1).coerceAtLeast(4))
                for (i in window) {
                    val path = photoPaths.getOrNull(i) ?: continue
                    if (path.isBlank()) continue
                    val key = "${thumbSizePx}_$path"
                    targetKeys.add(key)
                    if (!activeDisposables.containsKey(key)) {
                        val request = PhotoImageProcessor.buildThumbnailRequest(
                            context = context,
                            pathOrUri = path,
                            widthPx = thumbSizePx,
                            heightPx = thumbSizePx
                        )
                        activeDisposables[key] = imageLoader.enqueue(request)
                    }
                }

                // Cancel and evict prefetch requests that moved out of the overscan window
                val iterator = activeDisposables.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (entry.key !in targetKeys) {
                        entry.value.dispose()
                        iterator.remove()
                    }
                }
            }
    }
}

/**
 * Helper to choose fast, crisp grid thumbnail decode dimensions (160–260px) so grids
 * never decode full-resolution photos during scrolling.
 */
fun optimalGridThumbSizePx(gridColumns: Int): Int {
    return if (gridColumns >= 4) 160 else 220
}

/**
 * Enqueues immediate prefetch of small thumbnails for a list of paths (e.g., initial viewport).
 */
fun warmThumbnailBatch(
    context: Context,
    paths: List<String>,
    sizePx: Int = 220,
    maxCount: Int = 36
) {
    val imageLoader = Coil.imageLoader(context)
    paths.asSequence()
        .filter { it.isNotBlank() }
        .take(maxCount)
        .forEach { path ->
            imageLoader.enqueue(
                PhotoImageProcessor.buildThumbnailRequest(context, path, sizePx, sizePx)
            )
        }
}

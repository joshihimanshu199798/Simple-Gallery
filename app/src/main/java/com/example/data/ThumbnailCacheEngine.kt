package com.example.data

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil.Coil
import coil.request.Disposable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * Lightweight auxiliary LRU cache for decoded thumbnail bitmaps used outside Coil.
 * Memory-capped conservatively (8-16 MB) and trims cleanly under OS memory pressure.
 */
object ThumbnailMemoryCache {
    private val maxCacheKb: Int = run {
        val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemoryKb / 16).coerceIn(8 * 1024, 16 * 1024)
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

    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> lruCache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> lruCache.trimToSize(maxCacheKb / 2)
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> lruCache.trimToSize((maxCacheKb * 3) / 4)
        }
    }

    fun clear() {
        lruCache.evictAll()
    }
}

/**
 * Computes the direction- and velocity-adaptive prefetch index range.
 * Extracted as a pure function so behavior is directly testable.
 */
data class PrefetchWindow(
    val range: IntRange,
    val direction: Int, // 1 = forward/down, -1 = backward/up
    val shouldSkipBurst: Boolean
)

fun computeSmartPrefetchWindow(
    firstPhotoIndex: Int,
    lastPhotoIndex: Int,
    lastIndexBound: Int,
    previousFirstIndex: Int,
    previousDirection: Int,
    overscanAhead: Int = 24,
    overscanBehind: Int = 4
): PrefetchWindow {
    if (lastIndexBound < 0) return PrefetchWindow(IntRange.EMPTY, previousDirection, false)

    val delta = firstPhotoIndex - previousFirstIndex
    val direction = when {
        delta > 0 -> 1
        delta < 0 -> -1
        else -> previousDirection
    }

    val absSpeed = abs(delta)
    // During very fast flings (> 20 items per tick), tighten overscan to keep decoders
    // responsive for the visible landing viewport rather than wasting I/O on skipped rows.
    val isHighSpeedFling = absSpeed > 20
    val effectiveAhead = if (isHighSpeedFling) (overscanAhead / 3).coerceAtLeast(6) else overscanAhead
    val effectiveBehind = if (isHighSpeedFling) 2 else overscanBehind

    val safeFirst = firstPhotoIndex.coerceIn(0, lastIndexBound)
    val safeLast = lastPhotoIndex.coerceIn(safeFirst, lastIndexBound)

    val start = if (direction >= 0) {
        (safeFirst - effectiveBehind).coerceAtLeast(0)
    } else {
        (safeFirst - effectiveAhead).coerceAtLeast(0)
    }
    val end = if (direction >= 0) {
        (safeLast + effectiveAhead).coerceAtMost(lastIndexBound)
    } else {
        (safeLast + effectiveBehind).coerceAtMost(lastIndexBound)
    }
    return PrefetchWindow(start..end, direction, isHighSpeedFling)
}

/**
 * Direction-aware, velocity-adaptive thumbnail prefetcher for [LazyVerticalGrid] feeds.
 * - Accepts [photos] directly with zero full-library String list copy.
 * - Reports scrolling state to [ScrollPriorityCoordinator] so background indexing yields.
 * - Cancels obsolete in-flight requests immediately when scrolling reverses or moves past items.
 * - Checks Coil's memory cache before enqueuing to avoid redundant work.
 */
@Composable
@JvmName("PrefetchGridThumbnailsForPhotos")
fun PrefetchGridThumbnails(
    gridState: LazyGridState,
    photos: List<PhotoEntity>,
    thumbSizePx: Int,
    headerItemOffset: Int = 0,
    overscanCount: Int = 24
) {
    val context = LocalContext.current
    val activeDisposables = remember { LinkedHashMap<String, Disposable>() }

    // Ensure scrolling flag resets cleanly when leaving screen
    DisposableEffect(gridState) {
        onDispose {
            ScrollPriorityCoordinator.setScrolling(false)
            activeDisposables.values.forEach { it.dispose() }
            activeDisposables.clear()
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                ScrollPriorityCoordinator.setScrolling(scrolling)
            }
    }

    LaunchedEffect(gridState, photos, thumbSizePx, headerItemOffset) {
        if (photos.isEmpty()) return@LaunchedEffect
        val imageLoader = Coil.imageLoader(context)
        val memoryCache = imageLoader.memoryCache
        var previousFirstIdx = 0
        var previousDirection = 1

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                0 to 0
            } else {
                visible.first().index to visible.last().index
            }
        }
            .distinctUntilChanged()
            .collect { (firstGridIndex, lastGridIndex) ->
                val firstPhotoIdx = (firstGridIndex - headerItemOffset).coerceAtLeast(0)
                val lastPhotoIdx = (lastGridIndex - headerItemOffset).coerceAtLeast(0)

                val windowResult = computeSmartPrefetchWindow(
                    firstPhotoIndex = firstPhotoIdx,
                    lastPhotoIndex = lastPhotoIdx,
                    lastIndexBound = photos.lastIndex,
                    previousFirstIndex = previousFirstIdx,
                    previousDirection = previousDirection,
                    overscanAhead = overscanCount,
                    overscanBehind = 4
                )
                val reversed = windowResult.direction != previousDirection
                previousFirstIdx = firstPhotoIdx
                previousDirection = windowResult.direction
                if (firstGridIndex > 0) {
                    ScrollPriorityCoordinator.markScrollPulse()
                }

                // Immediately cancel obsolete requests on direction reversal
                if (reversed && activeDisposables.isNotEmpty()) {
                    val iter = activeDisposables.entries.iterator()
                    while (iter.hasNext()) {
                        val entry = iter.next()
                        entry.value.dispose()
                        iter.remove()
                    }
                }

                val window = windowResult.range
                val targetKeys = HashSet<String>((window.last - window.first + 1).coerceAtLeast(4))
                val indicesToLoad = if (windowResult.direction >= 0) {
                    window
                } else {
                    window.reversed()
                }

                for (i in indicesToLoad) {
                    val photoItem = photos.getOrNull(i) ?: continue
                    val path = photoItem.filePath
                    if (path.isBlank()) continue
                    val tier = if (thumbSizePx <= 180) 160 else 220
                    val version = "${photoItem.sizeBytes}_${photoItem.dateTaken}"
                    val key = "thumb_${tier}_${path}_$version"
                    targetKeys.add(key)

                    // Skip enqueuing if already hot in Coil's memory cache
                    if (memoryCache?.get(coil.memory.MemoryCache.Key(key)) != null) {
                        GalleryDiagnostics.recordThumbnailMemoryHit()
                        continue
                    }
                    if (!activeDisposables.containsKey(key)) {
                        val request = PhotoImageProcessor.buildThumbnailRequest(
                            context = context,
                            pathOrUri = path,
                            widthPx = thumbSizePx,
                            heightPx = thumbSizePx,
                            cacheVersion = version
                        )
                        activeDisposables[key] = imageLoader.enqueue(request)
                    }
                }

                // Cancel and evict prefetch requests outside the current window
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

@Composable
fun PrefetchGridThumbnails(
    gridState: LazyGridState,
    photoPaths: List<String>,
    thumbSizePx: Int,
    headerItemOffset: Int = 0,
    overscanCount: Int = 24
) {
    val context = LocalContext.current
    val activeDisposables = remember { LinkedHashMap<String, Disposable>() }

    DisposableEffect(gridState) {
        onDispose {
            ScrollPriorityCoordinator.setScrolling(false)
            activeDisposables.values.forEach { it.dispose() }
            activeDisposables.clear()
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                ScrollPriorityCoordinator.setScrolling(scrolling)
            }
    }

    LaunchedEffect(gridState, photoPaths, thumbSizePx, headerItemOffset) {
        if (photoPaths.isEmpty()) return@LaunchedEffect
        val imageLoader = Coil.imageLoader(context)
        val memoryCache = imageLoader.memoryCache
        var previousFirstIdx = 0
        var previousDirection = 1
        val tier = if (thumbSizePx <= 180) 160 else 220

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) 0 to 0 else visible.first().index to visible.last().index
        }
            .distinctUntilChanged()
            .collect { (firstGridIndex, lastGridIndex) ->
                val firstPhotoIdx = (firstGridIndex - headerItemOffset).coerceAtLeast(0)
                val lastPhotoIdx = (lastGridIndex - headerItemOffset).coerceAtLeast(0)
                val windowResult = computeSmartPrefetchWindow(
                    firstPhotoIndex = firstPhotoIdx,
                    lastPhotoIndex = lastPhotoIdx,
                    lastIndexBound = photoPaths.lastIndex,
                    previousFirstIndex = previousFirstIdx,
                    previousDirection = previousDirection,
                    overscanAhead = overscanCount,
                    overscanBehind = 4
                )
                val reversed = windowResult.direction != previousDirection
                previousFirstIdx = firstPhotoIdx
                previousDirection = windowResult.direction
                if (reversed && activeDisposables.isNotEmpty()) {
                    activeDisposables.values.forEach { it.dispose() }
                    activeDisposables.clear()
                }
                val targetKeys = HashSet<String>((windowResult.range.last - windowResult.range.first + 1).coerceAtLeast(4))
                val order = if (windowResult.direction >= 0) windowResult.range else windowResult.range.reversed()
                for (i in order) {
                    val path = photoPaths.getOrNull(i) ?: continue
                    if (path.isBlank()) continue
                    val key = "thumb_${tier}_$path"
                    targetKeys.add(key)
                    if (memoryCache?.get(coil.memory.MemoryCache.Key(key)) != null) continue
                    if (!activeDisposables.containsKey(key)) {
                        activeDisposables[key] = imageLoader.enqueue(
                            PhotoImageProcessor.buildThumbnailRequest(context, path, thumbSizePx, thumbSizePx)
                        )
                    }
                }
                val iter = activeDisposables.entries.iterator()
                while (iter.hasNext()) {
                    val entry = iter.next()
                    if (entry.key !in targetKeys) {
                        entry.value.dispose()
                        iter.remove()
                    }
                }
            }
    }
}

/**
 * Helper to choose fast, crisp grid thumbnail decode dimensions (160–220px) so grids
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
    val memoryCache = imageLoader.memoryCache
    val tier = if (sizePx <= 180) 160 else 220
    paths.asSequence()
        .filter { it.isNotBlank() }
        .take(maxCount)
        .forEach { path ->
            val key = coil.memory.MemoryCache.Key("thumb_${tier}_$path")
            if (memoryCache?.get(key) == null) {
                imageLoader.enqueue(
                    PhotoImageProcessor.buildThumbnailRequest(context, path, sizePx, sizePx)
                )
            }
        }
}

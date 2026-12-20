package com.example.performance

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.GalleryDatabase
import com.example.data.MediaStoreThumbnailFetcher
import com.example.data.PhotoEntity
import com.example.data.ScrollPriorityCoordinator
import com.example.data.ThumbnailMemoryCache
import com.example.data.computeSmartPrefetchWindow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryPerformanceTest {

    private lateinit var db: GalleryDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ScrollPriorityCoordinator.resetForTest()
        ThumbnailMemoryCache.clear()
    }

    @After
    fun tearDown() {
        db.close()
        ScrollPriorityCoordinator.resetForTest()
        ThumbnailMemoryCache.clear()
    }

    @Test
    fun smartPrefetchWindow_adaptsToScrollDirectionAndHighSpeedFlings() {
        // Scrolling forward/down: +24 ahead, -4 behind
        val down = computeSmartPrefetchWindow(
            firstPhotoIndex = 30,
            lastPhotoIndex = 44,
            lastIndexBound = 5999,
            previousFirstIndex = 24,
            previousDirection = 1,
            overscanAhead = 24,
            overscanBehind = 4
        )
        assertEquals(1, down.direction)
        assertFalse(down.shouldSkipBurst)
        assertEquals(26..68, down.range)

        // Scrolling backward/up: -24 ahead (up), +4 behind (down)
        val up = computeSmartPrefetchWindow(
            firstPhotoIndex = 30,
            lastPhotoIndex = 44,
            lastIndexBound = 5999,
            previousFirstIndex = 36,
            previousDirection = 1,
            overscanAhead = 24,
            overscanBehind = 4
        )
        assertEquals(-1, up.direction)
        assertFalse(up.shouldSkipBurst)
        assertEquals(6..48, up.range)

        // High-speed fling down (> 20 item jump): tightens overscan to avoid wasting decoders
        val fling = computeSmartPrefetchWindow(
            firstPhotoIndex = 300,
            lastPhotoIndex = 314,
            lastIndexBound = 5999,
            previousFirstIndex = 100,
            previousDirection = 1,
            overscanAhead = 24,
            overscanBehind = 4
        )
        assertEquals(1, fling.direction)
        assertTrue(fling.shouldSkipBurst)
        assertEquals(298..322, fling.range)
    }

    @Test
    fun scrollPriorityCoordinator_pausesBackgroundDuringScrollAndFullscreen() {
        assertFalse(ScrollPriorityCoordinator.shouldPauseBackgroundWork(settleCooldownMs = 0L))

        ScrollPriorityCoordinator.setScrolling(true)
        assertTrue(ScrollPriorityCoordinator.shouldPauseBackgroundWork())

        ScrollPriorityCoordinator.setScrolling(false)
        assertTrue("Settle cooldown should briefly keep background paused", ScrollPriorityCoordinator.shouldPauseBackgroundWork(450L))
        assertFalse(ScrollPriorityCoordinator.shouldPauseBackgroundWork(settleCooldownMs = 0L))

        ScrollPriorityCoordinator.setViewingFullScreen(true)
        assertTrue(ScrollPriorityCoordinator.shouldPauseBackgroundWork(settleCooldownMs = 0L))

        ScrollPriorityCoordinator.setViewingFullScreen(false)
        assertFalse(ScrollPriorityCoordinator.shouldPauseBackgroundWork(settleCooldownMs = 0L))
    }

    @Test
    fun exifOrientation_rotates90And270BitmapsCorrectly() {
        val landscape = Bitmap.createBitmap(160, 100, Bitmap.Config.RGB_565)
        val rot90 = MediaStoreThumbnailFetcher.applyExifOrientation(landscape, ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals(100, rot90.width)
        assertEquals(160, rot90.height)

        val rot270 = MediaStoreThumbnailFetcher.applyExifOrientation(rot90, ExifInterface.ORIENTATION_ROTATE_270)
        assertEquals(160, rot270.width)
        assertEquals(100, rot270.height)
        rot270.recycle()
    }

    @Test
    fun thumbnailMemoryCache_evictsOnCriticalMemoryPressure() {
        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.RGB_565)
        ThumbnailMemoryCache.put("k1", bmp)
        assertEquals(bmp, ThumbnailMemoryCache.get("k1"))

        ThumbnailMemoryCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertNull(ThumbnailMemoryCache.get("k1"))
        bmp.recycle()
    }

    @Test
    fun benchmark_largeLibraries_1000_3000_6000_photos() = runBlocking {
        val dao = db.photoDao()
        val now = System.currentTimeMillis()
        val albums = listOf("Camera", "Travel", "Screenshots", "Family", "Downloads")
        val tagOptions = listOf("Camera,Outdoor", "Travel,Ocean", "Screenshots,App", "Family,Portrait", "Downloads,Art")

        fun buildPhotos(count: Int): List<PhotoEntity> = List(count) { idx ->
            PhotoEntity(
                title = "IMG_$idx",
                filePath = "content://media/external/images/media/${idx + 1}",
                albumName = albums[idx % albums.size],
                dateTaken = now - (idx * 3600_000L),
                width = 4032,
                height = 3024,
                sizeBytes = 2_400_000L + (idx % 500) * 1024L,
                mimeType = "image/jpeg",
                tags = tagOptions[idx % tagOptions.size],
                notes = "Sample metadata description for benchmarking row size #$idx",
                isFavorite = idx % 17 == 0,
                isVideo = idx % 29 == 0
            )
        }

        for (size in listOf(1000, 3000, 6000)) {
            db.clearAllTables()
            val sample = buildPhotos(size)

            val insertMs = measureNanoTime {
                // First instant viewport batch + 600-row chunks
                dao.insertPhotos(sample.take(24))
                sample.drop(24).chunked(600).forEach { dao.insertPhotos(it) }
            } / 1_000_000.0

            val fullReadMs = measureNanoTime {
                val rows = dao.getAllPhotosOnce()
                assertEquals(size, rows.size)
            } / 1_000_000.0

            val syncIndexReadMs = measureNanoTime {
                val rows = dao.getSyncIndexRowsOnce()
                assertEquals(size, rows.size)
            } / 1_000_000.0

            val visibleFlowMs = measureNanoTime {
                val rows = dao.observeVisiblePhotos().first()
                assertEquals(size, rows.size)
                assertTrue(rows.first().dateTaken >= rows.last().dateTaken)
            } / 1_000_000.0

            println(
                "BENCHMARK[$size]: insert=${"%.2f".format(insertMs)}ms | " +
                    "fullRead=${"%.2f".format(fullReadMs)}ms | " +
                    "syncIndexRead=${"%.2f".format(syncIndexReadMs)}ms | " +
                    "visibleSortedFlow=${"%.2f".format(visibleFlowMs)}ms"
            )
        }

        // Measure 6,000-item in-memory compute optimizations
        val photos6k = buildPhotos(6000)

        val legacyTagsMs = measureNanoTime {
            val res = photos6k.flatMap { it.tagList }.distinct().sorted()
            assertTrue(res.isNotEmpty())
        } / 1_000_000.0

        val singlePassTagsMs = measureNanoTime {
            val seen = HashSet<String>(64)
            for (p in photos6k) {
                for (t in p.tagList) {
                    if (t != "Edited" && t != "Favorites") seen.add(t)
                }
            }
            val res = seen.sorted()
            assertTrue(res.isNotEmpty())
        } / 1_000_000.0

        val legacyFeaturedMs = measureNanoTime {
            val c = photos6k.filter { it.matchesCategory("Camera") }.size
            val f = photos6k.filter { it.isFavorite }.size
            val s = photos6k.filter { it.matchesCategory("Screenshots") }.size
            val v = photos6k.filter { it.isVideo }.size
            assertTrue(c > 0 && f > 0 && s > 0 && v > 0)
        } / 1_000_000.0

        val singlePassFeaturedMs = measureNanoTime {
            var c = 0; var f = 0; var s = 0; var v = 0
            for (p in photos6k) {
                if (p.matchesCategory("Camera")) c++
                if (p.isFavorite) f++
                if (p.matchesCategory("Screenshots")) s++
                if (p.isVideo) v++
            }
            assertTrue(c > 0 && f > 0 && s > 0 && v > 0)
        } / 1_000_000.0

        val dateGroupMs = measureNanoTime {
            val groups = LinkedHashMap<String, MutableList<PhotoEntity>>()
            for (p in photos6k) {
                groups.getOrPut(p.relativeDateGroup(now)) { ArrayList() }.add(p)
            }
            assertTrue(groups.isNotEmpty())
        } / 1_000_000.0

        println(
            "BENCHMARK[6000_CPU]: tags legacy=${"%.2f".format(legacyTagsMs)}ms vs singlePass=${"%.2f".format(singlePassTagsMs)}ms | " +
                "featured 4xFilter=${"%.2f".format(legacyFeaturedMs)}ms vs singlePass=${"%.2f".format(singlePassFeaturedMs)}ms | " +
                "dateGrouping(now off-main)=${"%.2f".format(dateGroupMs)}ms"
        )
    }
}

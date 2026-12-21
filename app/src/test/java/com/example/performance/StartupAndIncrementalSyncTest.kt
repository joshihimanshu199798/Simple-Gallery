package com.example.performance

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.neural.NeuralIntelligenceCore
import com.example.data.FaceIndexStatusEntity
import com.example.data.GalleryDatabase
import com.example.data.GalleryDiagnostics
import com.example.data.GalleryImageLoaderProvider
import com.example.data.GalleryRepository
import com.example.data.MediaStoreImageRepository
import com.example.data.MediaStoreThumbnailFetcher
import com.example.data.PhotoEntity
import com.example.data.PhotoIntelligenceEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndIncrementalSyncTest {

    private lateinit var context: Context
    private lateinit var db: GalleryDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        GalleryDiagnostics.resetForTest()
    }

    @After
    fun tearDown() {
        db.close()
        GalleryDiagnostics.resetForTest()
    }

    @Test
    fun imageLoaderProvider_returnsSameSingletonAcrossActivityRecreations() {
        val first = GalleryImageLoaderProvider.getOrCreate(context)
        val second = GalleryImageLoaderProvider.getOrCreate(context)
        assertSame(first, second)
        assertNotNull(first.memoryCache)
        assertNotNull(first.diskCache)
    }

    @Test
    fun thumbnailFetcher_resolvesStableVersionedDiskCacheKey() {
        val uri = Uri.parse("content://media/external/images/media/99")
        val explicit = MediaStoreThumbnailFetcher.resolveDiskCacheKey(
            uri = uri,
            targetWidth = 220,
            targetHeight = 220,
            explicitKey = "thumb_220_content://media/external/images/media/99_4096_170000"
        )
        val fallback = MediaStoreThumbnailFetcher.resolveDiskCacheKey(
            uri = uri,
            targetWidth = 160,
            targetHeight = 160,
            explicitKey = null
        )
        assertEquals("thumb_220_content://media/external/images/media/99_4096_170000", explicit)
        assertEquals("thumb_160_content://media/external/images/media/99", fallback)
    }

    @Test
    fun sync_skipsEntirelyWhenMediaStoreCheckpointIsUnchanged() = runTest {
        // Grant permission via Robolectric shadow application
        val shadowApp = org.robolectric.Shadows.shadowOf(context as android.app.Application)
        shadowApp.grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES)

        val dao = db.photoDao()
        dao.insertPhoto(
            PhotoEntity(
                title = "Existing",
                filePath = "content://media/external/images/media/1",
                albumName = "Camera",
                dateTaken = 1_700_000_000_000L,
                width = 4000,
                height = 3000,
                sizeBytes = 1_200_000L
            )
        )

        val prefs = context.getSharedPreferences("simple_gallery_prefs", Context.MODE_PRIVATE)
        val currentVersion = MediaStoreImageRepository.getMediaStoreVersion(context) ?: ""
        val currentGen = MediaStoreImageRepository.getMediaStoreGeneration(context)
        prefs.edit()
            .putBoolean("ms_index_completed", true)
            .putString("ms_checkpoint_permission_scope", MediaStoreImageRepository.SCOPE_FULL)
            .putString("ms_checkpoint_version", currentVersion)
            .putLong("ms_checkpoint_generation", currentGen)
            .commit()

        val repo = GalleryRepository(context, dao)
        val added = repo.syncDeviceMediaStorePhotos(forceRescan = false)
        assertEquals(0, added)

        val snap = GalleryDiagnostics.snapshot()
        // On API 36 Robolectric where MediaStore generation is readable (>= 0), checkpoint matches -> instant 0-row no-op
        if (currentGen >= 0L) {
            assertEquals(GalleryDiagnostics.SyncReason.CHECKPOINT_UNCHANGED, snap.lastSyncReason)
            assertEquals(0, snap.lastMediaStoreRowsScanned)
            assertEquals(0, snap.lastRoomRowsReprocessed)
            assertEquals(0, snap.totalFullReconciliations)
        }
    }

    @Test
    fun idempotentAiAndFaceMetadataQueries_skipUnchangedPhotosAndDetectModified() = runTest {
        val dao = db.photoDao()
        val id1 = dao.insertPhoto(
            PhotoEntity(
                title = "Unchanged",
                filePath = "content://media/external/images/media/10",
                albumName = "Camera",
                dateTaken = 1000L,
                width = 1920,
                height = 1080,
                sizeBytes = 500_000L
            )
        )
        val id2 = dao.insertPhoto(
            PhotoEntity(
                title = "Modified",
                filePath = "content://media/external/images/media/11",
                albumName = "Camera",
                dateTaken = 2000L,
                width = 1920,
                height = 1080,
                sizeBytes = 600_000L
            )
        )

        dao.upsertPhotoIntelligence(
            PhotoIntelligenceEntity(
                photoId = id1,
                dateTaken = 1000L,
                dHash = 1L,
                visualEmbeddingBlob = ByteArray(16),
                qualityScore = 0.8f,
                sharpness = 0.8f,
                exposureScore = 0.8f,
                noiseLevel = 0.1f,
                isBlurry = false,
                sceneLabels = "outdoor",
                isScreenshotOrDoc = false,
                modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID,
                analyzedAt = 1000L
            )
        )
        dao.upsertPhotoIntelligence(
            PhotoIntelligenceEntity(
                photoId = id2,
                dateTaken = 1500L, // outdated dateTaken -> must reprocess
                dHash = 2L,
                visualEmbeddingBlob = ByteArray(16),
                qualityScore = 0.7f,
                sharpness = 0.7f,
                exposureScore = 0.7f,
                noiseLevel = 0.1f,
                isBlurry = false,
                sceneLabels = "indoor",
                isScreenshotOrDoc = false,
                modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID,
                analyzedAt = 1500L
            )
        )
        dao.upsertFaceIndexStatus(
            FaceIndexStatusEntity(
                photoId = id1,
                photoDateTaken = 1000L,
                status = "DONE",
                faceCount = 1,
                modelId = "local_fallback",
                indexedAt = 1000L
            )
        )
        dao.upsertFaceIndexStatus(
            FaceIndexStatusEntity(
                photoId = id2,
                photoDateTaken = 1500L, // outdated dateTaken -> must re-index
                status = "DONE",
                faceCount = 1,
                modelId = "local_fallback",
                indexedAt = 1500L
            )
        )

        val meta = dao.getNonVideoVisibleMetaOnce()
        val intelMap = dao.getPhotoIntelligenceMetaOnce().associateBy { it.photoId }
        val faceMap = dao.getFaceIndexStatusMetaOnce().associateBy { it.photoId }

        val pendingAi = meta.filter { m ->
            val r = intelMap[m.id]
            r == null || r.modelId != NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID || r.dateTaken != m.dateTaken
        }
        val pendingFace = meta.filter { m ->
            val s = faceMap[m.id]
            s == null || s.status == "RETRY" || s.photoDateTaken != m.dateTaken
        }

        assertEquals(listOf(id2), pendingAi.map { it.id })
        assertEquals(listOf(id2), pendingFace.map { it.id })
    }

    @Test
    fun benchmark_indexedDeltaLookupVsFullTableScan_1k_3k_6k() = runTest {
        val dao = db.photoDao()
        val now = System.currentTimeMillis()
        for (size in listOf(1000, 3000, 6000)) {
            db.clearAllTables()
            val batch = List(size) { i ->
                PhotoEntity(
                    title = "IMG_$i",
                    filePath = "content://media/external/images/media/${i + 1}",
                    albumName = "Camera",
                    dateTaken = now - i * 10_000L,
                    width = 4032,
                    height = 3024,
                    sizeBytes = 2_000_000L + i
                )
            }
            batch.chunked(600).forEach { dao.insertPhotos(it) }

            val deltaPaths = (1..5).map { "content://media/external/images/media/$it" }

            val fullScanMs = measureNanoTime {
                val rows = dao.getSyncIndexRowsOnce()
                assertEquals(size, rows.size)
            } / 1_000_000.0

            val indexedDeltaMs = measureNanoTime {
                val rows = dao.getSyncIndexRowsByPaths(deltaPaths)
                assertEquals(5, rows.size)
            } / 1_000_000.0

            val reconcileLiteMs = measureNanoTime {
                val rows = dao.getReconcileRowsOnce()
                assertEquals(size, rows.size)
            } / 1_000_000.0

            val allPhotosMs = measureNanoTime {
                val rows = dao.getAllPhotosOnce()
                assertEquals(size, rows.size)
            } / 1_000_000.0

            assertTrue(indexedDeltaMs < fullScanMs + 5.0)
            println(
                "STARTUP_BENCH[$size]: fullSyncIndex=${"%.2f".format(fullScanMs)}ms | " +
                    "indexed5RowDelta=${"%.2f".format(indexedDeltaMs)}ms | " +
                    "reconcileLite=${"%.2f".format(reconcileLiteMs)}ms vs fullAllPhotos=${"%.2f".format(allPhotosMs)}ms"
            )
        }
    }
}

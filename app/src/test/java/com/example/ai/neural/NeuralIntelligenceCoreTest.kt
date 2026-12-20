package com.example.ai.neural

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FaceEmbeddingCodec
import com.example.data.GalleryDatabase
import com.example.data.MemoryCollectionEngine
import com.example.data.PhotoEntity
import com.example.data.PhotoIntelligenceEntity
import com.example.data.SmartSearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NeuralIntelligenceCoreTest {

    private lateinit var context: Context
    private lateinit var database: GalleryDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun createSharpCheckerBitmap(size: Int = 128): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dark = Paint().apply { color = Color.rgb(32, 32, 32) }
        val light = Paint().apply { color = Color.rgb(220, 220, 220) }
        val cell = 8
        for (y in 0 until size step cell) {
            for (x in 0 until size step cell) {
                val p = if (((x / cell) + (y / cell)) % 2 == 0) light else dark
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), p)
            }
        }
        return bmp
    }

    private fun createFlatBlurryBitmap(size: Int = 128, r: Int = 120, g: Int = 120, b: Int = 120): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(r, g, b))
        return bmp
    }

    private fun createNatureSceneBitmap(size: Int = 128): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Blue sky upper half
        canvas.drawRect(0f, 0f, size.toFloat(), size * 0.5f, Paint().apply { color = Color.rgb(90, 160, 235) })
        // Green grass lower half
        canvas.drawRect(0f, size * 0.5f, size.toFloat(), size.toFloat(), Paint().apply { color = Color.rgb(65, 165, 70) })
        return bmp
    }

    private fun createDocumentBitmap(size: Int = 128): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(245, 245, 242))
        val ink = Paint().apply { color = Color.rgb(60, 60, 60); strokeWidth = 2f }
        for (y in 20 until size - 20 step 14) {
            canvas.drawLine(18f, y.toFloat(), (size - 22).toFloat(), y.toFloat(), ink)
        }
        return bmp
    }

    private fun createGradientBitmap(size: Int = 128, horizontalFlip: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val tx = if (horizontalFlip) (size - 1 - x) else x
                val r = ((tx * 255) / size).coerceIn(0, 255)
                val g = ((y * 255) / size).coerceIn(0, 255)
                val b = (((size - tx) * 180) / size).coerceIn(0, 255)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return bmp
    }

    private fun samplePhoto(
        id: Long,
        title: String = "Photo $id",
        album: String = "Camera Roll",
        dateTaken: Long = System.currentTimeMillis() - id * 60_000L
    ) = PhotoEntity(
        id = id,
        title = title,
        filePath = "/storage/emulated/0/DCIM/$title.jpg",
        albumName = album,
        dateTaken = dateTaken,
        width = 1920,
        height = 1080,
        sizeBytes = 1_500_000L
    )

    @Test
    fun qualityMetrics_distinguishesSharpFromBlurryAndPoorExposure() {
        val sharp = createSharpCheckerBitmap()
        val blurry = createFlatBlurryBitmap(r = 120, g = 120, b = 120)
        val overexposed = createFlatBlurryBitmap(r = 252, g = 252, b = 252)

        try {
            val sharpM = NeuralIntelligenceCore.computeQualityMetrics(sharp)
            val blurryM = NeuralIntelligenceCore.computeQualityMetrics(blurry)
            val overM = NeuralIntelligenceCore.computeQualityMetrics(overexposed)

            assertFalse("Checkerboard should be sharp", sharpM.isBlurry)
            assertTrue("Flat image should be marked blurry", blurryM.isBlurry)
            assertTrue("Sharp score should exceed blurry score", sharpM.qualityScore > blurryM.qualityScore)
            assertTrue("Balanced exposure should beat blown white exposure", blurryM.exposureScore > overM.exposureScore)
        } finally {
            sharp.recycle()
            blurry.recycle()
            overexposed.recycle()
        }
    }

    @Test
    fun dHash_detectsIdenticalResizedAndDistinctImages() {
        val original = createGradientBitmap(128, horizontalFlip = false)
        val resized = Bitmap.createScaledBitmap(original, 64, 64, true)
        val flipped = createGradientBitmap(128, horizontalFlip = true)

        try {
            val hOrig = NeuralIntelligenceCore.computeDHash64(original)
            val hResized = NeuralIntelligenceCore.computeDHash64(resized)
            val hFlipped = NeuralIntelligenceCore.computeDHash64(flipped)

            assertEquals(0, NeuralIntelligenceCore.hammingDistance(hOrig, hOrig))
            assertTrue(
                "Resized copy should have very small Hamming distance",
                NeuralIntelligenceCore.hammingDistance(hOrig, hResized) <= 4
            )
            assertTrue(
                "Opposite gradient should have large Hamming distance",
                NeuralIntelligenceCore.hammingDistance(hOrig, hFlipped) > 20
            )
        } finally {
            original.recycle()
            resized.recycle()
            flipped.recycle()
        }
    }

    @Test
    fun duplicateGrouping_selectsSharpestNonBlurryBestShot() {
        val recBlurry = PhotoIntelligenceEntity(
            photoId = 1L,
            dateTaken = 1000L,
            dHash = 0b10101010L,
            visualEmbeddingBlob = ByteArray(0),
            qualityScore = 0.20f,
            sharpness = 0.10f,
            exposureScore = 0.6f,
            noiseLevel = 0.2f,
            isBlurry = true,
            sceneLabels = "",
            isScreenshotOrDoc = false,
            modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID,
            analyzedAt = 1000L
        )
        val recSharp = recBlurry.copy(
            photoId = 2L,
            dHash = 0b10101011L, // Hamming distance 1 (near duplicate)
            qualityScore = 0.85f,
            sharpness = 0.82f,
            isBlurry = false
        )
        val recDifferent = recBlurry.copy(
            photoId = 3L,
            dHash = 0x0F0F0F0FL.inv(),
            qualityScore = 0.90f,
            sharpness = 0.90f,
            isBlurry = false
        )

        val groups = NeuralIntelligenceCore.findDuplicateGroups(listOf(recBlurry, recSharp, recDifferent))
        assertEquals(1, groups.size)
        assertEquals(2L, groups.first().representativePhotoId)
        assertTrue(groups.first().isNearExact)
        assertEquals(listOf(1L, 2L), groups.first().photoIds.sorted())
    }

    @Test
    fun visualEmbedding_ranksSimilarImagesFirst() {
        val nature = createNatureSceneBitmap()
        val natureSmall = Bitmap.createScaledBitmap(nature, 72, 72, true)
        val doc = createDocumentBitmap()

        try {
            val embNature = NeuralIntelligenceCore.computeCompactVisualEmbedding64(nature)
            val embNatureSmall = NeuralIntelligenceCore.computeCompactVisualEmbedding64(natureSmall)
            val embDoc = NeuralIntelligenceCore.computeCompactVisualEmbedding64(doc)

            val candidates = listOf(
                PhotoIntelligenceEntity(
                    photoId = 10L, dateTaken = 1L, dHash = 0L,
                    visualEmbeddingBlob = FaceEmbeddingCodec.encode(embNatureSmall),
                    qualityScore = 0.7f, sharpness = 0.6f, exposureScore = 0.8f, noiseLevel = 0.1f,
                    isBlurry = false, sceneLabels = "Nature", isScreenshotOrDoc = false,
                    modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID, analyzedAt = 1L
                ),
                PhotoIntelligenceEntity(
                    photoId = 20L, dateTaken = 2L, dHash = 1L,
                    visualEmbeddingBlob = FaceEmbeddingCodec.encode(embDoc),
                    qualityScore = 0.7f, sharpness = 0.6f, exposureScore = 0.8f, noiseLevel = 0.1f,
                    isBlurry = false, sceneLabels = "Document", isScreenshotOrDoc = true,
                    modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID, analyzedAt = 2L
                )
            )

            val ranked = NeuralIntelligenceCore.rankVisuallySimilar(embNature, candidates, minSimilarity = 0.5f)
            assertTrue(ranked.isNotEmpty())
            assertEquals(10L, ranked.first().first)
        } finally {
            nature.recycle()
            natureSmall.recycle()
            doc.recycle()
        }
    }

    @Test
    fun conservativeSceneLabels_detectNatureDocumentAndNight() {
        val nature = createNatureSceneBitmap()
        val doc = createDocumentBitmap()
        val night = createFlatBlurryBitmap(r = 12, g = 14, b = 18)

        try {
            val natureLabels = NeuralIntelligenceCore.inferConservativeSceneLabels(samplePhoto(1L), nature)
            val docLabels = NeuralIntelligenceCore.inferConservativeSceneLabels(samplePhoto(2L), doc)
            val nightLabels = NeuralIntelligenceCore.inferConservativeSceneLabels(samplePhoto(3L), night)

            assertTrue("Expected Nature label, got $natureLabels", "Nature" in natureLabels)
            assertTrue("Expected Document label, got $docLabels", "Document" in docLabels)
            assertTrue("Expected Night label, got $nightLabels", "Night" in nightLabels)
        } finally {
            nature.recycle()
            doc.recycle()
            night.recycle()
        }
    }

    @Test
    fun smartSearchEngine_usesIntelligenceForBlurDocAndSceneQueries() {
        val photo = samplePhoto(id = 42L, title = "IMG_0042")
        val intel = PhotoIntelligenceEntity(
            photoId = 42L,
            dateTaken = photo.dateTaken,
            dHash = 1234L,
            visualEmbeddingBlob = ByteArray(0),
            qualityScore = 0.18f,
            sharpness = 0.10f,
            exposureScore = 0.7f,
            noiseLevel = 0.2f,
            isBlurry = true,
            sceneLabels = "Nature,Document",
            isScreenshotOrDoc = true,
            modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID,
            analyzedAt = photo.dateTaken
        )

        val blurryQuery = SmartSearchEngine.parse("blurry")
        assertFalse(SmartSearchEngine.matches(photo, blurryQuery, intelligence = null))
        assertTrue(SmartSearchEngine.matches(photo, blurryQuery, intelligence = intel))

        val docQuery = SmartSearchEngine.parse("receipt")
        assertTrue(SmartSearchEngine.matches(photo, docQuery, intelligence = intel))

        val natureQuery = SmartSearchEngine.parse("nature")
        assertFalse(SmartSearchEngine.matches(photo, natureQuery, intelligence = null))
        assertTrue(SmartSearchEngine.matches(photo, natureQuery, intelligence = intel))
    }

    @Test
    fun memoryCollections_prefersSharpCoverOverBlurryNewestPhoto() {
        val now = System.currentTimeMillis()
        val blurryNewest = samplePhoto(id = 1L, title = "NewestBlurry", dateTaken = now - 10_000L)
        val sharpOlder = samplePhoto(id = 2L, title = "OlderSharp", dateTaken = now - 60_000L)

        val intelMap = mapOf(
            1L to PhotoIntelligenceEntity(
                photoId = 1L, dateTaken = blurryNewest.dateTaken, dHash = 0b001L,
                visualEmbeddingBlob = ByteArray(0), qualityScore = 0.22f, sharpness = 0.12f,
                exposureScore = 0.5f, noiseLevel = 0.3f, isBlurry = true, sceneLabels = "",
                isScreenshotOrDoc = false, modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID, analyzedAt = now
            ),
            2L to PhotoIntelligenceEntity(
                photoId = 2L, dateTaken = sharpOlder.dateTaken, dHash = 0xFFFF0000L,
                visualEmbeddingBlob = ByteArray(0), qualityScore = 0.88f, sharpness = 0.84f,
                exposureScore = 0.9f, noiseLevel = 0.05f, isBlurry = false, sceneLabels = "Nature",
                isScreenshotOrDoc = false, modelId = NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID, analyzedAt = now
            )
        )

        val collections = MemoryCollectionEngine.buildCollections(
            photos = listOf(blurryNewest, sharpOlder),
            nowMs = now,
            intelligenceByPhotoId = intelMap
        )
        val thisWeek = collections.firstOrNull { it.id == "this_week" }
        assertNotNull(thisWeek)
        assertEquals(sharpOlder.filePath, thisWeek!!.coverPhotoPath)
    }

    @Test
    fun roomDao_persistsAndPrunesOrphanedPhotoIntelligence() = runBlocking {
        val dao = database.photoDao()
        val p1 = samplePhoto(id = 101L, title = "KeepMe")
        val p2 = samplePhoto(id = 102L, title = "DeleteMe")
        dao.insertPhotos(listOf(p1, p2))

        val bmp = createNatureSceneBitmap()
        try {
            val rec1 = NeuralIntelligenceCore.analyzeBitmap(p1, bmp)
            val rec2 = NeuralIntelligenceCore.analyzeBitmap(p2, bmp)
            dao.upsertPhotoIntelligenceBatch(listOf(rec1, rec2))

            assertEquals(2, dao.getAllPhotoIntelligenceOnce().size)

            dao.deletePhotosByIds(listOf(102L))
            val pruned = dao.pruneOrphanedPhotoIntelligence()
            assertEquals(1, pruned)

            val remaining = dao.getAllPhotoIntelligenceOnce()
            assertEquals(1, remaining.size)
            assertEquals(101L, remaining.first().photoId)
        } finally {
            bmp.recycle()
        }
    }
}

package com.example.face

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.FreeModelCatalog
import com.example.data.FaceEmbeddingCodec
import com.example.data.FaceEmbeddingEntity
import com.example.data.FaceExclusionEntity
import com.example.data.FaceIndexStatusEntity
import com.example.data.GalleryDatabase
import com.example.data.PersonClusterEntity
import com.example.data.PhotoFaceTagEntity
import com.example.service.AI_GALLERY_CATEGORIES
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceRecognitionSystemTest {

    private lateinit var db: GalleryDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun faceAlignment_similarityTransformMapsRotatedScaledLandmarksToTemplate() {
        val canonical = listOf(
            38.2946f to 51.6963f,
            73.5318f to 51.5014f,
            56.0252f to 71.7366f,
            41.5493f to 92.3655f,
            70.7299f to 92.2041f
        )

        // Apply scale 2.0, rotation 20 deg, translation (140, 85)
        val angle = Math.toRadians(20.0)
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val scale = 2.0f
        val transformed = canonical.map { (x, y) ->
            val rx = (x * c - y * s) * scale + 140f
            val ry = (x * s + y * c) * scale + 85f
            rx to ry
        }

        val m = FaceAlignment.computeSimilarityMatrixValues(transformed)
        // Map transformed points back using matrix m and verify near-zero error
        for (i in canonical.indices) {
            val (tx, ty) = transformed[i]
            val mappedX = m[0] * tx + m[1] * ty + m[2]
            val mappedY = m[3] * tx + m[4] * ty + m[5]
            assertEquals(canonical[i].first, mappedX, 0.05f)
            assertEquals(canonical[i].second, mappedY, 0.05f)
        }
    }

    @Test
    fun faceAlignment_qualityScoreRanksSharpFrontalAboveBlurryProfile() {
        val crispFrontal = FaceAlignment.computeQualityScore(
            faceWidthPx = 220f,
            faceHeightPx = 240f,
            imageWidthPx = 1000,
            imageHeightPx = 1000,
            yawDegrees = 2f,
            pitchDegrees = 3f,
            rollDegrees = 1f,
            leftEyeOpenProb = 0.96f,
            rightEyeOpenProb = 0.94f,
            sharpnessScore = 0.88f
        )
        val blurryProfile = FaceAlignment.computeQualityScore(
            faceWidthPx = 70f,
            faceHeightPx = 80f,
            imageWidthPx = 1000,
            imageHeightPx = 1000,
            yawDegrees = 38f,
            pitchDegrees = 20f,
            rollDegrees = 18f,
            leftEyeOpenProb = 0.35f,
            rightEyeOpenProb = 0.35f,
            sharpnessScore = 0.18f
        )
        assertTrue(
            "Expected crisp frontal (${crispFrontal.score}) > blurry profile (${blurryProfile.score})",
            crispFrontal.score > blurryProfile.score + 0.3f
        )
    }

    @Test
    fun faceAlignment_sharpnessDistinguishesCheckerboardFromFlatBitmap() {
        val flat = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(128, 128, 128))
        }
        val crisp = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(crisp)
        val paint = Paint()
        for (y in 0 until 112 step 8) {
            for (x in 0 until 112 step 8) {
                paint.color = if (((x + y) / 8) % 2 == 0) Color.WHITE else Color.BLACK
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + 8).toFloat(), (y + 8).toFloat(), paint)
            }
        }
        val flatSharp = FaceAlignment.estimateSharpness(flat)
        val crispSharp = FaceAlignment.estimateSharpness(crisp)
        assertTrue("Expected crisp ($crispSharp) > flat ($flatSharp)", crispSharp > flatSharp + 0.4f)
        flat.recycle()
        crisp.recycle()
    }

    @Test
    fun faceEmbeddingEngine_normalizationAndCosineSimilarityAreExact() {
        val raw = floatArrayOf(3f, 4f, 0f)
        val norm = FaceEmbeddingEngine.l2Normalize(raw)
        val mag = sqrt(norm.sumOf { (it * it).toDouble() }).toFloat()
        assertEquals(1f, mag, 1e-5f)

        assertEquals(1f, FaceEmbeddingEngine.cosineSimilarity(norm, norm), 1e-5f)
        assertEquals(
            0f,
            FaceEmbeddingEngine.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
            1e-5f
        )
        assertEquals(
            -1f,
            FaceEmbeddingEngine.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)),
            1e-5f
        )
    }

    @Test
    fun faceEmbeddingEngine_localDescriptorIsDeterministicAndLightingRobust() {
        val base = drawSyntheticFace(brightnessShift = 0)
        val brighter = drawSyntheticFace(brightnessShift = 45)

        val d1 = FaceEmbeddingEngine.computeLocalFaceDescriptor(base)
        val d2 = FaceEmbeddingEngine.computeLocalFaceDescriptor(base)
        val dBright = FaceEmbeddingEngine.computeLocalFaceDescriptor(brighter)

        assertEquals(64, d1.size)
        assertEquals(1f, FaceEmbeddingEngine.cosineSimilarity(d1, d2), 1e-5f)
        assertTrue(
            "Descriptor should stay very similar under brightness shift",
            FaceEmbeddingEngine.cosineSimilarity(d1, dBright) > 0.96f
        )

        base.recycle()
        brighter.recycle()
    }

    @Test
    fun faceIdentityMatcher_matchesConfidentRejectsLowAndAmbiguousRespectsExclusionsAndGroupPhotos() {
        val personAVec = unitVector(128, 0)
        val personBVec = unitVector(128, 1)

        val refs = mapOf(
            1L to listOf(ReferenceFace(10L, 1L, personAVec, qualityScore = 0.85f, poseYaw = 0f, isManualOverride = false)),
            2L to listOf(ReferenceFace(20L, 2L, personBVec, qualityScore = 0.82f, poseYaw = 0f, isManualOverride = false))
        )

        // 1. Confident match to Person 1
        val closeToA = FaceEmbeddingEngine.l2Normalize(FloatArray(128) { idx ->
            when (idx) {
                0 -> 0.85f
                2 -> 0.52f
                else -> 0f
            }
        })
        val match1 = FaceIdentityMatcher.match(
            candidateVector = closeToA,
            candidateQuality = 0.8f,
            modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
            referencesByPerson = refs
        )
        assertTrue(match1 is FaceMatchDecision.Matched && match1.personId == 1L)

        // 2. Unrelated face stays a NewPerson
        val unrelated = unitVector(128, 5)
        val matchUnrelated = FaceIdentityMatcher.match(
            candidateVector = unrelated,
            candidateQuality = 0.8f,
            modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
            referencesByPerson = refs
        )
        assertTrue(matchUnrelated is FaceMatchDecision.NewPerson)

        // 3. Ambiguous face equidistant between Person 1 and Person 2 stays separate
        val midway = FaceEmbeddingEngine.l2Normalize(FloatArray(128) { idx ->
            when (idx) {
                0 -> 0.707f
                1 -> 0.707f
                else -> 0f
            }
        })
        val matchAmbiguous = FaceIdentityMatcher.match(
            candidateVector = midway,
            candidateQuality = 0.85f,
            modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
            referencesByPerson = refs
        )
        assertTrue(matchAmbiguous is FaceMatchDecision.NewPerson)

        // 4. Manual exclusion blocks re-assigning to Person 1
        val matchExcluded = FaceIdentityMatcher.match(
            candidateVector = closeToA,
            candidateQuality = 0.8f,
            modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
            referencesByPerson = refs,
            excludedPersonIds = setOf(1L)
        )
        assertTrue(matchExcluded is FaceMatchDecision.NewPerson)

        // 5. Same person cannot be assigned twice inside one group photo
        val matchAlreadyInPhoto = FaceIdentityMatcher.match(
            candidateVector = closeToA,
            candidateQuality = 0.8f,
            modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
            referencesByPerson = refs,
            personIdsAlreadyInPhoto = setOf(1L)
        )
        assertTrue(matchAlreadyInPhoto is FaceMatchDecision.NewPerson)
    }

    @Test
    fun faceIdentityMatcher_selectDiverseReferencesPrioritizesManualAndAngleDiversity() {
        val v0 = unitVector(128, 0)
        val v1 = unitVector(128, 1)
        val v2 = unitVector(128, 2)
        val candidates = listOf(
            ReferenceFace(1L, 1L, v0, qualityScore = 0.90f, poseYaw = 0f, isManualOverride = false),
            ReferenceFace(2L, 1L, v0, qualityScore = 0.89f, poseYaw = 1f, isManualOverride = false), // near-duplicate
            ReferenceFace(3L, 1L, v0, qualityScore = 0.88f, poseYaw = 2f, isManualOverride = false), // near-duplicate
            ReferenceFace(4L, 1L, v0, qualityScore = 0.87f, poseYaw = 3f, isManualOverride = false), // near-duplicate
            ReferenceFace(5L, 1L, v0, qualityScore = 0.86f, poseYaw = 4f, isManualOverride = false), // near-duplicate
            ReferenceFace(6L, 1L, v1, qualityScore = 0.72f, poseYaw = 22f, isManualOverride = false), // diverse angle
            ReferenceFace(7L, 1L, v2, qualityScore = 0.55f, poseYaw = -18f, isManualOverride = true) // manual override
        )
        val selected = FaceIdentityMatcher.selectDiverseReferences(candidates, maxCount = 5)
        assertEquals(5, selected.size)
        assertTrue("Manual override must be kept", selected.any { it.embeddingId == 7L })
        assertTrue("Diverse angle face must be kept", selected.any { it.embeddingId == 6L })
        assertTrue("Highest-quality anchor must be kept", selected.any { it.embeddingId == 1L })
    }

    @Test
    fun freeModelCatalog_containsVerifiedApache2SfaceModels() {
        val int8 = FreeModelCatalog.findById(FaceEmbeddingEngine.MODEL_SFACE_INT8)
        val fp32 = FreeModelCatalog.findById(FaceEmbeddingEngine.MODEL_SFACE_FP32)
        assertNotNull(int8)
        assertNotNull(fp32)
        listOf(int8!!, fp32!!).forEach { spec ->
            assertEquals("Apache-2.0", spec.licenseSpdx)
            assertTrue(FreeModelCatalog.isLicensePermitted(spec.licenseSpdx))
            val sha = spec.expectedSha256
            assertNotNull("Expected SHA-256 checksum for ${spec.id}", sha)
            assertTrue(sha!!.length == 64 && sha.all { it in '0'..'9' || it in 'a'..'f' })
            assertTrue(spec.sizeBytes > 1_000_000L)
        }
    }

    @Test
    fun embeddingCodec_roundTripsFloatVectorsAccurately() {
        val original = floatArrayOf(0.123f, -0.456f, 0.789f, 0f, 1f)
        val decoded = FaceEmbeddingCodec.decode(FaceEmbeddingCodec.encode(original))
        assertEquals(original.size, decoded.size)
        for (i in original.indices) {
            assertTrue(abs(original[i] - decoded[i]) < 1e-6f)
        }
    }

    @Test
    fun roomDatabase_excludesPetsSupportsMergeAndPersistsRemovalExclusions() = runBlocking {
        val dao = db.photoDao()

        val pUnnamed = dao.insertPerson(PersonClusterEntity(name = "", avatarPhotoPath = "/p1.jpg", isPet = false))
        val pMaya = dao.insertPerson(PersonClusterEntity(name = "Maya", avatarPhotoPath = "/p2.jpg", isPet = false))
        dao.insertPerson(PersonClusterEntity(name = "Rex", avatarPhotoPath = "/dog.jpg", isPet = true))

        val visible = dao.observeVisiblePersons().first()
        assertEquals(2, visible.size)
        assertEquals("Maya", visible.first().name)
        assertTrue(visible.none { it.isPet })

        // Verify PersonClusterEntity never displays "Pet"
        assertEquals("Add name", PersonClusterEntity(name = "", isPet = true).displayTitle)
        assertEquals("Maya", PersonClusterEntity(name = "Maya", childDisplayName = "Little M").displayTitle)

        // Insert tags & embeddings
        dao.insertFaceTag(PhotoFaceTagEntity(photoId = 100L, personId = pMaya))
        dao.insertFaceTag(PhotoFaceTagEntity(photoId = 101L, personId = pUnnamed))
        val embBlob = FaceEmbeddingCodec.encode(unitVector(128, 0))
        dao.insertFaceEmbedding(
            FaceEmbeddingEntity(
                photoId = 100L,
                personId = pMaya,
                modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
                embeddingBlob = embBlob,
                qualityScore = 0.8f,
                isReference = true
            )
        )
        dao.insertFaceEmbedding(
            FaceEmbeddingEntity(
                photoId = 101L,
                personId = pUnnamed,
                modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32,
                embeddingBlob = embBlob,
                qualityScore = 0.7f,
                isReference = true
            )
        )

        // Merge pUnnamed into pMaya
        dao.reassignFaceTags(pUnnamed, pMaya)
        dao.reassignFaceEmbeddings(pUnnamed, pMaya)
        dao.markPersonMerged(pUnnamed, pMaya)
        assertEquals(2, dao.getFaceTagsForPerson(pMaya).size)
        assertEquals(2, dao.getEmbeddingsForPerson(pMaya).size)
        assertEquals(1, dao.observeVisiblePersons().first().size)

        // Remove photo 101 from pMaya with persistent negative feedback
        dao.deleteFaceTagsForPersonPhotos(pMaya, listOf(101L))
        dao.unlinkEmbeddingsFromPerson(pMaya, listOf(101L))
        dao.insertFaceExclusions(listOf(FaceExclusionEntity(photoId = 101L, personId = pMaya)))

        assertEquals(listOf(100L), dao.getFaceTagsForPerson(pMaya).map { it.photoId })
        assertEquals(listOf(pMaya), dao.getExcludedPersonIdsForPhoto(101L))
        val unlinked = dao.getEmbeddingsForPhoto(101L).first()
        assertNull(unlinked.personId)
        assertFalse(unlinked.isReference)
        assertTrue(unlinked.isManualOverride)

        // Index status tracking
        dao.upsertFaceIndexStatus(
            FaceIndexStatusEntity(
                photoId = 100L,
                photoDateTaken = 12345L,
                status = "DONE",
                faceCount = 1,
                modelId = FaceEmbeddingEngine.MODEL_SFACE_FP32
            )
        )
        val status = dao.getFaceIndexStatus(100L)
        assertNotNull(status)
        assertEquals("DONE", status!!.status)
    }

    @Test
    fun aiCategories_excludePets() {
        assertFalse("Pets category must be removed", "Pets" in AI_GALLERY_CATEGORIES)
    }

    private fun unitVector(dim: Int, hotIndex: Int): FloatArray {
        return FloatArray(dim) { if (it == hotIndex) 1f else 0f }
    }

    private fun drawSyntheticFace(brightnessShift: Int): Bitmap {
        val bmp = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = (110 + brightnessShift).coerceIn(0, 255)
        canvas.drawColor(Color.rgb(bg, bg, bg))

        val dark = (35 + brightnessShift).coerceIn(0, 255)
        val light = (185 + brightnessShift).coerceIn(0, 255)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Face oval
        paint.color = Color.rgb(light, (light - 15).coerceAtLeast(0), (light - 25).coerceAtLeast(0))
        canvas.drawOval(18f, 12f, 94f, 102f, paint)
        // Eyes
        paint.color = Color.rgb(dark, dark, dark)
        canvas.drawCircle(38f, 48f, 6f, paint)
        canvas.drawCircle(74f, 48f, 6f, paint)
        // Nose & mouth
        canvas.drawRect(54f, 52f, 58f, 74f, paint)
        canvas.drawRect(40f, 82f, 72f, 86f, paint)
        return bmp
    }
}

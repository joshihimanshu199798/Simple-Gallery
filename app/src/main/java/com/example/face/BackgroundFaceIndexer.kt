package com.example.face

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import com.example.ai.DeviceCapabilityProfiler
import com.example.ai.FreeModelManager
import com.example.data.FaceEmbeddingCodec
import com.example.data.FaceEmbeddingEntity
import com.example.data.FaceIndexStatusEntity
import com.example.data.PersonClusterEntity
import com.example.data.PhotoDao
import com.example.data.PhotoEntity
import com.example.data.PhotoFaceTagEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max

data class FaceIndexingUiState(
    val isScanning: Boolean = false,
    val isInitialScan: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val activeModelId: String = FaceEmbeddingEngine.MODEL_LOCAL_FALLBACK
) {
    val progress: Float
        get() = if (totalCount > 0) (processedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Automatic, invisible background face recognition indexer.
 *
 * - Runs ML Kit offline Face Detection (bundled, 100% free, zero cloud uploads).
 * - Aligns faces using 5 landmarks to 112x112 and extracts embeddings via Apache-2.0 SFace ONNX
 *   when explicitly downloaded by the user, with an isolated offline fallback descriptor.
 * - Never auto-downloads large neural models without explicit user approval.
 * - Incremental & resumable via Room `face_index_status`.
 * - Battery-aware (yields when low battery / power-saver) and memory-aware (bounded decodes, recycling).
 * - Conservative matching: never merges uncertain identities automatically and honors manual exclusions.
 */
class BackgroundFaceIndexer(
    private val context: Context,
    private val photoDao: PhotoDao
) {
    private val appContext = context.applicationContext
    private val indexMutex = Mutex()
    private val seedPalette = listOf("#6D4AFF", "#E06D53", "#2E9C7B", "#D9822B", "#4F86C6", "#C45B84")

    private val _uiState = MutableStateFlow(FaceIndexingUiState())
    val uiState: StateFlow<FaceIndexingUiState> = _uiState.asStateFlow()

    private val detector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
        FaceDetection.getClient(options)
    }

    /**
     * Initializes the local model catalog without silently downloading large model files.
     * Large optional models (SFace 9.9 MB / 38.7 MB) are only downloaded after explicit
     * user approval in the AI Model Manager.
     */
    fun maybeProvisionFreeFaceModelOnWifi() {
        runCatching {
            FreeModelManager.ensureInitialized(appContext)
        }
    }

    /**
     * Performs incremental, resumable background indexing across all accessible non-video photos.
     * Returns the number of newly indexed photos.
     */
    suspend fun indexPendingPhotos(): Int = withContext(Dispatchers.Default) {
        if (!indexMutex.tryLock()) return@withContext 0
        try {
            maybeProvisionFreeFaceModelOnWifi()

            // One-time cleanup: ensure any legacy pet clusters never resurface
            val prefs = appContext.getSharedPreferences("simple_gallery_prefs", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("pet_clusters_cleaned_v1", false)) {
                photoDao.deletePetClusters()
                prefs.edit().putBoolean("pet_clusters_cleaned_v1", true).apply()
            }

            val activeModelId = FaceEmbeddingEngine.resolveActiveModelId(appContext)
            val allPhotoMeta = photoDao.getNonVideoVisibleMetaOnce()

            if (allPhotoMeta.isEmpty()) {
                _uiState.value = FaceIndexingUiState(activeModelId = activeModelId)
                return@withContext 0
            }

            val statusesByPhoto = photoDao.getFaceIndexStatusMetaOnce().associateBy { it.photoId }

            // Determine photos requiring indexing:
            // - Never indexed yet
            // - Modified since last face index (dateTaken changed)
            // - Marked RETRY after interruption / memory pressure
            // - Previously indexed with fallback descriptor when a real neural SFace model is now ready
            val pendingIds = allPhotoMeta.asSequence()
                .filter { meta ->
                    val status = statusesByPhoto[meta.id]
                    when {
                        status == null -> true
                        status.status == "RETRY" -> true
                        status.photoDateTaken != meta.dateTaken -> true
                        status.status == "DONE" &&
                            activeModelId != FaceEmbeddingEngine.MODEL_LOCAL_FALLBACK &&
                            status.modelId == FaceEmbeddingEngine.MODEL_LOCAL_FALLBACK &&
                            status.faceCount > 0 -> true
                        else -> false
                    }
                }
                .map { it.id }
                .toList()

            if (pendingIds.isEmpty()) {
                _uiState.value = FaceIndexingUiState(
                    isScanning = false,
                    isInitialScan = false,
                    processedCount = allPhotoMeta.size,
                    totalCount = allPhotoMeta.size,
                    activeModelId = activeModelId
                )
                return@withContext 0
            }

            // Battery-aware gate: defer heavy background batch if battery is critically low & unplugged
            if (isBatteryConstrained()) {
                return@withContext 0
            }

            val pendingPhotos = ArrayList<com.example.data.PhotoEntity>(pendingIds.size)
            pendingIds.chunked(400).forEach { chunk ->
                pendingPhotos.addAll(photoDao.getPhotosByIds(chunk))
            }

            val existingPersons = photoDao.getActivePersonsOnce()
            val isInitialScan = existingPersons.isEmpty() && statusesByPhoto.isEmpty()
            _uiState.value = FaceIndexingUiState(
                isScanning = true,
                isInitialScan = isInitialScan,
                processedCount = 0,
                totalCount = pendingPhotos.size,
                activeModelId = activeModelId
            )

            // Build in-memory reference cache for the active model space
            val refsByPerson = loadReferenceMap(activeModelId).toMutableMap()
            val allExclusions = photoDao.getAllFaceExclusionsOnce()
                .groupBy({ it.photoId }, { it.personId })
                .mapValues { it.value.toSet() }
            var processed = 0
            var newlyIndexed = 0

            try {
                for (photo in pendingPhotos) {
                    currentCoroutineContext().ensureActive()

                    // Priority rule: active scrolling & full-screen viewing always preempt background indexing
                    if (com.example.data.ScrollPriorityCoordinator.shouldPauseBackgroundWork()) {
                        com.example.data.ScrollPriorityCoordinator.awaitIdleForBackground()
                        currentCoroutineContext().ensureActive()
                    }

                    val caps = DeviceCapabilityProfiler.profile(appContext)
                    if (isBatteryConstrained() || isMemoryLow() || caps.shouldThrottleBackgroundAi()) {
                        // Gracefully pause; progress is persisted per-photo so the next run resumes here
                        break
                    }

                    val ok = processSinglePhoto(
                        photo = photo,
                        activeModelId = activeModelId,
                        refsByPerson = refsByPerson,
                        excludedForPhoto = allExclusions[photo.id].orEmpty()
                    )
                    if (ok) newlyIndexed++
                    processed++

                    _uiState.value = FaceIndexingUiState(
                        isScanning = true,
                        isInitialScan = isInitialScan,
                        processedCount = processed,
                        totalCount = pendingPhotos.size,
                        activeModelId = activeModelId
                    )

                    // Yield briefly so gallery scrolling stays silky smooth
                    delay(if (DeviceCapabilityProfiler.profile(appContext).isLowRamDevice) 80L else 25L)
                }
            } finally {
                FaceEmbeddingEngine.releaseSession()
                _uiState.value = FaceIndexingUiState(
                    isScanning = false,
                    isInitialScan = false,
                    processedCount = processed,
                    totalCount = pendingPhotos.size,
                    activeModelId = activeModelId
                )
                com.example.data.GalleryDiagnostics.recordFaceJobRun(pendingPhotos.size, newlyIndexed)
            }

            newlyIndexed
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            _uiState.value = _uiState.value.copy(isScanning = false)
            0
        } finally {
            indexMutex.unlock()
        }
    }

    /**
     * Refreshes the diverse reference face pool for a specific person after manual merge or removal.
     */
    suspend fun refreshReferencesForPerson(personId: Long) = withContext(Dispatchers.IO) {
        val embeddings = photoDao.getEmbeddingsForPerson(personId)
        if (embeddings.isEmpty()) return@withContext

        // Keep references grouped per modelId so each model space remains pure
        val byModel = embeddings.groupBy { it.modelId }
        for ((_, group) in byModel) {
            val candidates = group.map {
                ReferenceFace(
                    embeddingId = it.id,
                    personId = personId,
                    vector = FaceEmbeddingCodec.decode(it.embeddingBlob),
                    qualityScore = it.qualityScore,
                    poseYaw = it.poseYaw,
                    isManualOverride = it.isManualOverride
                )
            }
            val selectedIds = FaceIdentityMatcher.selectDiverseReferences(candidates)
                .map { it.embeddingId }
                .toSet()

            for (emb in group) {
                val shouldBeRef = emb.id in selectedIds
                if (emb.isReference != shouldBeRef) {
                    photoDao.setEmbeddingIsReference(emb.id, shouldBeRef)
                }
            }
        }

        // Update representative avatar photo to the highest-quality face photo available
        val best = embeddings.maxByOrNull { (if (it.isManualOverride) 0.15f else 0f) + it.qualityScore }
        if (best != null) {
            val photo = photoDao.getPhotoById(best.photoId)
            if (photo != null && !photo.isTrashed && !photo.isVaultLocked) {
                photoDao.updatePersonAvatar(personId, photo.filePath)
            }
        }
    }

    private suspend fun processSinglePhoto(
        photo: PhotoEntity,
        activeModelId: String,
        refsByPerson: MutableMap<Long, MutableList<ReferenceFace>>,
        excludedForPhoto: Set<Long>
    ): Boolean {
        val bitmap = decodeBoundedBitmap(photo.filePath, maxEdge = 960) ?: run {
            photoDao.upsertFaceIndexStatus(
                FaceIndexStatusEntity(
                    photoId = photo.id,
                    photoDateTaken = photo.dateTaken,
                    status = "RETRY",
                    faceCount = 0,
                    modelId = activeModelId
                )
            )
            return false
        }

        try {
            val detectedFaces = detectFaces(bitmap)
            if (detectedFaces.isEmpty()) {
                photoDao.upsertFaceIndexStatus(
                    FaceIndexStatusEntity(
                        photoId = photo.id,
                        photoDateTaken = photo.dateTaken,
                        status = "NO_FACE",
                        faceCount = 0,
                        modelId = activeModelId
                    )
                )
                return true
            }

            val imgW = bitmap.width.coerceAtLeast(1)
            val imgH = bitmap.height.coerceAtLeast(1)

            // Preserve manual face overrides if user previously edited this photo
            val existingManualPhotoTags = photoDao.getEmbeddingsForPhoto(photo.id)
                .filter { it.isManualOverride }
            val assignedPersonsInPhoto = existingManualPhotoTags.mapNotNull { it.personId }.toMutableSet()

            // Remove stale auto-generated embeddings for this photo/model before rewriting
            if (existingManualPhotoTags.isEmpty()) {
                photoDao.deleteFaceEmbeddingsForPhotos(listOf(photo.id))
                photoDao.deleteFaceTagsForPhotos(listOf(photo.id))
            }

            var validFacesStored = 0
            val newFaceTags = mutableListOf<PhotoFaceTagEntity>()

            for (face in detectedFaces) {
                val box = RectF(face.boundingBox)
                if (box.width() < 24f || box.height() < 24f) continue

                val leftFrac = (box.left / imgW).coerceIn(0f, 1f)
                val topFrac = (box.top / imgH).coerceIn(0f, 1f)
                val rightFrac = (box.right / imgW).coerceIn(0f, 1f)
                val bottomFrac = (box.bottom / imgH).coerceIn(0f, 1f)

                // Skip re-inserting if an overlapping manual override already exists
                if (existingManualPhotoTags.any { overlaps(it, leftFrac, topFrac, rightFrac, bottomFrac) }) {
                    validFacesStored++
                    continue
                }

                val landmarks5 = extractLandmarks5(face)
                val aligned = FaceAlignment.alignCrop(
                    source = bitmap,
                    boundingBox = box,
                    landmarks = landmarks5,
                    rollDegrees = face.headEulerAngleZ
                )

                val embeddingResult: FaceEmbeddingResult
                val quality: FaceQualityMetrics
                try {
                    if (!FaceAlignment.isLightingAcceptable(aligned)) continue
                    val sharpness = FaceAlignment.estimateSharpness(aligned)
                    quality = FaceAlignment.computeQualityScore(
                        faceWidthPx = box.width(),
                        faceHeightPx = box.height(),
                        imageWidthPx = imgW,
                        imageHeightPx = imgH,
                        yawDegrees = face.headEulerAngleY,
                        pitchDegrees = face.headEulerAngleX,
                        rollDegrees = face.headEulerAngleZ,
                        leftEyeOpenProb = face.leftEyeOpenProbability,
                        rightEyeOpenProb = face.rightEyeOpenProbability,
                        sharpnessScore = sharpness
                    )
                    if (quality.score < FaceIdentityMatcher.MIN_QUALITY_TO_CREATE_PROFILE) continue
                    embeddingResult = FaceEmbeddingEngine.computeEmbedding(appContext, aligned)
                } finally {
                    aligned.recycle()
                }

                val decision = FaceIdentityMatcher.match(
                    candidateVector = embeddingResult.vector,
                    candidateQuality = quality.score,
                    modelId = embeddingResult.modelId,
                    referencesByPerson = refsByPerson,
                    excludedPersonIds = excludedForPhoto,
                    personIdsAlreadyInPhoto = assignedPersonsInPhoto
                )

                val resolvedPersonId: Long
                val shouldBeReference: Boolean

                when (decision) {
                    is FaceMatchDecision.Matched -> {
                        resolvedPersonId = decision.personId
                        val currentRefs = refsByPerson[resolvedPersonId].orEmpty()
                        shouldBeReference = quality.score >= FaceIdentityMatcher.MIN_QUALITY_FOR_AUTO_REFERENCE ||
                            currentRefs.size < FaceIdentityMatcher.MAX_REFERENCES_PER_PERSON
                    }
                    is FaceMatchDecision.NewPerson -> {
                        val colorHex = seedPalette[(refsByPerson.size) % seedPalette.size]
                        resolvedPersonId = photoDao.insertPerson(
                            PersonClusterEntity(
                                name = "",
                                avatarPhotoPath = photo.filePath,
                                seedColorHex = colorHex,
                                isHidden = false,
                                isPet = false
                            )
                        )
                        shouldBeReference = true
                    }
                }

                assignedPersonsInPhoto.add(resolvedPersonId)

                val embeddingId = photoDao.insertFaceEmbedding(
                    FaceEmbeddingEntity(
                        photoId = photo.id,
                        personId = resolvedPersonId,
                        modelId = embeddingResult.modelId,
                        embeddingBlob = FaceEmbeddingCodec.encode(embeddingResult.vector),
                        qualityScore = quality.score,
                        poseYaw = face.headEulerAngleY,
                        posePitch = face.headEulerAngleX,
                        leftFrac = leftFrac,
                        topFrac = topFrac,
                        rightFrac = rightFrac,
                        bottomFrac = bottomFrac,
                        isReference = shouldBeReference,
                        isManualOverride = false
                    )
                )

                if (shouldBeReference) {
                    val list = refsByPerson.getOrPut(resolvedPersonId) { mutableListOf() }
                    list.add(
                        ReferenceFace(
                            embeddingId = embeddingId,
                            personId = resolvedPersonId,
                            vector = embeddingResult.vector,
                            qualityScore = quality.score,
                            poseYaw = face.headEulerAngleY,
                            isManualOverride = false
                        )
                    )
                    if (list.size > FaceIdentityMatcher.MAX_REFERENCES_PER_PERSON) {
                        val pruned = FaceIdentityMatcher.selectDiverseReferences(list)
                        val prunedIds = pruned.map { it.embeddingId }.toSet()
                        for (old in list) {
                            if (old.embeddingId !in prunedIds) {
                                photoDao.setEmbeddingIsReference(old.embeddingId, false)
                            }
                        }
                        refsByPerson[resolvedPersonId] = pruned.toMutableList()
                    }
                }

                newFaceTags.add(
                    PhotoFaceTagEntity(
                        photoId = photo.id,
                        personId = resolvedPersonId,
                        leftFrac = leftFrac,
                        topFrac = topFrac,
                        rightFrac = rightFrac,
                        bottomFrac = bottomFrac
                    )
                )
                validFacesStored++
            }

            if (newFaceTags.isNotEmpty()) {
                photoDao.insertFaceTags(newFaceTags)
            }

            photoDao.upsertFaceIndexStatus(
                FaceIndexStatusEntity(
                    photoId = photo.id,
                    photoDateTaken = photo.dateTaken,
                    status = if (validFacesStored > 0) "DONE" else "NO_FACE",
                    faceCount = validFacesStored,
                    modelId = activeModelId
                )
            )
            return true
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun loadReferenceMap(modelId: String): Map<Long, MutableList<ReferenceFace>> {
        val activePersonIds = photoDao.getActivePersonsOnce().map { it.id }.toSet()
        val refs = photoDao.getReferenceEmbeddingsOnce()
            .filter { it.modelId == modelId && it.personId != null && it.personId in activePersonIds }

        val map = mutableMapOf<Long, MutableList<ReferenceFace>>()
        for (entity in refs) {
            val pid = entity.personId ?: continue
            val list = map.getOrPut(pid) { mutableListOf() }
            list.add(
                ReferenceFace(
                    embeddingId = entity.id,
                    personId = pid,
                    vector = FaceEmbeddingCodec.decode(entity.embeddingBlob),
                    qualityScore = entity.qualityScore,
                    poseYaw = entity.poseYaw,
                    isManualOverride = entity.isManualOverride
                )
            )
        }
        return map
    }

    private suspend fun detectFaces(bitmap: Bitmap): List<Face> = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        detector.process(input)
            .addOnSuccessListener { faces ->
                if (cont.isActive) cont.resume(faces)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    private fun extractLandmarks5(face: Face): FaceLandmarks5? {
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position ?: return null
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position ?: return null
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position ?: return null
        val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position ?: return null
        val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position ?: return null
        // ML Kit labels eyes from the subject's perspective; order by X for canonical 112x112 alignment
        val orderedLeftEye: PointF
        val orderedRightEye: PointF
        if (leftEye.x <= rightEye.x) {
            orderedLeftEye = leftEye
            orderedRightEye = rightEye
        } else {
            orderedLeftEye = rightEye
            orderedRightEye = leftEye
        }
        val orderedMouthLeft: PointF
        val orderedMouthRight: PointF
        if (mouthLeft.x <= mouthRight.x) {
            orderedMouthLeft = mouthLeft
            orderedMouthRight = mouthRight
        } else {
            orderedMouthLeft = mouthRight
            orderedMouthRight = mouthLeft
        }
        return FaceLandmarks5(
            leftEye = orderedLeftEye,
            rightEye = orderedRightEye,
            noseTip = nose,
            mouthLeft = orderedMouthLeft,
            mouthRight = orderedMouthRight
        )
    }

    private fun overlaps(
        existing: FaceEmbeddingEntity,
        l: Float,
        t: Float,
        r: Float,
        b: Float
    ): Boolean {
        val interL = max(existing.leftFrac, l)
        val interT = max(existing.topFrac, t)
        val interR = kotlin.math.min(existing.rightFrac, r)
        val interB = kotlin.math.min(existing.bottomFrac, b)
        if (interR <= interL || interB <= interT) return false
        val interArea = (interR - interL) * (interB - interT)
        val areaA = (existing.rightFrac - existing.leftFrac) * (existing.bottomFrac - existing.topFrac)
        val areaB = (r - l) * (b - t)
        val union = areaA + areaB - interArea
        return union > 0f && (interArea / union) > 0.4f
    }

    private fun decodeBoundedBitmap(pathOrUri: String, maxEdge: Int): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (pathOrUri.startsWith("content://")) {
                appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
            } else {
                val f = File(pathOrUri)
                if (!f.exists() || !f.canRead()) return null
                BitmapFactory.decodeFile(f.absolutePath, boundsOpts)
            }

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
            var inSampleSize = 1
            val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
            while (longest / inSampleSize > maxEdge * 2) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = if (pathOrUri.startsWith("content://")) {
                appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            } else {
                BitmapFactory.decodeFile(pathOrUri, decodeOpts)
            } ?: return null

            val rotation = readExifRotation(pathOrUri)
            val rotated = if (rotation != 0) {
                val m = Matrix().apply { postRotate(rotation.toFloat()) }
                val r = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                if (r !== raw) raw.recycle()
                r
            } else {
                raw
            }

            // Final exact bound to keep memory usage predictable on budget phones
            val maxDim = max(rotated.width, rotated.height)
            if (maxDim > maxEdge) {
                val scale = maxEdge.toFloat() / maxDim.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * scale).toInt().coerceAtLeast(1),
                    (rotated.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== rotated) rotated.recycle()
                scaled
            } else {
                rotated
            }
        }.getOrNull()
    }

    private fun readExifRotation(pathOrUri: String): Int {
        return runCatching {
            val exif = if (pathOrUri.startsWith("content://")) {
                appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                    ExifInterface(it)
                }
            } else {
                ExifInterface(pathOrUri)
            } ?: return 0
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }

    private fun isBatteryConstrained(): Boolean {
        return runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true) return true
            val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return false
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (isCharging) return false
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return false
            val pct = (level * 100) / scale
            pct < 15
        }.getOrDefault(false)
    }

    private fun isMemoryLow(): Boolean {
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.lowMemory
        }.getOrDefault(false)
    }
}

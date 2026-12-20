package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.IBinder
import android.util.Log
import com.example.BuildConfig
import com.example.data.CustomAlbumEntity
import com.example.data.GalleryDatabase
import com.example.data.PhotoDao
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val APP_CHECK_TAG = "AppCheckInit"
private const val AI_SERVICE_TAG = "AiPhotoOrganizer"

// App Check contract keys preserved for project compatibility
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Configures Firebase App Check safely if FirebaseApp is initialized.
 * Uses synchronous .commit() in debug builds as required by the App Check contract.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.w(APP_CHECK_TAG, "FirebaseApp unavailable; skipping App Check setup.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                }
            }
        }
    } catch (e: Throwable) {
        Log.e(APP_CHECK_TAG, "Failed to initialize App Check", e)
    }
}

val AI_GALLERY_CATEGORIES = listOf(
    "Food",
    "Travel",
    "Portraits",
    "Nature",
    "Family",
    "Architecture",
    "Nightlife",
    "Art & Design",
    "Events"
)

data class AiPhotoAnalysisResult(
    val photoId: Long,
    val photoTitle: String,
    val primaryCategory: String,
    val tags: List<String>,
    val smartCaption: String,
    val detectedSceneMood: String,
    val movedToAlbum: Boolean
)

sealed interface AiOrganizerUiState {
    data object Idle : AiOrganizerUiState
    data class Running(
        val currentPhotoTitle: String,
        val processedCount: Int,
        val totalCount: Int,
        val latestResult: AiPhotoAnalysisResult? = null
    ) : AiOrganizerUiState

    data class Completed(
        val organizedCount: Int,
        val results: List<AiPhotoAnalysisResult>,
        val categoryCounts: Map<String, Int>
    ) : AiOrganizerUiState

    data class Error(
        val message: String,
        val processedCount: Int = 0
    ) : AiOrganizerUiState
}

/**
 * Shared observable bus between the background [AiPhotoOrganizerService] and UI ViewModels.
 */
object AiOrganizerStatusBus {
    private val _uiState = MutableStateFlow<AiOrganizerUiState>(AiOrganizerUiState.Idle)
    val uiState: StateFlow<AiOrganizerUiState> = _uiState.asStateFlow()

    private val _recentResults = MutableStateFlow<List<AiPhotoAnalysisResult>>(emptyList())
    val recentResults: StateFlow<List<AiPhotoAnalysisResult>> = _recentResults.asStateFlow()

    fun updateState(newState: AiOrganizerUiState) {
        _uiState.value = newState
    }

    fun recordResult(result: AiPhotoAnalysisResult) {
        _recentResults.update { existing ->
            (listOf(result) + existing.filterNot { it.photoId == result.photoId }).take(30)
        }
    }

    fun resetToIdle() {
        _uiState.value = AiOrganizerUiState.Idle
    }
}

/**
 * 100% Free Offline On-Device Vision Classifier.
 * Analyzes spatial luminance, sky/foliage/warm-food/skin HSV distributions, edge geometry,
 * and local metadata clues to organize photos into gallery categories at zero network cost.
 */
object AiPhotoCategorizerEngine {

    private data class VisualSignature(
        val avgLuma: Float,
        val avgSat: Float,
        val upperSkyRatio: Float,
        val greenFoliageRatio: Float,
        val warmFoodRatio: Float,
        val centerSkinRatio: Float,
        val edgeDensity: Float,
        val brightHighlightRatio: Float
    )

    suspend fun analyzeAndOrganizePhoto(
        photo: PhotoEntity,
        photoDao: PhotoDao,
        moveIntoCategoryAlbum: Boolean,
        context: Context? = null
    ): AiPhotoAnalysisResult {
        val bitmap = decodeScaledBitmapForAi(context, photo.filePath, maxDimension = 224)
            ?: throw IllegalStateException("Could not decode image file for '${photo.title}'.")

        try {
            val sig = extractVisualSignature(bitmap)
            val metaText = "${photo.title} ${photo.fileName} ${photo.albumName} ${photo.locationTag} ${photo.tags}".lowercase()

            val primaryCategory = classifyCategory(sig, metaText)
            val sceneMood = inferMood(sig, primaryCategory)
            val aiTags = buildDescriptiveTags(sig, primaryCategory, sceneMood, photo)
            val smartCaption = buildCaption(primaryCategory, sceneMood, photo)

            val mergedTags = (listOf(primaryCategory, "AI Tagged", "Free On-Device AI", sceneMood) + aiTags + photo.tagList)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .joinToString(",")

            val targetAlbum = if (moveIntoCategoryAlbum) {
                photoDao.insertCustomAlbum(
                    CustomAlbumEntity(
                        name = primaryCategory,
                        description = "Free Offline AI '$primaryCategory' collection"
                    )
                )
                primaryCategory
            } else {
                photoDao.insertCustomAlbum(
                    CustomAlbumEntity(
                        name = primaryCategory,
                        description = "Free Offline AI '$primaryCategory' collection"
                    )
                )
                photo.albumName
            }

            val updatedNotes = if (photo.notes.isBlank()) {
                "$smartCaption ($sceneMood)"
            } else if (!photo.notes.contains(smartCaption)) {
                "${photo.notes} • $smartCaption"
            } else {
                photo.notes
            }

            val updatedPhoto = photo.copy(
                albumName = targetAlbum,
                tags = mergedTags,
                notes = updatedNotes
            )
            photoDao.updatePhoto(updatedPhoto)

            return AiPhotoAnalysisResult(
                photoId = photo.id,
                photoTitle = photo.title,
                primaryCategory = primaryCategory,
                tags = aiTags,
                smartCaption = smartCaption,
                detectedSceneMood = sceneMood,
                movedToAlbum = moveIntoCategoryAlbum
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun extractVisualSignature(bitmap: Bitmap): VisualSignature {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var sumLuma = 0.0
        var sumSat = 0.0
        var upperSky = 0
        var upperCount = 0
        var greenFoliage = 0
        var warmFood = 0
        var centerSkin = 0
        var centerCount = 0
        var edgeHits = 0
        var brightSpots = 0

        val hsv = FloatArray(3)
        val yUpperBound = (h * 0.42f).toInt()
        val xMinCenter = (w * 0.22f).toInt()
        val xMaxCenter = (w * 0.78f).toInt()
        val yMinCenter = (h * 0.16f).toInt()
        val yMaxCenter = (h * 0.78f).toInt()

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val c = pixels[rowOff + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                Color.RGBToHSV(r, g, b, hsv)

                val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                sumLuma += luma
                sumSat += hsv[1]
                if (luma > 0.85f) brightSpots++

                val hue = hsv[0]
                val sat = hsv[1]
                val valB = hsv[2]

                if (y < yUpperBound) {
                    upperCount++
                    if (hue in 185f..250f && sat in 0.12f..0.85f && valB > 0.35f) {
                        upperSky++
                    }
                }
                if (hue in 70f..162f && sat > 0.16f && valB > 0.14f) {
                    greenFoliage++
                }
                if ((hue <= 48f || hue >= 338f) && sat > 0.28f && valB > 0.28f) {
                    warmFood++
                }
                if (x in xMinCenter..xMaxCenter && y in yMinCenter..yMaxCenter) {
                    centerCount++
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    if (r > 88 && g > 40 && b > 20 && r > g && r > b && (maxC - minC) > 14) {
                        centerSkin++
                    }
                }
                if (x + 1 < w && y + 1 < h) {
                    val right = pixels[rowOff + x + 1]
                    val down = pixels[(y + 1) * w + x]
                    val grad = abs(r - Color.red(right)) + abs(r - Color.red(down))
                    if (grad > 44) edgeHits++
                }
            }
        }

        val total = (w * h).toFloat().coerceAtLeast(1f)
        return VisualSignature(
            avgLuma = (sumLuma / total).toFloat(),
            avgSat = (sumSat / total).toFloat(),
            upperSkyRatio = upperSky.toFloat() / upperCount.coerceAtLeast(1),
            greenFoliageRatio = greenFoliage.toFloat() / total,
            warmFoodRatio = warmFood.toFloat() / total,
            centerSkinRatio = centerSkin.toFloat() / centerCount.coerceAtLeast(1),
            edgeDensity = edgeHits.toFloat() / total,
            brightHighlightRatio = brightSpots.toFloat() / total
        )
    }

    private fun classifyCategory(sig: VisualSignature, metaText: String): String {
        return when {
            listOf("food", "dinner", "lunch", "breakfast", "coffee", "cake", "pizza", "meal", "cafe", "restaurant").any { it in metaText } -> "Food"
            listOf("family", "mom", "dad", "baby", "kids", "home").any { it in metaText } -> "Family"
            listOf("wedding", "birthday", "party", "festival", "concert", "graduation", "event").any { it in metaText } -> "Events"
            listOf("portrait", "selfie", "headshot", "face").any { it in metaText } -> "Portraits"
            listOf("night", "club", "neon", "citynight", "firework").any { it in metaText } -> "Nightlife"
            listOf("building", "bridge", "tower", "museum", "cathedral", "architecture").any { it in metaText } -> "Architecture"
            listOf("art", "sketch", "design", "poster", "collage", "studio", "illustration").any { it in metaText } -> "Art & Design"
            listOf("forest", "mountain", "lake", "garden", "flower", "tree", "park", "hiking").any { it in metaText } -> "Nature"
            listOf("trip", "travel", "beach", "vacation", "flight", "paris", "kyoto", "road").any { it in metaText } -> "Travel"

            // Pure computer vision fallback rules
            sig.avgLuma < 0.24f && sig.brightHighlightRatio > 0.015f -> "Nightlife"
            sig.centerSkinRatio > 0.26f && sig.greenFoliageRatio < 0.20f -> "Portraits"
            sig.warmFoodRatio > 0.30f && sig.upperSkyRatio < 0.08f && sig.avgLuma > 0.28f -> "Food"
            sig.greenFoliageRatio > 0.22f && sig.upperSkyRatio > 0.14f -> "Nature"
            sig.upperSkyRatio > 0.25f -> "Travel"
            sig.edgeDensity > 0.24f && sig.avgSat < 0.32f -> "Architecture"
            sig.avgSat > 0.45f && sig.edgeDensity > 0.20f -> "Art & Design"
            sig.centerSkinRatio > 0.18f -> "Family"
            else -> "Travel"
        }
    }

    private fun inferMood(sig: VisualSignature, category: String): String {
        return when {
            sig.avgLuma < 0.25f -> "Crisp Night"
            sig.warmFoodRatio > 0.26f -> "Golden Hour"
            sig.greenFoliageRatio > 0.24f -> "Serene"
            category == "Portraits" || category == "Family" -> "Warm & Natural"
            sig.avgSat > 0.42f -> "Vibrant"
            else -> "Editorial"
        }
    }

    private fun buildDescriptiveTags(
        sig: VisualSignature,
        category: String,
        mood: String,
        photo: PhotoEntity
    ): List<String> {
        val tags = mutableListOf(category, mood)
        if (sig.upperSkyRatio > 0.18f) tags.add("Outdoor Sky")
        if (sig.greenFoliageRatio > 0.18f) tags.add("Greenery")
        if (sig.centerSkinRatio > 0.22f) tags.add("Subject Focus")
        if (sig.avgLuma < 0.26f) tags.add("Low Light")
        if (photo.locationTag.isNotBlank()) tags.add(photo.locationTag)
        return tags.distinct().take(5)
    }

    private fun buildCaption(category: String, mood: String, photo: PhotoEntity): String {
        val loc = if (photo.locationTag.isNotBlank()) " in ${photo.locationTag}" else ""
        return when (category) {
            "Food" -> "$mood culinary frame${loc}."
            "Nature" -> "$mood outdoor nature scene${loc}."
            "Portraits" -> "$mood subject portrait capture${loc}."
            "Nightlife" -> "$mood evening atmosphere${loc}."
            "Architecture" -> "$mood architectural composition${loc}."
            "Art & Design" -> "$mood creative visual composition${loc}."
            "Family" -> "$mood candid moment${loc}."
            "Events" -> "$mood celebration moment${loc}."
            else -> "$mood travel & scenic capture${loc}."
        }
    }

    private fun decodeScaledBitmapForAi(context: Context?, filePath: String, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        PhotoImageProcessor.decodeBitmapFromPathOrUri(context, filePath, boundsOpts)
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null

        var sampleSize = 1
        val longest = max(w, h)
        while (longest / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return PhotoImageProcessor.decodeBitmapFromPathOrUri(context, filePath, decodeOpts)
    }
}

/**
 * 100% Free Offline Background [Service] that classifies and organizes local photos
 * into gallery categories using on-device computer vision at zero cost.
 */
class AiPhotoOrganizerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_ORGANIZE_ALL

        if (action == ACTION_CANCEL) {
            activeJob?.cancel()
            AiOrganizerStatusBus.resetToIdle()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val moveIntoCategoryAlbums = intent?.getBooleanExtra(EXTRA_MOVE_ALBUMS, true) ?: true
        val onlyUntagged = intent?.getBooleanExtra(EXTRA_ONLY_UNTAGGED, false) ?: false
        val targetPhotoIds = intent?.getLongArrayExtra(EXTRA_PHOTO_IDS)?.toList().orEmpty()

        activeJob?.cancel()
        activeJob = serviceScope.launch {
            val db = GalleryDatabase.getInstance(applicationContext)
            val photoDao = db.photoDao()
            var processedCount = 0

            try {
                val candidatePhotos = if (targetPhotoIds.isNotEmpty()) {
                    photoDao.getPhotosByIds(targetPhotoIds)
                } else {
                    val allVisible = photoDao.getVisiblePhotosOnce()
                    if (onlyUntagged) {
                        val untagged = allVisible.filter { photo ->
                            !photo.tagList.any { it.equals("AI Tagged", ignoreCase = true) }
                        }
                        untagged.ifEmpty { allVisible }
                    } else {
                        allVisible
                    }
                }

                if (candidatePhotos.isEmpty()) {
                    AiOrganizerStatusBus.updateState(
                        AiOrganizerUiState.Completed(
                            organizedCount = 0,
                            results = emptyList(),
                            categoryCounts = emptyMap()
                        )
                    )
                    stopSelf(startId)
                    return@launch
                }

                val sessionResults = mutableListOf<AiPhotoAnalysisResult>()
                val total = candidatePhotos.size

                for ((index, photo) in candidatePhotos.withIndex()) {
                    AiOrganizerStatusBus.updateState(
                        AiOrganizerUiState.Running(
                            currentPhotoTitle = photo.title,
                            processedCount = index,
                            totalCount = total,
                            latestResult = sessionResults.lastOrNull()
                        )
                    )

                    val result = AiPhotoCategorizerEngine.analyzeAndOrganizePhoto(
                        photo = photo,
                        photoDao = photoDao,
                        moveIntoCategoryAlbum = moveIntoCategoryAlbums,
                        context = applicationContext
                    )
                    processedCount++
                    sessionResults.add(result)
                    AiOrganizerStatusBus.recordResult(result)

                    AiOrganizerStatusBus.updateState(
                        AiOrganizerUiState.Running(
                            currentPhotoTitle = photo.title,
                            processedCount = processedCount,
                            totalCount = total,
                            latestResult = result
                        )
                    )
                }

                val breakdown = sessionResults
                    .groupingBy { it.primaryCategory }
                    .eachCount()

                AiOrganizerStatusBus.updateState(
                    AiOrganizerUiState.Completed(
                        organizedCount = sessionResults.size,
                        results = sessionResults,
                        categoryCounts = breakdown
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_SERVICE_TAG, "Offline AI photo categorization failed", e)
                AiOrganizerStatusBus.updateState(
                    AiOrganizerUiState.Error(
                        message = e.localizedMessage ?: "Offline AI photo categorization failed.",
                        processedCount = processedCount
                    )
                )
            } finally {
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_ORGANIZE_ALL = "com.example.service.action.ORGANIZE_ALL"
        const val ACTION_ORGANIZE_IDS = "com.example.service.action.ORGANIZE_IDS"
        const val ACTION_CANCEL = "com.example.service.action.CANCEL"

        const val EXTRA_MOVE_ALBUMS = "extra_move_albums"
        const val EXTRA_ONLY_UNTAGGED = "extra_only_untagged"
        const val EXTRA_PHOTO_IDS = "extra_photo_ids"

        fun startOrganizeLibrary(
            context: Context,
            moveIntoCategoryAlbums: Boolean = true,
            onlyUntagged: Boolean = false
        ) {
            val intent = Intent(context, AiPhotoOrganizerService::class.java).apply {
                action = ACTION_ORGANIZE_ALL
                putExtra(EXTRA_MOVE_ALBUMS, moveIntoCategoryAlbums)
                putExtra(EXTRA_ONLY_UNTAGGED, onlyUntagged)
            }
            context.startService(intent)
        }

        fun startOrganizePhotosByIds(
            context: Context,
            photoIds: List<Long>,
            moveIntoCategoryAlbums: Boolean = true
        ) {
            if (photoIds.isEmpty()) return
            val intent = Intent(context, AiPhotoOrganizerService::class.java).apply {
                action = ACTION_ORGANIZE_IDS
                putExtra(EXTRA_PHOTO_IDS, photoIds.toLongArray())
                putExtra(EXTRA_MOVE_ALBUMS, moveIntoCategoryAlbums)
            }
            context.startService(intent)
        }

        fun cancelRunningService(context: Context) {
            val intent = Intent(context, AiPhotoOrganizerService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}

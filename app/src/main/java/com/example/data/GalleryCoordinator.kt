package com.example.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-scoped background coordinator for Simple Gallery.
 *
 * Holds ONLY `applicationContext`, [GalleryRepository], and a supervised IO scope
 * (zero Activity or ViewModel references, preventing memory leaks).
 *
 * Ensures that:
 * - ViewModel recreation / rotation / tab switching NEVER restarts indexing or duplicates syncs.
 * - Cached Room photos and thumbnails render FIRST (background work yields briefly on cold launch).
 * - MediaStore ContentObserver is registered once per process and cleanly re-registered on permission grant.
 * - Rapid MediaStore change events coalesce into a trailing incremental sync pass.
 */
class GalleryCoordinator private constructor(
    private val appContext: Context,
    val repository: GalleryRepository
) {
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val appStartTriggered = AtomicBoolean(false)
    private var mediaStoreDebounceJob: Job? = null
    private var syncJob: Job? = null
    private var intelligenceJob: Job? = null
    private var faceIndexJob: Job? = null
    private var isMediaObserverRegistered = false

    @Volatile
    private var pendingFollowUpSync = false
    @Volatile
    private var pendingForceRescan = false

    private val mediaStoreObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            mediaStoreDebounceJob?.cancel()
            mediaStoreDebounceJob = coordinatorScope.launch {
                delay(450L)
                requestSync(silent = true, forceRescan = false)
            }
        }
    }

    /**
     * Triggered when a ViewModel starts. Guarded by [appStartTriggered] so configuration
     * changes and ViewModel recreations do NOT re-run startup seeding, sync, or indexing.
     */
    fun onAppStart() {
        registerMediaStoreObserver(forceReRegister = false)
        if (!appStartTriggered.compareAndSet(false, true)) {
            return
        }
        coordinatorScope.launch {
            try {
                // One-time lightweight album seeding (pref-guarded no-op after first run)
                repository.ensureSeeded()

                // Give the UI frame & cached Room thumbnails full CPU/I/O priority first
                delay(120L)

                // Checkpoint-guarded incremental sync (~1ms no-op when MediaStore unchanged)
                val addedOrChanged = runSyncPass(forceRescan = false)

                // Yield again if the user immediately started scrolling cached photos
                if (ScrollPriorityCoordinator.shouldPauseBackgroundWork()) {
                    ScrollPriorityCoordinator.awaitIdleForBackground()
                }

                // Idempotent background AI & face indexing (both skip already-processed rows immediately)
                if (addedOrChanged > 0 || !isBackgroundIndexCheckedThisProcess) {
                    isBackgroundIndexCheckedThisProcess = true
                    triggerPhotoIntelligence()
                    triggerFaceIndexing()
                }
            } catch (_: Throwable) {
            }
        }

        // Upgrade fallback descriptors if a verified free SFace ONNX model finishes downloading later
        coordinatorScope.launch {
            var hadFaceModel = false
            com.example.ai.FreeModelManager.modelStates.collect { states ->
                val sfaceReady = (states[com.example.face.FaceEmbeddingEngine.MODEL_SFACE_FP32] is com.example.ai.ModelInstallState.Ready) ||
                    (states[com.example.face.FaceEmbeddingEngine.MODEL_SFACE_INT8] is com.example.ai.ModelInstallState.Ready)
                if (sfaceReady && !hadFaceModel) {
                    hadFaceModel = true
                    triggerFaceIndexing()
                }
            }
        }
    }

    @Volatile
    private var isBackgroundIndexCheckedThisProcess = false

    fun registerMediaStoreObserver(forceReRegister: Boolean = false) {
        if (isMediaObserverRegistered && !forceReRegister) return
        synchronized(this) {
            if (isMediaObserverRegistered && !forceReRegister) return
            try {
                if (isMediaObserverRegistered) {
                    runCatching {
                        appContext.contentResolver.unregisterContentObserver(mediaStoreObserver)
                    }
                    isMediaObserverRegistered = false
                }
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaStoreObserver
                )
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaStoreObserver
                )
                isMediaObserverRegistered = true
            } catch (_: Exception) {
            }
        }
    }

    fun onMediaPermissionGranted(onResult: ((Int) -> Unit)? = null) {
        registerMediaStoreObserver(forceReRegister = true)
        requestSync(silent = true, forceRescan = true, onResult = onResult)
    }

    fun requestSync(
        silent: Boolean = true,
        forceRescan: Boolean = !silent,
        onResult: ((Int) -> Unit)? = null
    ) {
        if (!silent) {
            _isSyncing.value = true
        }

        if (syncJob?.isActive == true) {
            pendingFollowUpSync = true
            if (forceRescan) pendingForceRescan = true
            return
        }

        syncJob = coordinatorScope.launch {
            var currentSilent = silent
            var currentForce = forceRescan
            try {
                while (true) {
                    val startMs = System.currentTimeMillis()
                    val addedOrChanged = runSyncPass(forceRescan = currentForce)
                    if (!currentSilent) {
                        val elapsedMs = System.currentTimeMillis() - startMs
                        if (elapsedMs < 350L) {
                            delay(350L - elapsedMs)
                        }
                        onResult?.invoke(addedOrChanged)
                    }
                    if (addedOrChanged > 0) {
                        triggerPhotoIntelligence()
                        triggerFaceIndexing()
                    }
                    if (pendingFollowUpSync) {
                        pendingFollowUpSync = false
                        currentForce = pendingForceRescan
                        pendingForceRescan = false
                        currentSilent = true
                        delay(250L)
                    } else {
                        break
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun runSyncPass(forceRescan: Boolean): Int {
        return try {
            repository.syncDeviceMediaStorePhotos(forceRescan = forceRescan)
        } catch (_: Throwable) {
            0
        }
    }

    fun triggerPhotoIntelligence() {
        if (intelligenceJob?.isActive == true) return
        intelligenceJob = coordinatorScope.launch {
            try {
                repository.runBackgroundPhotoIntelligence()
            } catch (_: Throwable) {
            }
        }
    }

    fun triggerFaceIndexing() {
        if (faceIndexJob?.isActive == true) return
        faceIndexJob = coordinatorScope.launch {
            try {
                repository.runAutomaticFaceIndexing()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: GalleryCoordinator? = null

        fun getInstance(context: Context): GalleryCoordinator {
            INSTANCE?.let { return it }
            return synchronized(this) {
                INSTANCE?.let { return it }
                val appContext = context.applicationContext
                val db = GalleryDatabase.getInstance(appContext)
                val repo = GalleryRepository(appContext, db.photoDao())
                GalleryCoordinator(appContext, repo).also { INSTANCE = it }
            }
        }
    }
}

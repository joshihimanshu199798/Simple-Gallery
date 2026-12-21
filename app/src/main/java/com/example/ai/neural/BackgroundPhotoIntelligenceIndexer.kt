package com.example.ai.neural

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.BatteryManager
import com.example.ai.DeviceCapabilityProfiler
import com.example.data.PhotoDao
import com.example.data.PhotoEntity
import com.example.data.PhotoIntelligenceEntity
import com.example.data.ScrollPriorityCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

data class PhotoIntelligenceStatus(
    val isScanning: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0
)

/**
 * Quiet, incremental, resumable background visual intelligence indexer.
 *
 * - Runs completely offline using [NeuralIntelligenceCore] on small bounded thumbnails (<= 256px).
 * - Never touches original photos or uploads anything off-device.
 * - Yields immediately when the user scrolls or opens a full-screen photo ([ScrollPriorityCoordinator]).
 * - Pauses gracefully on low battery, power-save mode, thermal throttling, or low RAM.
 * - Checkpoints each analyzed photo into Room so interrupted runs resume seamlessly.
 */
class BackgroundPhotoIntelligenceIndexer(
    private val context: Context,
    private val photoDao: PhotoDao
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private val _status = MutableStateFlow(PhotoIntelligenceStatus())
    val status: StateFlow<PhotoIntelligenceStatus> = _status.asStateFlow()

    suspend fun indexPendingPhotos(): Int = withContext(Dispatchers.Default) {
        if (!mutex.tryLock()) return@withContext 0
        try {
            val photoMeta = photoDao.getNonVideoVisibleMetaOnce()
            if (photoMeta.isEmpty()) {
                _status.value = PhotoIntelligenceStatus()
                return@withContext 0
            }

            val existingMeta = photoDao.getPhotoIntelligenceMetaOnce().associateBy { it.photoId }
            val pendingIds = photoMeta.asSequence()
                .filter { meta ->
                    val rec = existingMeta[meta.id]
                    rec == null ||
                        rec.modelId != NeuralIntelligenceCore.CORE_DESCRIPTOR_MODEL_ID ||
                        rec.dateTaken != meta.dateTaken
                }
                .map { it.id }
                .toList()

            // Prune orphans only if there are extra metadata rows
            if (existingMeta.size > photoMeta.size) {
                photoDao.pruneOrphanedPhotoIntelligence()
            }

            if (pendingIds.isEmpty()) {
                _status.value = PhotoIntelligenceStatus(
                    isScanning = false,
                    processedCount = photoMeta.size,
                    totalCount = photoMeta.size
                )
                return@withContext 0
            }

            if (shouldPauseForDeviceHealth()) {
                return@withContext 0
            }

            val pendingPhotos = ArrayList<com.example.data.PhotoEntity>(pendingIds.size)
            pendingIds.chunked(400).forEach { chunk ->
                pendingPhotos.addAll(photoDao.getPhotosByIds(chunk))
            }

            _status.value = PhotoIntelligenceStatus(
                isScanning = true,
                processedCount = 0,
                totalCount = pendingPhotos.size
            )

            var processed = 0
            var newlyIndexed = 0
            val batch = ArrayList<PhotoIntelligenceEntity>(16)

            try {
                for (photo in pendingPhotos) {
                    currentCoroutineContext().ensureActive()

                    if (ScrollPriorityCoordinator.shouldPauseBackgroundWork()) {
                        if (batch.isNotEmpty()) {
                            photoDao.upsertPhotoIntelligenceBatch(batch.toList())
                            batch.clear()
                        }
                        ScrollPriorityCoordinator.awaitIdleForBackground()
                        currentCoroutineContext().ensureActive()
                    }

                    if (shouldPauseForDeviceHealth()) {
                        break
                    }

                    val bmp = decodeSmallThumbnail(photo.filePath, maxEdge = 256)
                    if (bmp != null) {
                        val analyzed = try {
                            NeuralIntelligenceCore.analyzeBitmap(photo, bmp)
                        } finally {
                            bmp.recycle()
                        }
                        batch.add(analyzed)
                        newlyIndexed++
                    }

                    processed++
                    if (batch.size >= 16) {
                        photoDao.upsertPhotoIntelligenceBatch(batch.toList())
                        batch.clear()
                    }

                    _status.value = PhotoIntelligenceStatus(
                        isScanning = true,
                        processedCount = processed,
                        totalCount = pendingPhotos.size
                    )

                    delay(if (DeviceCapabilityProfiler.profile(appContext).isLowRamDevice) 50L else 12L)
                }
            } finally {
                if (batch.isNotEmpty()) {
                    photoDao.upsertPhotoIntelligenceBatch(batch.toList())
                    batch.clear()
                }
                _status.value = PhotoIntelligenceStatus(
                    isScanning = false,
                    processedCount = processed,
                    totalCount = pendingPhotos.size
                )
                com.example.data.GalleryDiagnostics.recordAiJobRun(pendingPhotos.size, newlyIndexed)
            }

            newlyIndexed
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            _status.value = _status.value.copy(isScanning = false)
            0
        } finally {
            mutex.unlock()
        }
    }

    private fun shouldPauseForDeviceHealth(): Boolean {
        val caps = DeviceCapabilityProfiler.profile(appContext)
        if (caps.shouldThrottleBackgroundAi()) return true
        if (isMemoryLow()) return true
        return isBatteryLowAndUnplugged()
    }

    private fun isBatteryLowAndUnplugged(): Boolean = runCatching {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (charging) return false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return false
        (level * 100) / scale < 15
    }.getOrDefault(false)

    private fun isMemoryLow(): Boolean = runCatching {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.lowMemory
    }.getOrDefault(false)

    private fun decodeSmallThumbnail(pathOrUri: String, maxEdge: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (pathOrUri.startsWith("content://")) {
                appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
            } else {
                val file = File(pathOrUri)
                if (!file.exists() || !file.canRead()) return null
                BitmapFactory.decodeFile(file.absolutePath, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxEdge * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = if (pathOrUri.startsWith("content://")) {
                appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(pathOrUri, opts)
            } ?: return null

            val rotation = readExifRotation(pathOrUri)
            val oriented = if (rotation != 0) {
                val m = Matrix().apply { postRotate(rotation.toFloat()) }
                val r = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                if (r !== raw) raw.recycle()
                r
            } else {
                raw
            }

            val dim = max(oriented.width, oriented.height)
            if (dim > maxEdge) {
                val scale = maxEdge.toFloat() / dim.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    oriented,
                    (oriented.width * scale).toInt().coerceAtLeast(1),
                    (oriented.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== oriented) oriented.recycle()
                scaled
            } else {
                oriented
            }
        }.getOrNull()
    }

    private fun readExifRotation(pathOrUri: String): Int = runCatching {
        val exif = if (pathOrUri.startsWith("content://")) {
            appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use { ExifInterface(it) }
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

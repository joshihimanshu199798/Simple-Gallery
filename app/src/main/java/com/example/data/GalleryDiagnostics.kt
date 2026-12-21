package com.example.data

import android.util.Log
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Privacy-safe startup, sync, caching, and background indexing diagnostics.
 * Never logs photo names, paths, URIs, titles, or personal metadata.
 */
object GalleryDiagnostics {
    private const val TAG = "SimpleGalleryPerf"

    enum class SyncReason {
        NONE,
        CHECKPOINT_UNCHANGED,
        GENERATION_DELTA,
        TIMESTAMP_DELTA,
        FIRST_INDEX,
        EMPTY_DB,
        VERSION_CHANGED,
        PERMISSION_CHANGED,
        FORCE_RESCAN,
        COUNT_MISMATCH_RECONCILE,
        PERMISSION_DENIED
    }

    data class Snapshot(
        val startupCacheReadMs: Long,
        val lastSyncDurationMs: Long,
        val lastSyncReason: SyncReason,
        val totalSyncCalls: Int,
        val totalFullReconciliations: Int,
        val lastMediaStoreRowsScanned: Int,
        val lastRoomRowsReprocessed: Int,
        val lastNewCount: Int,
        val lastChangedCount: Int,
        val lastDeletedCount: Int,
        val aiJobsStarted: Int,
        val aiPhotosProcessed: Int,
        val faceJobsStarted: Int,
        val facePhotosProcessed: Int,
        val thumbnailMemoryHits: Long,
        val thumbnailDiskHits: Long,
        val thumbnailMisses: Long
    ) {
        val thumbnailHitRate: Float
            get() {
                val total = thumbnailMemoryHits + thumbnailDiskHits + thumbnailMisses
                return if (total <= 0L) 0f else (thumbnailMemoryHits + thumbnailDiskHits).toFloat() / total.toFloat()
            }
    }

    private val startupCacheReadMs = AtomicLong(-1L)
    private val lastSyncDurationMs = AtomicLong(0L)
    @Volatile
    private var lastSyncReason: SyncReason = SyncReason.NONE
    private val totalSyncCalls = AtomicInteger(0)
    private val totalFullReconciliations = AtomicInteger(0)
    private val lastMediaStoreRowsScanned = AtomicInteger(0)
    private val lastRoomRowsReprocessed = AtomicInteger(0)
    private val lastNewCount = AtomicInteger(0)
    private val lastChangedCount = AtomicInteger(0)
    private val lastDeletedCount = AtomicInteger(0)
    private val aiJobsStarted = AtomicInteger(0)
    private val aiPhotosProcessed = AtomicInteger(0)
    private val faceJobsStarted = AtomicInteger(0)
    private val facePhotosProcessed = AtomicInteger(0)
    private val thumbnailMemoryHits = AtomicLong(0L)
    private val thumbnailDiskHits = AtomicLong(0L)
    private val thumbnailMisses = AtomicLong(0L)

    fun recordStartupCacheRead(durationMs: Long, cachedPhotoCount: Int) {
        if (startupCacheReadMs.compareAndSet(-1L, durationMs.coerceAtLeast(0L))) {
            safeLog("startup_cache_read durationMs=$durationMs cachedCount=$cachedPhotoCount")
        }
    }

    fun recordSyncCompleted(
        reason: SyncReason,
        durationMs: Long,
        didFullReconcile: Boolean,
        mediaStoreRowsScanned: Int,
        roomRowsReprocessed: Int,
        newCount: Int,
        changedCount: Int,
        deletedCount: Int
    ) {
        lastSyncReason = reason
        lastSyncDurationMs.set(durationMs.coerceAtLeast(0L))
        totalSyncCalls.incrementAndGet()
        if (didFullReconcile) totalFullReconciliations.incrementAndGet()
        lastMediaStoreRowsScanned.set(mediaStoreRowsScanned)
        lastRoomRowsReprocessed.set(roomRowsReprocessed)
        lastNewCount.set(newCount)
        lastChangedCount.set(changedCount)
        lastDeletedCount.set(deletedCount)
        safeLog(
            "sync reason=$reason durationMs=$durationMs fullReconcile=$didFullReconcile " +
                "scanned=$mediaStoreRowsScanned roomChecked=$roomRowsReprocessed " +
                "new=$newCount changed=$changedCount deleted=$deletedCount"
        )
    }

    fun recordAiJobRun(pendingCount: Int, processedCount: Int) {
        aiJobsStarted.incrementAndGet()
        aiPhotosProcessed.addAndGet(processedCount)
        safeLog("ai_index pending=$pendingCount processed=$processedCount")
    }

    fun recordFaceJobRun(pendingCount: Int, processedCount: Int) {
        faceJobsStarted.incrementAndGet()
        facePhotosProcessed.addAndGet(processedCount)
        safeLog("face_index pending=$pendingCount processed=$processedCount")
    }

    fun recordThumbnailMemoryHit() {
        thumbnailMemoryHits.incrementAndGet()
    }

    fun recordThumbnailDiskHit() {
        thumbnailDiskHits.incrementAndGet()
    }

    fun recordThumbnailMiss() {
        thumbnailMisses.incrementAndGet()
    }

    fun snapshot(): Snapshot = Snapshot(
        startupCacheReadMs = startupCacheReadMs.get(),
        lastSyncDurationMs = lastSyncDurationMs.get(),
        lastSyncReason = lastSyncReason,
        totalSyncCalls = totalSyncCalls.get(),
        totalFullReconciliations = totalFullReconciliations.get(),
        lastMediaStoreRowsScanned = lastMediaStoreRowsScanned.get(),
        lastRoomRowsReprocessed = lastRoomRowsReprocessed.get(),
        lastNewCount = lastNewCount.get(),
        lastChangedCount = lastChangedCount.get(),
        lastDeletedCount = lastDeletedCount.get(),
        aiJobsStarted = aiJobsStarted.get(),
        aiPhotosProcessed = aiPhotosProcessed.get(),
        faceJobsStarted = faceJobsStarted.get(),
        facePhotosProcessed = facePhotosProcessed.get(),
        thumbnailMemoryHits = thumbnailMemoryHits.get(),
        thumbnailDiskHits = thumbnailDiskHits.get(),
        thumbnailMisses = thumbnailMisses.get()
    )

    fun resetForTest() {
        startupCacheReadMs.set(-1L)
        lastSyncDurationMs.set(0L)
        lastSyncReason = SyncReason.NONE
        totalSyncCalls.set(0)
        totalFullReconciliations.set(0)
        lastMediaStoreRowsScanned.set(0)
        lastRoomRowsReprocessed.set(0)
        lastNewCount.set(0)
        lastChangedCount.set(0)
        lastDeletedCount.set(0)
        aiJobsStarted.set(0)
        aiPhotosProcessed.set(0)
        faceJobsStarted.set(0)
        facePhotosProcessed.set(0)
        thumbnailMemoryHits.set(0L)
        thumbnailDiskHits.set(0L)
        thumbnailMisses.set(0L)
    }

    private fun safeLog(message: String) {
        try {
            Log.i(TAG, message)
        } catch (_: Throwable) {
            // Robolectric / plain JVM fallback
        }
    }
}

package com.example.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates CPU, disk I/O, and decoder priority across Simple Gallery.
 *
 * Priority order:
 * 1. Visible image rendering
 * 2. Upcoming thumbnail preloading
 * 3. User-requested full-screen photo viewing
 * 4. Background indexing / face recognition / organizing
 */
object ScrollPriorityCoordinator {
    private val scrolling = AtomicBoolean(false)
    private val viewingFullScreen = AtomicBoolean(false)
    private val lastScrollEventMs = AtomicLong(0L)

    private val _isUserInteracting = MutableStateFlow(false)
    val isUserInteracting: StateFlow<Boolean> = _isUserInteracting.asStateFlow()

    fun setScrolling(active: Boolean) {
        scrolling.set(active)
        if (active) {
            lastScrollEventMs.set(System.currentTimeMillis())
        }
        publishState()
    }

    fun setViewingFullScreen(active: Boolean) {
        viewingFullScreen.set(active)
        if (!active) {
            lastScrollEventMs.set(System.currentTimeMillis())
        }
        publishState()
    }

    fun markScrollPulse() {
        lastScrollEventMs.set(System.currentTimeMillis())
    }

    fun shouldPauseBackgroundWork(settleCooldownMs: Long = 450L): Boolean {
        if (scrolling.get() || viewingFullScreen.get()) return true
        val elapsed = System.currentTimeMillis() - lastScrollEventMs.get()
        return elapsed in 0L until settleCooldownMs
    }

    /**
     * Suspends background workers until active scrolling and full-screen viewing settle.
     */
    suspend fun awaitIdleForBackground(settleCooldownMs: Long = 450L) {
        while (shouldPauseBackgroundWork(settleCooldownMs)) {
            delay(150L)
        }
    }

    private fun publishState() {
        _isUserInteracting.value = scrolling.get() || viewingFullScreen.get()
    }

    /** Reset helper for unit tests. */
    fun resetForTest() {
        scrolling.set(false)
        viewingFullScreen.set(false)
        lastScrollEventMs.set(0L)
        _isUserInteracting.value = false
    }
}

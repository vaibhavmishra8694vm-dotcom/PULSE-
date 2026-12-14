package com.pulse.player.data.scanner

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Debounces and batches rapid MediaStore ContentObserver bursts into a single callback
 * after [debounceMs] of quiet time, preventing repeated rescans during bulk file operations.
 */
class DebouncedObserverThrottler(
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val onFlush: () -> Unit
) {
    private var pendingJob: Job? = null
    private var pendingBurstCount: Int = 0

    val bufferedEventsCount: Int
        get() = pendingBurstCount

    fun notifyChange() {
        pendingBurstCount++
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(debounceMs)
            pendingBurstCount = 0
            pendingJob = null
            onFlush()
        }
    }

    fun cancel() {
        pendingJob?.cancel()
        pendingJob = null
        pendingBurstCount = 0
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 1_000L
    }
}

package com.pulse.player.player

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pure, unit-testable wake-lock acquisition/renewal/release controller.
 *
 * Guarantees:
 * - At most one lock is held at any time.
 * - Acquires with [timeoutMs] when playback starts.
 * - Renews every [renewIntervalMs] (30 minutes) while [isPlaying] remains true.
 * - Cancels renewal and releases immediately on pause, stop, ended, error, or destroy.
 */
internal class WakeLockRenewalController(
    private val acquireLock: (timeoutMs: Long) -> Unit,
    private val releaseLock: () -> Unit,
    private val isLockHeld: () -> Boolean,
    val renewIntervalMs: Long = DEFAULT_RENEW_INTERVAL_MS,
    val timeoutMs: Long = DEFAULT_WAKE_LOCK_TIMEOUT_MS
) {
    private var renewalJob: Job? = null
    private var heldCount: Int = 0
    private var activePlaying: Boolean = false

    val isActive: Boolean get() = activePlaying
    val currentHeldCount: Int get() = heldCount

    fun setPlaying(
        isPlaying: Boolean,
        scope: CoroutineScope? = null,
        isStillPlaying: () -> Boolean = { activePlaying }
    ) {
        if (isPlaying) {
            if (!activePlaying) {
                activePlaying = true
                if (!isLockHeld()) {
                    acquireLock(timeoutMs)
                    heldCount = 1
                } else {
                    // Refresh existing single lock without creating a second one.
                    acquireLock(timeoutMs)
                    heldCount = 1
                }
            }
            if (scope != null && renewalJob?.isActive != true) {
                startRenewalLoop(scope, isStillPlaying)
            }
        } else {
            release()
        }
    }

    fun refreshIfHeld() {
        if (!activePlaying) return
        if (isLockHeld()) {
            acquireLock(timeoutMs)
            heldCount = 1
        }
    }

    fun release() {
        activePlaying = false
        renewalJob?.cancel()
        renewalJob = null
        if (isLockHeld() || heldCount > 0) {
            releaseLock()
        }
        heldCount = 0
    }

    private fun startRenewalLoop(
        scope: CoroutineScope,
        isStillPlaying: () -> Boolean
    ) {
        renewalJob?.cancel()
        renewalJob = scope.launch {
            while (isActive && activePlaying) {
                delay(renewIntervalMs)
                if (!isActive || !activePlaying || !isStillPlaying()) {
                    release()
                    break
                }
                refreshIfHeld()
            }
        }
    }

    companion object {
        const val DEFAULT_RENEW_INTERVAL_MS = 30L * 60L * 1000L // 30 minutes
        const val DEFAULT_WAKE_LOCK_TIMEOUT_MS = 2L * 60L * 60L * 1000L // 2 hour safety cap
    }
}

/**
 * Manages a single partial CPU wake lock held strictly while audio/video background playback
 * is active, renewing it every 30 minutes and releasing immediately on pause, stop, ended,
 * error, or service destroy.
 */
internal class PlaybackWakeLockHelper(
    context: Context,
    tag: String
) {
    private val appContext = context.applicationContext
    private val wakeLockTag = tag
    private var wakeLock: PowerManager.WakeLock? = null

    private val controller = WakeLockRenewalController(
        acquireLock = { timeoutMs ->
            val lock = wakeLock ?: createWakeLock().also { wakeLock = it } ?: return@WakeLockRenewalController
            runCatching { lock.acquire(timeoutMs) }
        },
        releaseLock = {
            val lock = wakeLock ?: return@WakeLockRenewalController
            runCatching {
                if (lock.isHeld) {
                    lock.release()
                }
            }
        },
        isLockHeld = {
            wakeLock?.let { runCatching { it.isHeld }.getOrDefault(false) } ?: false
        }
    )

    fun setPlaying(
        isPlaying: Boolean,
        scope: CoroutineScope? = null,
        isStillPlaying: () -> Boolean = { isPlaying }
    ) {
        controller.setPlaying(isPlaying = isPlaying, scope = scope, isStillPlaying = isStillPlaying)
    }

    fun refreshIfHeld() {
        controller.refreshIfHeld()
    }

    fun release() {
        controller.release()
    }

    private fun createWakeLock(): PowerManager.WakeLock? {
        return runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, wakeLockTag).apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }
}

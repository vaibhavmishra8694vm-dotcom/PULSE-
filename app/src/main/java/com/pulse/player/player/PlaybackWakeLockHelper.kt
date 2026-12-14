package com.pulse.player.player

import android.content.Context
import android.os.PowerManager

/**
 * Manages a partial CPU wake lock held strictly while audio playback is active.
 * Acquiring only during active playback and releasing immediately on pause/stop/destroy
 * prevents idle battery drain when playback is paused or finished.
 */
internal class PlaybackWakeLockHelper(
    context: Context,
    tag: String
) {
    private val appContext = context.applicationContext
    private val wakeLockTag = tag
    private var wakeLock: PowerManager.WakeLock? = null

    fun setPlaying(isPlaying: Boolean) {
        if (isPlaying) {
            acquire()
        } else {
            release()
        }
    }

    fun refreshIfHeld() {
        val lock = wakeLock ?: return
        if (lock.isHeld) {
            runCatching { lock.acquire(WAKE_LOCK_TIMEOUT_MS) }
        }
    }

    fun release() {
        val lock = wakeLock ?: return
        runCatching {
            if (lock.isHeld) {
                lock.release()
            }
        }
    }

    private fun acquire() {
        val lock = wakeLock ?: createWakeLock().also { wakeLock = it } ?: return
        runCatching {
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun createWakeLock(): PowerManager.WakeLock? {
        return runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, wakeLockTag).apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    companion object {
        // Safety cap per playback segment; refreshed automatically on track transitions.
        private const val WAKE_LOCK_TIMEOUT_MS = 2L * 60L * 60L * 1000L
    }
}

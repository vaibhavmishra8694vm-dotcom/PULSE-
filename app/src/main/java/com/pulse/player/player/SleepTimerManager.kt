package com.pulse.player.player

import android.os.SystemClock
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.SleepTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class SleepTimerManager(
    private val scope: CoroutineScope,
    private val onStateUpdate: ((SleepTimerState) -> SleepTimerState) -> Unit,
    private val onTimerExpired: () -> Unit,
    private val onFadeVolume: ((Float) -> Unit)? = null,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var sleepTimerJob: Job? = null
    private var isFadingOut: Boolean = false

    fun startMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancel()
            return
        }
        sleepTimerJob?.cancel()
        if (isFadingOut) {
            isFadingOut = false
            onFadeVolume?.invoke(1.0f)
        }
        val totalMs = minutes * 60_000L
        onStateUpdate {
            SleepTimerState(
                mode = SleepTimerMode.DURATION,
                remainingMs = totalMs,
                totalDurationMs = totalMs
            )
        }
        sleepTimerJob = scope.launch {
            val endTimeMs = clockMs() + totalMs
            while (isActive) {
                val remaining = (endTimeMs - clockMs()).coerceAtLeast(0L)
                onStateUpdate { current ->
                    if (current.mode != SleepTimerMode.DURATION) {
                        current
                    } else {
                        current.copy(remainingMs = remaining)
                    }
                }
                if (remaining <= 0L) {
                    if (isFadingOut) {
                        onFadeVolume?.invoke(0.0f)
                    }
                    onTimerExpired()
                    isFadingOut = false
                    onFadeVolume?.invoke(1.0f)
                    sleepTimerJob = null
                    onStateUpdate { SleepTimerState() }
                    break
                }
                if (onFadeVolume != null && remaining <= FADE_OUT_WINDOW_MS) {
                    isFadingOut = true
                    val fraction = (remaining.toFloat() / FADE_OUT_WINDOW_MS.toFloat()).coerceIn(0.0f, 1.0f)
                    onFadeVolume.invoke(fraction)
                    delay(FADE_TICK_MS.coerceAtMost(remaining))
                } else {
                    val step = if (onFadeVolume != null && remaining - FADE_OUT_WINDOW_MS < TICK_MS) {
                        (remaining - FADE_OUT_WINDOW_MS).coerceAtLeast(50L)
                    } else {
                        TICK_MS.coerceAtMost(remaining)
                    }
                    delay(step)
                }
            }
        }
    }

    fun setEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (isFadingOut) {
            isFadingOut = false
            onFadeVolume?.invoke(1.0f)
        }
        onStateUpdate {
            SleepTimerState(mode = SleepTimerMode.END_OF_TRACK)
        }
    }

    fun cancel() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (isFadingOut) {
            isFadingOut = false
            onFadeVolume?.invoke(1.0f)
        }
        onStateUpdate { SleepTimerState() }
    }

    companion object {
        private const val TICK_MS = 1_000L
        private const val FADE_OUT_WINDOW_MS = 3_000L
        private const val FADE_TICK_MS = 100L
    }
}

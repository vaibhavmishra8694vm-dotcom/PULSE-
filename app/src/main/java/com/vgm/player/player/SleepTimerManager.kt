package com.vgm.player.player

import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class SleepTimerManager(
    private val scope: CoroutineScope,
    private val onStateUpdate: ((SleepTimerState) -> SleepTimerState) -> Unit,
    private val onTimerExpired: () -> Unit
) {
    private var sleepTimerJob: Job? = null

    fun startMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancel()
            return
        }
        sleepTimerJob?.cancel()
        val totalMs = minutes * 60_000L
        onStateUpdate {
            SleepTimerState(
                mode = SleepTimerMode.DURATION,
                remainingMs = totalMs,
                totalDurationMs = totalMs
            )
        }
        sleepTimerJob = scope.launch {
            val endTimeMs = System.currentTimeMillis() + totalMs
            while (isActive) {
                val remaining = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                onStateUpdate { current ->
                    if (current.mode != SleepTimerMode.DURATION) {
                        current
                    } else {
                        current.copy(remainingMs = remaining)
                    }
                }
                if (remaining <= 0L) {
                    onTimerExpired()
                    cancel()
                    break
                }
                delay(1_000L)
            }
        }
    }

    fun setEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        onStateUpdate {
            SleepTimerState(mode = SleepTimerMode.END_OF_TRACK)
        }
    }

    fun cancel() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        onStateUpdate { SleepTimerState() }
    }
}

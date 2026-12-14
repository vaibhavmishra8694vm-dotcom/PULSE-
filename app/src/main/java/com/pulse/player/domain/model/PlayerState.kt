package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable
import java.util.Locale

enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

enum class SleepTimerMode {
    OFF,
    DURATION,
    END_OF_TRACK
}

@Immutable
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingMs: Long = 0L,
    val totalDurationMs: Long = 0L
) {
    val isActive: Boolean
        get() = mode != SleepTimerMode.OFF

    fun formatBadge(): String? = when (mode) {
        SleepTimerMode.OFF -> null
        SleepTimerMode.END_OF_TRACK -> "1T"
        SleepTimerMode.DURATION -> {
            val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            if (minutes >= 1L) {
                "${minutes}m"
            } else {
                "${seconds}s"
            }
        }
    }

    fun formatDetailedRemaining(): String? = when (mode) {
        SleepTimerMode.OFF -> null
        SleepTimerMode.END_OF_TRACK -> "Ends after current track"
        SleepTimerMode.DURATION -> {
            val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            String.format(Locale.US, "%02d:%02d remaining", minutes, seconds)
        }
    }
}

@Immutable
data class QueueItem(
    val queueId: Long,
    val mediaIndex: Int,
    val song: Song
)

@Immutable
data class RemovedQueueItem(
    val song: Song,
    val orderedIndex: Int,
    val wasCurrent: Boolean,
    val previousPositionMs: Long
)

@Immutable
data class PlayerState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val queue: List<Song> = emptyList(),
    val orderedQueue: List<QueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSource: String = DEFAULT_PLAYBACK_SOURCE,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val activeAudioDeviceId: Int? = null,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    companion object {
        const val DEFAULT_PLAYBACK_SOURCE = "Library"

        fun formatQueueSummary(songs: List<Song>): String {
            val count = songs.size
            val countLabel = if (count == 1) "1 song" else "$count songs"
            val totalMs = songs.sumOf { it.durationMs.coerceAtLeast(0L) }
            val totalMinutes = (totalMs / 60_000L).toInt()
            val durationLabel = when {
                totalMs <= 0L -> "0 min"
                totalMinutes < 1 -> "< 1 min"
                totalMinutes >= 60 -> {
                    val hours = totalMinutes / 60
                    val mins = totalMinutes % 60
                    if (mins == 0) {
                        String.format(Locale.US, "%d hr", hours)
                    } else {
                        String.format(Locale.US, "%d hr %d min", hours, mins)
                    }
                }
                else -> String.format(Locale.US, "%d min", totalMinutes)
            }
            return "$countLabel • $durationLabel"
        }
    }
}

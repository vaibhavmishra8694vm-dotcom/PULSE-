package com.example.domain.model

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
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    companion object {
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

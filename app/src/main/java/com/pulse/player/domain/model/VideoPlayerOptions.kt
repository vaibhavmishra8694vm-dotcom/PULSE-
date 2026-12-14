package com.pulse.player.domain.model

import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

const val VIDEO_END_RESET_THRESHOLD_MS = 3_000L

val VIDEO_SPEED_PRESETS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f, 8.0f)

enum class VideoDecoderMode(val key: String) {
    HW("hw"),
    SW("sw");

    fun toggled(): VideoDecoderMode = if (this == HW) SW else HW

    companion object {
        fun fromKey(raw: String?): VideoDecoderMode =
            entries.firstOrNull { it.key == raw } ?: HW
    }
}

enum class VideoAspectRatioMode(val key: String) {
    FIT("fit"),
    FILL("fill"),
    ZOOM("zoom"),
    RATIO_16_9("16_9"),
    RATIO_4_3("4_3"),
    ORIGINAL("original");

    fun next(): VideoAspectRatioMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(raw: String?): VideoAspectRatioMode =
            entries.firstOrNull { it.key == raw } ?: FIT
    }
}

enum class VideoOrientationMode(val key: String) {
    AUTO("auto"),
    LANDSCAPE("landscape"),
    PORTRAIT("portrait");

    fun next(): VideoOrientationMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(raw: String?): VideoOrientationMode =
            entries.firstOrNull { it.key == raw } ?: AUTO
    }
}

enum class VideoRepeatMode(val key: String) {
    ORDER("order"),
    REPEAT_ONE("repeat_one"),
    SHUFFLE("shuffle"),
    REPEAT_ALL("repeat_all"),
    STOP_AFTER_CURRENT("stop_after_current");

    companion object {
        fun fromKey(raw: String?): VideoRepeatMode =
            entries.firstOrNull { it.key == raw } ?: ORDER
    }
}

/**
 * Determines the starting playback position when opening a video.
 * - Restarts from 0 when saved position is <= 0 or within the last [endThresholdMs] (3 seconds) of the video.
 * - Otherwise resumes from the saved position (clamped to duration when known).
 */
fun resolveResumePositionMs(
    savedPositionMs: Long,
    durationMs: Long,
    endThresholdMs: Long = VIDEO_END_RESET_THRESHOLD_MS
): Long {
    if (savedPositionMs <= 0L) return 0L
    if (durationMs > 0L) {
        val remainingMs = durationMs - savedPositionMs
        if (remainingMs <= endThresholdMs) {
            return 0L
        }
        return savedPositionMs.coerceIn(0L, durationMs)
    }
    return savedPositionMs
}

/**
 * Computes the position value to persist into `video_progress`.
 * Returns 0 if the video finished within [endThresholdMs] so the next open starts from 0.
 */
fun computePositionToPersistMs(
    currentPositionMs: Long,
    durationMs: Long,
    endThresholdMs: Long = VIDEO_END_RESET_THRESHOLD_MS
): Long {
    if (currentPositionMs <= 0L) return 0L
    if (durationMs > 0L && (durationMs - currentPositionMs) <= endThresholdMs) {
        return 0L
    }
    return currentPositionMs
}

/**
 * Selects the next video index in the active video queue, handling both manual Next taps
 * and automatic playback completion according to [repeatMode] and [autoPlayNext].
 */
fun selectNextVideoIndex(
    currentIndex: Int,
    queueSize: Int,
    repeatMode: VideoRepeatMode,
    autoPlayNext: Boolean,
    isManualNext: Boolean,
    randomInt: (bound: Int) -> Int = { bound -> Random.nextInt(bound) }
): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null

    if (isManualNext) {
        return when {
            repeatMode == VideoRepeatMode.SHUFFLE && queueSize > 1 -> {
                pickDifferentRandomIndex(currentIndex, queueSize, randomInt)
            }
            currentIndex + 1 < queueSize -> currentIndex + 1
            repeatMode == VideoRepeatMode.REPEAT_ALL || repeatMode == VideoRepeatMode.REPEAT_ONE -> 0
            else -> null
        }
    }

    // Automatic completion behavior
    return when (repeatMode) {
        VideoRepeatMode.REPEAT_ONE -> currentIndex
        VideoRepeatMode.STOP_AFTER_CURRENT -> null
        VideoRepeatMode.ORDER -> {
            if (!autoPlayNext) null
            else if (currentIndex + 1 < queueSize) currentIndex + 1
            else null
        }
        VideoRepeatMode.REPEAT_ALL -> {
            if (!autoPlayNext) null
            else (currentIndex + 1) % queueSize
        }
        VideoRepeatMode.SHUFFLE -> {
            if (!autoPlayNext) null
            else if (queueSize > 1) pickDifferentRandomIndex(currentIndex, queueSize, randomInt)
            else null
        }
    }
}

/**
 * Selects the previous video index in the active video queue.
 */
fun selectPreviousVideoIndex(
    currentIndex: Int,
    queueSize: Int,
    repeatMode: VideoRepeatMode
): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    return when {
        currentIndex > 0 -> currentIndex - 1
        repeatMode == VideoRepeatMode.REPEAT_ALL -> queueSize - 1
        else -> null
    }
}

private fun pickDifferentRandomIndex(
    currentIndex: Int,
    queueSize: Int,
    randomInt: (bound: Int) -> Int
): Int {
    val raw = randomInt(queueSize - 1).coerceIn(0, queueSize - 2)
    return if (raw >= currentIndex) raw + 1 else raw
}

fun formatVideoTimestamp(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatVideoSpeed(speed: Float): String {
    val clamped = speed.coerceIn(0.25f, 8.0f)
    val nearestInt = clamped.toInt().toFloat()
    return when {
        abs(clamped - nearestInt) < 0.005f -> "${clamped.toInt()}x"
        abs((clamped * 10f) - (clamped * 10f).toInt().toFloat()) < 0.05f ->
            String.format(Locale.US, "%.1fx", clamped)
        else -> String.format(Locale.US, "%.2fx", clamped)
    }
}

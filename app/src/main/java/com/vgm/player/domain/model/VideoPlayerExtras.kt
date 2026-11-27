package com.vgm.player.domain.model

import java.util.Locale

const val MIN_AB_REPEAT_SPAN_MS = 500L
const val SUBTITLE_DELAY_STEP_MS = 100L
const val AUDIO_DELAY_STEP_MS = 50L
const val MIN_DOUBLE_TAP_SEEK_SECONDS = 5
const val MAX_DOUBLE_TAP_SEEK_SECONDS = 30

data class AbRepeatState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val hasPointA: Boolean get() = pointAMs != null
    val isLooping: Boolean get() = pointAMs != null && pointBMs != null
}

/**
 * 3-step AB Repeat state transition:
 * 1. First tap sets point A.
 * 2. Second tap sets point B (auto-swapping if B < A and enforcing a minimum span).
 * 3. Third tap clears both A and B.
 */
fun nextAbRepeatState(
    current: AbRepeatState,
    currentPositionMs: Long,
    durationMs: Long
): AbRepeatState {
    val clampedPos = if (durationMs > 0L) {
        currentPositionMs.coerceIn(0L, durationMs)
    } else {
        currentPositionMs.coerceAtLeast(0L)
    }

    return when {
        current.pointAMs == null -> {
            AbRepeatState(pointAMs = clampedPos, pointBMs = null)
        }

        current.pointBMs == null -> {
            val rawA = current.pointAMs
            val orderedA = minOf(rawA, clampedPos)
            val orderedB = maxOf(rawA, clampedPos)
            val finalB = if (orderedB - orderedA < MIN_AB_REPEAT_SPAN_MS) {
                if (durationMs > 0L) {
                    (orderedA + MIN_AB_REPEAT_SPAN_MS).coerceAtMost(durationMs)
                } else {
                    orderedA + MIN_AB_REPEAT_SPAN_MS
                }
            } else {
                orderedB
            }
            if (finalB <= orderedA) {
                AbRepeatState()
            } else {
                AbRepeatState(pointAMs = orderedA, pointBMs = finalB)
            }
        }

        else -> AbRepeatState()
    }
}

/**
 * Returns the loop-back target position (point A) when playback reaches or passes point B,
 * or null if no jump is required.
 */
fun resolveAbRepeatJumpTargetMs(
    state: AbRepeatState,
    currentPositionMs: Long
): Long? {
    val a = state.pointAMs ?: return null
    val b = state.pointBMs ?: return null
    if (b <= a) return null
    return if (currentPositionMs >= b) a else null
}

enum class SubtitleColorOption(val key: String, val argb: Int) {
    WHITE("white", 0xFFFFFFFF.toInt()),
    YELLOW("yellow", 0xFFFFEB3B.toInt()),
    GREEN("green", 0xFF1DB954.toInt()),
    CYAN("cyan", 0xFF4DD0E1.toInt());

    companion object {
        fun fromKey(raw: String?): SubtitleColorOption =
            entries.firstOrNull { it.key == raw } ?: WHITE
    }
}

enum class SubtitleBackgroundOption(val key: String, val argb: Int) {
    SEMI_TRANSPARENT("semi", 0x99000000.toInt()),
    SOLID_BLACK("solid", 0xFF000000.toInt()),
    NONE("none", 0x00000000);

    companion object {
        fun fromKey(raw: String?): SubtitleBackgroundOption =
            entries.firstOrNull { it.key == raw } ?: SEMI_TRANSPARENT
    }
}

data class SubtitleStyleSettings(
    val textSizeSp: Float = 18f,
    val textColor: SubtitleColorOption = SubtitleColorOption.WHITE,
    val background: SubtitleBackgroundOption = SubtitleBackgroundOption.SEMI_TRANSPARENT,
    val bottomPaddingDp: Int = 28
)

data class VideoBookmark(
    val id: Long = 0L,
    val videoId: Long,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class VideoTrackPrefs(
    val videoId: Long,
    val subtitleDisabled: Boolean = false,
    val subtitleTrackKey: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val audioTrackKey: String? = null,
    val audioDelayMs: Long = 0L
)

data class VideoSubtitleTrackOption(
    val key: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isExternal: Boolean = false
)

data class VideoAudioTrackOption(
    val key: String,
    val label: String,
    val language: String?,
    val channelCount: Int,
    val groupIndex: Int,
    val trackIndex: Int
)

/**
 * Pure subtitle timestamp shifting engine supporting .srt, .vtt, .ass, and .ssa files.
 * Shifts every cue timestamp by [offsetMs] (+/- 100 ms steps), clamping timestamps to >= 0 ms.
 */
object SubtitleDelayShifter {

    private val SRT_TIMECODE_REGEX = Regex(
        """(\d{1,2}:\d{2}:\d{2}[,.]\d{3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,.]\d{3})"""
    )

    private val VTT_TIMECODE_REGEX = Regex(
        """((?:\d{1,2}:)?\d{2}:\d{2}\.\d{3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}\.\d{3})"""
    )

    private val ASS_DIALOGUE_REGEX = Regex(
        """^(Dialogue:\s*[^,]*,\s*)(\d+:\d{2}:\d{2}\.\d{2})(\s*,\s*)(\d+:\d{2}:\d{2}\.\d{2})(.*)$""",
        RegexOption.MULTILINE
    )

    fun shiftSubtitleContent(
        content: String,
        extension: String,
        offsetMs: Long
    ): String {
        if (offsetMs == 0L || content.isEmpty()) return content
        return when (extension.lowercase(Locale.ROOT).removePrefix(".")) {
            "vtt" -> shiftVttContent(content, offsetMs)
            "ass", "ssa" -> shiftAssContent(content, offsetMs)
            else -> shiftSrtContent(content, offsetMs)
        }
    }

    fun shiftSrtContent(content: String, offsetMs: Long): String {
        return SRT_TIMECODE_REGEX.replace(content) { match ->
            val startMs = parseSrtTimestampMs(match.groupValues[1]) ?: return@replace match.value
            val endMs = parseSrtTimestampMs(match.groupValues[2]) ?: return@replace match.value
            val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
            val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
            "${formatSrtTimestampMs(shiftedStart)} --> ${formatSrtTimestampMs(shiftedEnd)}"
        }
    }

    fun shiftVttContent(content: String, offsetMs: Long): String {
        return VTT_TIMECODE_REGEX.replace(content) { match ->
            val startMs = parseVttTimestampMs(match.groupValues[1]) ?: return@replace match.value
            val endMs = parseVttTimestampMs(match.groupValues[2]) ?: return@replace match.value
            val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
            val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
            "${formatVttTimestampMs(shiftedStart)} --> ${formatVttTimestampMs(shiftedEnd)}"
        }
    }

    fun shiftAssContent(content: String, offsetMs: Long): String {
        return ASS_DIALOGUE_REGEX.replace(content) { match ->
            val prefix = match.groupValues[1]
            val startMs = parseAssTimestampMs(match.groupValues[2]) ?: return@replace match.value
            val mid = match.groupValues[3]
            val endMs = parseAssTimestampMs(match.groupValues[4]) ?: return@replace match.value
            val tail = match.groupValues[5]
            val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
            val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
            "$prefix${formatAssTimestampMs(shiftedStart)}$mid${formatAssTimestampMs(shiftedEnd)}$tail"
        }
    }

    fun parseSrtTimestampMs(raw: String): Long? {
        val normalized = raw.trim().replace('.', ',')
        val parts = normalized.split(":", ",")
        if (parts.size != 4) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val s = parts[2].toLongOrNull() ?: return null
        val ms = parts[3].toLongOrNull() ?: return null
        return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
    }

    fun formatSrtTimestampMs(totalMs: Long): String {
        val safe = totalMs.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val ms = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun parseVttTimestampMs(raw: String): Long? {
        val parts = raw.trim().split(":", ".")
        return when (parts.size) {
            4 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toLongOrNull() ?: return null
                val ms = parts[3].toLongOrNull() ?: return null
                ((h * 3600L) + (m * 60L) + s) * 1000L + ms
            }
            3 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toLongOrNull() ?: return null
                val ms = parts[2].toLongOrNull() ?: return null
                ((m * 60L) + s) * 1000L + ms
            }
            else -> null
        }
    }

    fun formatVttTimestampMs(totalMs: Long): String {
        val safe = totalMs.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val ms = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, ms)
    }

    fun parseAssTimestampMs(raw: String): Long? {
        val parts = raw.trim().split(":", ".")
        if (parts.size != 4) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val s = parts[2].toLongOrNull() ?: return null
        val cs = parts[3].toLongOrNull() ?: return null
        return ((h * 3600L) + (m * 60L) + s) * 1000L + (cs * 10L)
    }

    fun formatAssTimestampMs(totalMs: Long): String {
        val safe = totalMs.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val cs = (safe % 1_000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
    }
}

package com.vgm.player.data.lyrics

import com.vgm.player.domain.model.LyricLine
import com.vgm.player.domain.model.SongLyrics

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("""^\[[a-zA-Z]+:.*]$""")

    /**
     * Parses raw text as either synced [SongLyrics.Synced] if LRC timestamps are detected,
     * or [SongLyrics.Plain] if plain multi-line lyrics text is found.
     */
    fun parse(rawContent: String, sourceLabel: String): SongLyrics = runCatching {
        val normalized = rawContent.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isBlank()) return@runCatching SongLyrics.None

        var offsetMs = 0L
        val syncedEntries = mutableListOf<LyricLine>()

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val offsetMatch = OFFSET_REGEX.matchEntire(line)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) {
                if (METADATA_TAG_REGEX.matches(line)) continue
                continue
            }

            val lyricText = line.substring(matches.last().range.last + 1).trim()
            if (lyricText.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fractionStr = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fractionStr.length) {
                    0 -> 0L
                    1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
                    else -> (fractionStr.take(3).toLongOrNull() ?: 0L)
                }
                val timestamp = ((minutes * 60_000L) + (seconds * 1_000L) + millis - offsetMs)
                    .coerceAtLeast(0L)
                syncedEntries.add(LyricLine(timestampMs = timestamp, text = lyricText))
            }
        }

        if (syncedEntries.isNotEmpty()) {
            return@runCatching SongLyrics.Synced(
                lines = syncedEntries.sortedBy { it.timestampMs },
                sourceLabel = sourceLabel
            )
        }

        val plainLines = normalized
            .lineSequence()
            .map { it.trimEnd() }
            .toList()
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }

        if (plainLines.any { it.isNotBlank() }) {
            SongLyrics.Plain(
                text = plainLines.joinToString("\n"),
                lines = plainLines,
                sourceLabel = sourceLabel
            )
        } else {
            SongLyrics.None
        }
    }.getOrDefault(SongLyrics.None)

    /**
     * Binary-searches the sorted [lines] for the latest line whose timestamp <= [positionMs].
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().timestampMs) return -1

        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}

package com.pulse.player.security

import android.content.Context
import android.net.Uri
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Strictly local, privacy-safe ring-buffer log for video playback events.
 *
 * Stores only:
 * - UTC timestamp
 * - Engine name (EXO or VLC)
 * - Event type (prepared, error, retry, engine-switch, ended, replay, seek, release)
 * - Error class or code name (never exception messages)
 * - Position and duration buckets (e.g. `00:35-00:40`)
 * - File extension (e.g. `mkv`, `mp4`, or `stream`)
 * - Container and codec names when available
 *
 * Never stores file names, titles, paths, URIs, or URLs. Nothing is ever sent over the network.
 */
object LocalPlaybackLog {

    const val LOG_FILE_NAME = "pulse_playback_log.txt"
    const val MAX_LINES = 200
    const val MAX_BYTES = 64 * 1024
    const val BUCKET_SECONDS = 5L

    private val isoUtcFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

    private val fileLock = Any()

    @Volatile
    private var recordingEnabled: Boolean = true

    private val allowedEventTypes = setOf(
        "prepared",
        "error",
        "retry",
        "engine-switch",
        "ended",
        "replay",
        "seek",
        "release"
    )

    private val knownExtensions = Regex("^[a-z0-9]{1,8}$")
    private val safeTokenRegex = Regex("[^A-Za-z0-9._:/+-]")
    private val mimeTypeRegex = Regex("^(?:video|audio|application|text|image)/[A-Za-z0-9.+_-]{1,32}$", RegexOption.IGNORE_CASE)
    private val driveOrPathLikeRegex = Regex("""[A-Za-z]:\\|\.{2}|/[^\s]+""")

    fun setEnabled(enabled: Boolean) {
        recordingEnabled = enabled
    }

    fun isEnabled(): Boolean = recordingEnabled

    fun record(
        context: Context,
        engine: String,
        event: String,
        errorName: String? = null,
        positionMs: Long = -1L,
        durationMs: Long = -1L,
        extension: String? = null,
        container: String? = null,
        codec: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ) {
        if (!recordingEnabled) return
        val line = formatEntry(
            engine = engine,
            event = event,
            errorName = errorName,
            positionMs = positionMs,
            durationMs = durationMs,
            extension = extension,
            container = container,
            codec = codec,
            timestampEpochMs = timestampEpochMs
        )
        runCatching {
            appendLineToFile(logFile(context), line)
        }
    }

    internal fun formatEntry(
        engine: String,
        event: String,
        errorName: String? = null,
        positionMs: Long = -1L,
        durationMs: Long = -1L,
        extension: String? = null,
        container: String? = null,
        codec: String? = null,
        timestampEpochMs: Long = System.currentTimeMillis()
    ): String {
        val ts = isoUtcFormatter.format(Instant.ofEpochMilli(timestampEpochMs))
        val safeEngine = when (engine.trim().uppercase(Locale.ROOT)) {
            "EXO" -> "EXO"
            "VLC" -> "VLC"
            else -> "UNK"
        }
        val normalizedEvent = event.trim().lowercase(Locale.ROOT)
        val safeEvent = if (normalizedEvent in allowedEventTypes) normalizedEvent else "event"

        val parts = mutableListOf(ts, safeEngine, safeEvent)
        sanitizeMetadataToken(errorName)?.let { parts.add("err=$it") }
        if (positionMs >= 0L) {
            parts.add("pos=${formatTimeBucket(positionMs)}")
        }
        if (durationMs > 0L) {
            parts.add("dur=${formatTimeBucket(durationMs)}")
        }
        sanitizeExtension(extension)?.let { parts.add("ext=$it") }
        sanitizeMetadataToken(container)?.let { parts.add("container=$it") }
        sanitizeMetadataToken(codec)?.let { parts.add("codec=$it") }

        return LocalCrashReporter.sanitizeText(parts.joinToString(" "))
            .replace('\n', ' ')
            .replace('\r', ' ')
    }

    /**
     * Rounds a timestamp into a coarse 5-second bucket (e.g. `00:35-00:40`) so logs
     * are useful for debugging without recording exact viewing markers.
     */
    internal fun formatTimeBucket(timeMs: Long): String {
        if (timeMs < 0L) return "unknown"
        val totalSeconds = timeMs / 1000L
        val startSec = (totalSeconds / BUCKET_SECONDS) * BUCKET_SECONDS
        val endSec = startSec + BUCKET_SECONDS
        return "${formatClockSeconds(startSec)}-${formatClockSeconds(endSec)}"
    }

    private fun formatClockSeconds(totalSeconds: Long): String {
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Extracts only the bare file extension (never a filename, path, query, or host).
     */
    fun extractSafeExtension(uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme == "http" || scheme == "https" || scheme == "rtsp" || scheme == "rtmp" ||
            scheme == "mms" || scheme == "mmsh"
        ) {
            val lastSeg = uri.lastPathSegment.orEmpty()
            val dotIdx = lastSeg.lastIndexOf('.')
            if (dotIdx in 1 until lastSeg.lastIndex) {
                val ext = lastSeg.substring(dotIdx + 1).lowercase(Locale.ROOT)
                if (knownExtensions.matches(ext)) return ext
            }
            return "stream"
        }
        val path = uri.lastPathSegment ?: uri.path ?: return null
        val dotIdx = path.lastIndexOf('.')
        if (dotIdx < 0 || dotIdx >= path.lastIndex) return null
        val ext = path.substring(dotIdx + 1).lowercase(Locale.ROOT)
        return ext.takeIf { knownExtensions.matches(it) }
    }

    internal fun sanitizeExtension(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().lowercase(Locale.ROOT).removePrefix(".")
        if (cleaned == "stream") return cleaned
        return cleaned.takeIf { knownExtensions.matches(it) }
    }

    internal fun sanitizeMetadataToken(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val redacted = LocalCrashReporter.sanitizeText(raw.trim())
        if (redacted.contains("[redacted]")) return null
        if (!mimeTypeRegex.matches(redacted) && driveOrPathLikeRegex.containsMatchIn(redacted)) return null
        val collapsed = redacted
            .replace(safeTokenRegex, "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(48)
        return collapsed.ifEmpty { null }
    }

    internal fun trimRingBuffer(
        existingLines: List<String>,
        newLine: String,
        maxLines: Int = MAX_LINES,
        maxBytes: Int = MAX_BYTES
    ): List<String> {
        val result = ArrayDeque<String>(existingLines.size + 1)
        existingLines.filter { it.isNotBlank() }.forEach { result.addLast(it) }
        if (newLine.isNotBlank()) {
            result.addLast(newLine.replace('\n', ' ').replace('\r', ' '))
        }
        while (result.size > maxLines) {
            result.removeFirst()
        }
        fun totalBytes(): Int = result.sumOf { it.toByteArray(Charsets.UTF_8).size + 1 }
        while (result.size > 1 && totalBytes() > maxBytes) {
            result.removeFirst()
        }
        if (result.size == 1 && totalBytes() > maxBytes) {
            val single = result.removeFirst()
            val bytes = single.toByteArray(Charsets.UTF_8)
            val clipped = if (bytes.size > maxBytes - 1) {
                String(bytes, 0, (maxBytes - 1).coerceAtLeast(0), Charsets.UTF_8)
            } else {
                single
            }
            if (clipped.isNotBlank()) result.addLast(clipped)
        }
        return result.toList()
    }

    internal fun appendLineToFile(
        file: File,
        line: String,
        maxLines: Int = MAX_LINES,
        maxBytes: Int = MAX_BYTES
    ) {
        synchronized(fileLock) {
            val existing = if (file.exists() && file.length() > 0L) {
                runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val updated = trimRingBuffer(existing, line, maxLines = maxLines, maxBytes = maxBytes)
            val payload = if (updated.isEmpty()) "" else updated.joinToString("\n", postfix = "\n")
            file.parentFile?.mkdirs()
            file.writeText(payload, Charsets.UTF_8)
        }
    }

    fun readLog(context: Context): String? = readLogFromFile(logFile(context))

    internal fun readLogFromFile(file: File): String? {
        synchronized(fileLock) {
            if (!file.exists() || file.length() <= 0L) return null
            return runCatching {
                val text = file.readText(Charsets.UTF_8).trim()
                text.ifEmpty { null }
            }.getOrNull()
        }
    }

    fun clear(context: Context) {
        clearFile(logFile(context))
    }

    internal fun clearFile(file: File) {
        synchronized(fileLock) {
            runCatching {
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    private fun logFile(context: Context): File =
        File(context.applicationContext.filesDir, LOG_FILE_NAME)
}

package com.pulse.player.security

import android.content.Context
import com.pulse.player.BuildConfig
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Privacy-safe, strictly local uncaught-exception crash note writer.
 *
 * Writes at most one small crash note ([CRASH_FILE_NAME]) into app-private internal storage
 * containing only app version, UTC timestamp, exception class names, and stack frames.
 * Never records media file names, storage paths, URLs, or personal user data, and never
 * transmits anything over the network.
 */
object LocalCrashReporter {

    private const val CRASH_FILE_NAME = "pulse_last_crash.txt"
    private const val MAX_STACK_FRAMES_PER_CAUSE = 32
    private const val MAX_CAUSE_DEPTH = 4
    private const val MAX_REPORT_BYTES = 8 * 1024

    private val isoUtcFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

    private val uriOrPathRegex = Regex(
        """(?i)(?:content|file|https?|rtsp|rtmp|mms)://\S+|(?:/[A-Za-z0-9._@%+-]+){2,}|[A-Za-z]:\\[^\s]+"""
    )
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val report = formatSanitizedCrashNote(
                        throwable = throwable,
                        versionName = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        timestampEpochMs = System.currentTimeMillis()
                    )
                    writeCrashNote(appContext, report)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    /**
     * Formats a privacy-safe crash note containing only app version, UTC time,
     * exception class names, and sanitized stack trace frames (no exception messages
     * that might embed file names, URIs, or user input).
     */
    fun formatSanitizedCrashNote(
        throwable: Throwable,
        versionName: String,
        versionCode: Int,
        timestampEpochMs: Long
    ): String {
        val sb = StringBuilder(1024)
        val formattedTime = isoUtcFormatter.format(Instant.ofEpochMilli(timestampEpochMs))
        sb.append("Pulse Crash Note\n")
        sb.append("Version: ").append(versionName).append(" (").append(versionCode).append(")\n")
        sb.append("Time (UTC): ").append(formattedTime).append('\n')
        sb.append("Exception: ").append(throwable.javaClass.name).append('\n')
        sb.append('\n')

        var current: Throwable? = throwable
        var depth = 0
        val visited = HashSet<Throwable>()
        while (current != null && depth < MAX_CAUSE_DEPTH && visited.add(current)) {
            if (depth > 0) {
                sb.append("Caused by: ").append(current.javaClass.name).append('\n')
            } else {
                sb.append("Stack trace:\n")
            }
            val frames = current.stackTrace
            val count = minOf(frames.size, MAX_STACK_FRAMES_PER_CAUSE)
            for (i in 0 until count) {
                val frame = frames[i]
                val fileName = frame.fileName?.let { sanitizeToken(it) } ?: "Unknown"
                val lineStr = if (frame.lineNumber >= 0) ":${frame.lineNumber}" else ""
                sb.append("  at ")
                    .append(sanitizeToken(frame.className))
                    .append('.')
                    .append(sanitizeToken(frame.methodName))
                    .append('(')
                    .append(fileName)
                    .append(lineStr)
                    .append(")\n")
            }
            if (frames.size > count) {
                sb.append("  ... ").append(frames.size - count).append(" more\n")
            }
            current = current.cause
            depth++
        }

        val sanitized = sanitizeText(sb.toString())
        val bytes = sanitized.toByteArray(Charsets.UTF_8)
        return if (bytes.size <= MAX_REPORT_BYTES) {
            sanitized
        } else {
            String(bytes, 0, MAX_REPORT_BYTES, Charsets.UTF_8)
        }
    }

    internal fun sanitizeText(raw: String): String {
        return raw
            .replace(uriOrPathRegex, "[redacted]")
            .replace(emailRegex, "[redacted]")
    }

    private fun sanitizeToken(token: String): String {
        return sanitizeText(token).replace('\n', ' ').replace('\r', ' ')
    }

    internal fun writeCrashNote(context: Context, note: String) {
        val file = crashFile(context)
        val bounded = note.toByteArray(Charsets.UTF_8).let { bytes ->
            if (bytes.size <= MAX_REPORT_BYTES) bytes else bytes.copyOf(MAX_REPORT_BYTES)
        }
        file.writeBytes(bounded)
    }

    fun hasCrashNote(context: Context): Boolean {
        val file = crashFile(context)
        return file.exists() && file.length() > 0L
    }

    fun readCrashNote(context: Context): String? {
        val file = crashFile(context)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bytes = file.readBytes()
            val clipped = if (bytes.size <= MAX_REPORT_BYTES) bytes else bytes.copyOf(MAX_REPORT_BYTES)
            String(clipped, Charsets.UTF_8).trim().ifEmpty { null }
        }.getOrNull()
    }

    fun clearCrashNote(context: Context) {
        runCatching {
            val file = crashFile(context)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun crashFile(context: Context): File = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
}

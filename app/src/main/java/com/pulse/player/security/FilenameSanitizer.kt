package com.pulse.player.security

/**
 * Shared sanitizer for all user-entered file, playlist, and network stream names.
 *
 * Strips path separators (`/`, `\`) and ISO control characters, trims whitespace,
 * enforces a safe maximum length, and rejects empty names as well as `.` and `..`.
 */
object FilenameSanitizer {

    const val MAX_NAME_LENGTH: Int = 120

    /**
     * Returns a safe, sanitized display/file name, or `null` if the resulting name is
     * empty or a reserved path segment (`.` or `..`).
     */
    fun sanitize(raw: String?, maxLength: Int = MAX_NAME_LENGTH): String? {
        if (raw.isNullOrEmpty()) return null
        val safeMax = maxLength.coerceAtLeast(1)

        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                if (ch == '/' || ch == '\\' || Character.isISOControl(ch)) {
                    continue
                }
                append(ch)
            }
        }
            .trim()
            .take(safeMax)
            .trim()

        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return null
        }
        return cleaned
    }

    fun sanitizeOrFallback(
        raw: String?,
        fallback: String,
        maxLength: Int = MAX_NAME_LENGTH
    ): String {
        return sanitize(raw, maxLength)
            ?: sanitize(fallback, maxLength)
            ?: "Untitled"
    }
}

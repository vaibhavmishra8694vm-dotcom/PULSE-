package com.pulse.player.security

import com.pulse.player.domain.model.StreamFormatHint
import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.model.StreamUrlValidationResult
import java.net.URI
import java.util.Locale

/**
 * Centralized, strict URL validator and normalizer for user-entered network streams.
 *
 * Security invariants:
 * - Only allows explicit streaming schemes: http, https, rtsp, rtmp, rtmps, mms, mmsh.
 * - Rejects file://, content://, intent://, javascript:, data:, and any other scheme.
 * - Enforces a maximum URL length of [MAX_URL_LENGTH] characters.
 * - Rejects empty hosts, invalid ports, whitespace, and control characters.
 * - Detects embedded credentials (user:pass@host) and blocks them unless explicitly confirmed.
 * - Enforces the user's "Allow insecure (http) streams" preference (default off) before any
 *   cleartext HTTP URL can reach a playback engine.
 */
object UrlValidator {

    const val MAX_URL_LENGTH: Int = 2048

    private val BLOCKED_NON_NETWORK_SCHEMES = setOf(
        "file",
        "content",
        "intent",
        "javascript",
        "data",
        "about",
        "tel",
        "mailto",
        "sms",
        "android-app"
    )

    fun validate(
        rawInput: String,
        allowInsecureHttp: Boolean = false,
        allowEmbeddedCredentials: Boolean = false
    ): StreamUrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMPTY)
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.TOO_LONG)
        }
        if (trimmed.any { it.isWhitespace() }) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.CONTAINS_WHITESPACE)
        }
        if (trimmed.any { Character.isISOControl(it) }) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL)
        }

        val schemeSepIdx = trimmed.indexOf("://")
        if (schemeSepIdx <= 0) {
            val colonIdx = trimmed.indexOf(':')
            if (colonIdx > 0) {
                val maybeScheme = trimmed.substring(0, colonIdx).lowercase(Locale.ROOT)
                if (maybeScheme in BLOCKED_NON_NETWORK_SCHEMES ||
                    maybeScheme.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }
                ) {
                    return StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME)
                }
            }
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_SCHEME)
        }

        val rawScheme = trimmed.substring(0, schemeSepIdx).lowercase(Locale.ROOT)
        if (rawScheme in BLOCKED_NON_NETWORK_SCHEMES) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME)
        }
        val streamScheme = StreamScheme.fromScheme(rawScheme)
            ?: return StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME)

        val parsedUri = runCatching { URI(trimmed) }.getOrNull()
            ?: return StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL)

        val host = parsedUri.host?.trim()
        if (host.isNullOrEmpty() || host.startsWith(".") || host.endsWith(".")) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_HOST)
        }

        val port = parsedUri.port
        if (port != -1 && port !in 1..65535) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL)
        }

        val hasCredentials = !parsedUri.rawUserInfo.isNullOrEmpty() ||
            (parsedUri.rawAuthority?.contains('@') == true)
        if (hasCredentials && !allowEmbeddedCredentials) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMBEDDED_CREDENTIALS)
        }

        if (streamScheme.isInsecureHttp && !allowInsecureHttp) {
            return StreamUrlValidationResult.Invalid(StreamUrlValidationError.INSECURE_HTTP_BLOCKED)
        }

        val normalizedUrl = normalizeSchemeAndHost(trimmed, rawScheme, host)
        val pathLower = (parsedUri.path ?: "").lowercase(Locale.ROOT)
        val formatHint = when {
            pathLower.endsWith(".m3u8") || pathLower.contains(".m3u8") -> StreamFormatHint.HLS
            pathLower.endsWith(".mpd") || pathLower.contains(".mpd") -> StreamFormatHint.DASH
            else -> StreamFormatHint.DIRECT
        }

        val suggestedTitle = deriveStreamTitleFromUri(parsedUri, host.lowercase(Locale.ROOT))

        return StreamUrlValidationResult.Valid(
            normalizedUrl = normalizedUrl,
            scheme = streamScheme,
            formatHint = formatHint,
            isInsecureHttp = streamScheme.isInsecureHttp,
            suggestedTitle = suggestedTitle,
            hasEmbeddedCredentials = hasCredentials
        )
    }

    /**
     * Returns true when [uriString] uses an allowed remote streaming scheme.
     */
    fun isRemoteScheme(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val trimmed = uriString.trim()
        val sep = trimmed.indexOf("://")
        if (sep <= 0) return false
        val scheme = trimmed.substring(0, sep).lowercase(Locale.ROOT)
        return StreamScheme.fromScheme(scheme) != null
    }

    /**
     * Returns true only when [uriString] is a local content:// or file:// URI (or bare local path)
     * and never a remote network URL.
     */
    fun isLocalMediaUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val trimmed = uriString.trim()
        val sep = trimmed.indexOf("://")
        if (sep <= 0) {
            return trimmed.startsWith("/")
        }
        val scheme = trimmed.substring(0, sep).lowercase(Locale.ROOT)
        return scheme == "content" || scheme == "file"
    }

    /**
     * Returns true when a URL is valid for playback by an engine given whether remote streams
     * and insecure HTTP are allowed for this playback request.
     */
    fun canEngineOpenUri(
        uriString: String?,
        allowNetworkStream: Boolean,
        allowInsecureHttp: Boolean
    ): Boolean {
        if (uriString.isNullOrBlank()) return false
        if (isLocalMediaUri(uriString)) return true
        if (!allowNetworkStream) return false
        val result = validate(
            rawInput = uriString,
            allowInsecureHttp = allowInsecureHttp,
            allowEmbeddedCredentials = true
        )
        return result is StreamUrlValidationResult.Valid
    }

    private fun normalizeSchemeAndHost(
        trimmed: String,
        lowerScheme: String,
        host: String
    ): String {
        val afterSchemeIdx = trimmed.indexOf("://") + 3
        val authorityEnd = trimmed.indexOfAny(charArrayOf('/', '?', '#'), startIndex = afterSchemeIdx)
            .let { if (it < 0) trimmed.length else it }
        val rawAuthority = trimmed.substring(afterSchemeIdx, authorityEnd)
        val remainder = trimmed.substring(authorityEnd)

        val atIdx = rawAuthority.lastIndexOf('@')
        val userInfoPrefix = if (atIdx >= 0) rawAuthority.substring(0, atIdx + 1) else ""
        val hostPort = if (atIdx >= 0) rawAuthority.substring(atIdx + 1) else rawAuthority
        val normalizedHostPort = hostPort.replaceFirst(host, host.lowercase(Locale.ROOT), ignoreCase = true)

        return "$lowerScheme://$userInfoPrefix$normalizedHostPort$remainder"
    }

    private fun deriveStreamTitleFromUri(uri: URI, host: String): String {
        val lastSegment = uri.path
            ?.trim('/')
            ?.substringAfterLast('/')
            ?.trim()
            .orEmpty()
        if (lastSegment.isNotBlank()) {
            val stripped = lastSegment.substringBeforeLast('.').ifBlank { lastSegment }
            if (
                stripped.isNotBlank() &&
                !stripped.equals("index", ignoreCase = true) &&
                !stripped.equals("playlist", ignoreCase = true) &&
                !stripped.equals("master", ignoreCase = true)
            ) {
                return FilenameSanitizer.sanitize(stripped) ?: host
            }
        }
        return FilenameSanitizer.sanitize(host) ?: host
    }
}

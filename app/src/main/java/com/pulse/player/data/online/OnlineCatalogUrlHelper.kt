package com.pulse.player.data.online

import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.security.UrlValidator
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Shared HTTPS URL validation and encoding helpers for online catalog clients.
 * Always delegates URL checks to [UrlValidator] with cleartext HTTP and embedded
 * credentials disallowed.
 */
internal object OnlineCatalogUrlHelper {

    /**
     * Validates a candidate online stream or media URL via [UrlValidator].
     * Returns the normalized HTTPS URL, or null if invalid, non-HTTPS, or unsafe.
     */
    fun validateHttpsUrl(rawUrl: String?): String? {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isEmpty()) return null
        val result = UrlValidator.validate(
            rawInput = candidate,
            allowInsecureHttp = false,
            allowEmbeddedCredentials = false
        )
        return if (result is StreamUrlValidationResult.Valid && result.scheme == StreamScheme.HTTPS) {
            result.normalizedUrl
        } else {
            null
        }
    }

    /**
     * Strictly validates a user-configured online catalog Base URL (e.g., JioSaavn wrapper host).
     * Enforces HTTPS-only, rejects embedded credentials, query/fragment components, and
     * blocks loopback/private/link-local hosts. Normalizes trailing slashes and strips a
     * trailing `/api` segment so endpoint builders never produce `/api/api/...`.
     */
    fun validateCatalogBaseUrl(rawUrl: String?): String? {
        val validated = validateHttpsUrl(rawUrl) ?: return null
        val uri = runCatching { URI(validated) }.getOrNull() ?: return null
        if (!uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) {
            return null
        }
        val host = uri.host?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (host.isEmpty() || isBlockedPrivateOrLoopbackHost(host)) {
            return null
        }
        var normalized = validated.trimEnd('/')
        val lowerPath = (uri.path ?: "").trimEnd('/').lowercase(Locale.ROOT)
        if (lowerPath == "/api" || lowerPath.endsWith("/api")) {
            normalized = normalized.dropLast(4).trimEnd('/')
        }
        return normalized
    }

    /**
     * Returns true if [host] targets loopback, link-local, metadata, or RFC1918 private networks.
     */
    fun isBlockedPrivateOrLoopbackHost(host: String): Boolean {
        val cleaned = host.trim().trim('[', ']').lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return true
        if (cleaned == "localhost" ||
            cleaned.endsWith(".localhost") ||
            cleaned.endsWith(".local") ||
            cleaned == "0.0.0.0" ||
            cleaned == "::" ||
            cleaned == "::1" ||
            cleaned == "0:0:0:0:0:0:0:1"
        ) {
            return true
        }
        // IPv6 private / link-local ranges (fc00::/7, fe80::/10)
        if (cleaned.contains(':')) {
            val firstGroup = cleaned.substringBefore(':').padStart(4, '0')
            if (firstGroup.startsWith("fc") ||
                firstGroup.startsWith("fd") ||
                firstGroup.startsWith("fe8") ||
                firstGroup.startsWith("fe9") ||
                firstGroup.startsWith("fea") ||
                firstGroup.startsWith("feb")
            ) {
                return true
            }
            if (cleaned.startsWith("::ffff:")) {
                val mappedV4 = cleaned.removePrefix("::ffff:")
                return isBlockedIpv4(mappedV4)
            }
            return false
        }
        if (isBlockedIpv4(cleaned)) return true
        // Require a real dotted hostname for remote HTTPS API hosts (no bare single-label intranet hosts)
        if (!cleaned.contains('.')) return true
        return false
    }

    private fun isBlockedIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 0 -> true
            a == 10 -> true
            a == 127 -> true
            a == 169 && b == 254 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            a == 100 && b in 64..127 -> true // CGNAT
            else -> false
        }
    }

    fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    fun encodePathSegment(segment: String): String =
        URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

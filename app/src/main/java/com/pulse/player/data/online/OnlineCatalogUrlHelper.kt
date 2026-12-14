package com.pulse.player.data.online

import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.security.UrlValidator
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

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

    fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    fun encodePathSegment(segment: String): String =
        URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

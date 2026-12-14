package com.pulse.player

import com.pulse.player.domain.model.StreamFormatHint
import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.security.UrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun `validate blocks insecure http by default and allows it when explicitly enabled`() {
        val blocked = UrlValidator.validate(
            rawInput = "http://streams.example.com/live/channel.m3u8",
            allowInsecureHttp = false
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.INSECURE_HTTP_BLOCKED),
            blocked
        )

        val allowed = UrlValidator.validate(
            rawInput = "http://streams.example.com/live/channel.m3u8",
            allowInsecureHttp = true
        )
        assertTrue(allowed is StreamUrlValidationResult.Valid)
        allowed as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.HTTP, allowed.scheme)
        assertEquals(StreamFormatHint.HLS, allowed.formatHint)
        assertTrue(allowed.isInsecureHttp)
        assertFalse(allowed.hasEmbeddedCredentials)
        assertEquals("channel", allowed.suggestedTitle)
    }

    @Test
    fun `validate blocks embedded credentials by default and respects opt-in flag`() {
        val blocked = UrlValidator.validate(
            rawInput = "https://alice:secret@cdn.example.com/live/feed.m3u8",
            allowInsecureHttp = false,
            allowEmbeddedCredentials = false
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMBEDDED_CREDENTIALS),
            blocked
        )

        val allowed = UrlValidator.validate(
            rawInput = "HTTPS://alice:secret@CDN.EXAMPLE.COM/live/feed.m3u8",
            allowInsecureHttp = false,
            allowEmbeddedCredentials = true
        )
        assertTrue(allowed is StreamUrlValidationResult.Valid)
        allowed as StreamUrlValidationResult.Valid
        assertTrue(allowed.hasEmbeddedCredentials)
        assertEquals("https://alice:secret@cdn.example.com/live/feed.m3u8", allowed.normalizedUrl)

        // Even with embedded credentials allowed, cleartext HTTP still requires allowInsecureHttp = true
        val httpCredsBlocked = UrlValidator.validate(
            rawInput = "http://alice:secret@cdn.example.com/live/feed.m3u8",
            allowInsecureHttp = false,
            allowEmbeddedCredentials = true
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.INSECURE_HTTP_BLOCKED),
            httpCredsBlocked
        )
    }

    @Test
    fun `validate normalizes scheme and host preserves path case and derives sensible title`() {
        val result = UrlValidator.validate("  HTTPS://Media.Example.ORG:8443/Live/Master.MPD?Token=AbC  ")
        assertTrue(result is StreamUrlValidationResult.Valid)
        result as StreamUrlValidationResult.Valid
        assertEquals("https://media.example.org:8443/Live/Master.MPD?Token=AbC", result.normalizedUrl)
        assertEquals(StreamScheme.HTTPS, result.scheme)
        assertEquals(StreamFormatHint.DASH, result.formatHint)
        // Generic names like master/index/playlist fall back to host
        assertEquals("media.example.org", result.suggestedTitle)

        val indexResult = UrlValidator.validate("https://radio.example.net/stream/index.m3u8")
        assertTrue(indexResult is StreamUrlValidationResult.Valid)
        assertEquals("radio.example.net", (indexResult as StreamUrlValidationResult.Valid).suggestedTitle)
    }

    @Test
    fun `validate enforces max length control chars whitespace host port and scheme rules`() {
        val base = "https://cdn.example.com/"
        val exactMaxUrl = base + "a".repeat(UrlValidator.MAX_URL_LENGTH - base.length)
        assertEquals(UrlValidator.MAX_URL_LENGTH, exactMaxUrl.length)
        assertTrue(UrlValidator.validate(exactMaxUrl) is StreamUrlValidationResult.Valid)

        val tooLongUrl = exactMaxUrl + "b"
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.TOO_LONG),
            UrlValidator.validate(tooLongUrl)
        )

        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMPTY),
            UrlValidator.validate("   ")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.CONTAINS_WHITESPACE),
            UrlValidator.validate("https://example.com/my stream.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL),
            UrlValidator.validate("https://example.com/live\u0007.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_SCHEME),
            UrlValidator.validate("cdn.example.com/live.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_HOST),
            UrlValidator.validate("https://.example.com/live.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_HOST),
            UrlValidator.validate("https://example.com./live.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL),
            UrlValidator.validate("https://example.com:0/live.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL),
            UrlValidator.validate("https://example.com:70000/live.m3u8")
        )

        val blockedSchemes = listOf(
            "file:///sdcard/video.mp4",
            "content://media/external/video/media/1",
            "intent://scan/#Intent;end",
            "javascript:alert(1)",
            "data:text/plain;base64,SGVsbG8=",
            "about:blank",
            "tel:+123456789",
            "mailto:test@example.com",
            "sms:+123456789",
            "android-app://com.example.app",
            "ftp://files.example.com/clip.mp4"
        )
        for (url in blockedSchemes) {
            assertEquals(
                "Expected UNSUPPORTED_SCHEME for $url",
                StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
                UrlValidator.validate(url, allowInsecureHttp = true, allowEmbeddedCredentials = true)
            )
        }
    }

    @Test
    fun `uri helpers classify local vs remote URIs and gate engine opening accurately`() {
        assertTrue(UrlValidator.isRemoteScheme("https://example.com/a.m3u8"))
        assertTrue(UrlValidator.isRemoteScheme("RTSP://10.0.0.5:554/stream"))
        assertTrue(UrlValidator.isRemoteScheme("rtmp://live.example.com/app"))
        assertFalse(UrlValidator.isRemoteScheme("content://media/external/video/media/1"))
        assertFalse(UrlValidator.isRemoteScheme("/storage/emulated/0/Movies/a.mp4"))
        assertFalse(UrlValidator.isRemoteScheme(null))

        assertTrue(UrlValidator.isLocalMediaUri("content://media/external/video/media/1"))
        assertTrue(UrlValidator.isLocalMediaUri("file:///storage/emulated/0/Movies/a.mp4"))
        assertTrue(UrlValidator.isLocalMediaUri("/storage/emulated/0/Movies/a.mp4"))
        assertFalse(UrlValidator.isLocalMediaUri("https://example.com/a.mp4"))
        assertFalse(UrlValidator.isLocalMediaUri("   "))

        // Local URIs are always allowed even when network streams are disabled
        assertTrue(
            UrlValidator.canEngineOpenUri(
                uriString = "content://media/external/video/media/1",
                allowNetworkStream = false,
                allowInsecureHttp = false
            )
        )
        // Remote HTTPS requires allowNetworkStream = true
        assertFalse(
            UrlValidator.canEngineOpenUri(
                uriString = "https://cdn.example.com/live.m3u8",
                allowNetworkStream = false,
                allowInsecureHttp = false
            )
        )
        assertTrue(
            UrlValidator.canEngineOpenUri(
                uriString = "https://cdn.example.com/live.m3u8",
                allowNetworkStream = true,
                allowInsecureHttp = false
            )
        )
        // Remote HTTP requires both allowNetworkStream = true and allowInsecureHttp = true
        assertFalse(
            UrlValidator.canEngineOpenUri(
                uriString = "http://cdn.example.com/live.m3u8",
                allowNetworkStream = true,
                allowInsecureHttp = false
            )
        )
        assertTrue(
            UrlValidator.canEngineOpenUri(
                uriString = "http://cdn.example.com/live.m3u8",
                allowNetworkStream = true,
                allowInsecureHttp = true
            )
        )
        // Unsafe non-media schemes are always blocked
        assertFalse(
            UrlValidator.canEngineOpenUri(
                uriString = "javascript:alert(1)",
                allowNetworkStream = true,
                allowInsecureHttp = true
            )
        )
    }
}

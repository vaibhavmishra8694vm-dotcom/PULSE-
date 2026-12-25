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
    fun `validate blocks all five insecure schemes by default and allows them when explicitly enabled`() {
        val insecureUrls = listOf(
            "http://streams.example.com/live/channel.m3u8" to StreamScheme.HTTP,
            "rtsp://cam.example.com:554/stream1" to StreamScheme.RTSP,
            "rtmp://live.example.com/app/key" to StreamScheme.RTMP,
            "mms://radio.example.com/video" to StreamScheme.MMS,
            "mmsh://radio.example.com/video" to StreamScheme.MMSH
        )

        for ((url, expectedScheme) in insecureUrls) {
            val blocked = UrlValidator.validate(rawInput = url, allowInsecureStreams = false)
            assertEquals(
                "Expected INSECURE_STREAM_BLOCKED for $url",
                StreamUrlValidationResult.Invalid(StreamUrlValidationError.INSECURE_STREAM_BLOCKED),
                blocked
            )

            val allowed = UrlValidator.validate(rawInput = url, allowInsecureStreams = true)
            assertTrue("Expected Valid for $url when enabled", allowed is StreamUrlValidationResult.Valid)
            allowed as StreamUrlValidationResult.Valid
            assertEquals(expectedScheme, allowed.scheme)
            assertTrue(allowed.isInsecure)
            assertTrue(allowed.scheme.prefersVlc)
        }
    }

    @Test
    fun `validate allows rtmps by default as encrypted and VLC-preferred`() {
        val result = UrlValidator.validate(
            rawInput = "rtmps://live.example.com/app/stream",
            allowInsecureStreams = false
        )
        assertTrue(result is StreamUrlValidationResult.Valid)
        result as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.RTMPS, result.scheme)
        assertFalse(result.isInsecure)
        assertTrue(result.scheme.prefersVlc)
    }

    @Test
    fun `validate blocks embedded credentials by default and respects opt-in flag`() {
        val blocked = UrlValidator.validate(
            rawInput = "https://alice:secret@cdn.example.com/live/feed.m3u8",
            allowInsecureStreams = false,
            allowEmbeddedCredentials = false
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMBEDDED_CREDENTIALS),
            blocked
        )

        val allowed = UrlValidator.validate(
            rawInput = "HTTPS://alice:secret@CDN.EXAMPLE.COM/live/feed.m3u8",
            allowInsecureStreams = false,
            allowEmbeddedCredentials = true
        )
        assertTrue(allowed is StreamUrlValidationResult.Valid)
        allowed as StreamUrlValidationResult.Valid
        assertTrue(allowed.hasEmbeddedCredentials)
        assertEquals("https://alice:secret@cdn.example.com/live/feed.m3u8", allowed.normalizedUrl)

        // Even with embedded credentials allowed, insecure schemes still require allowInsecureStreams = true
        val httpCredsBlocked = UrlValidator.validate(
            rawInput = "http://alice:secret@cdn.example.com/live/feed.m3u8",
            allowInsecureStreams = false,
            allowEmbeddedCredentials = true
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.INSECURE_STREAM_BLOCKED),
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
        assertFalse(result.isInsecure)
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
                UrlValidator.validate(url, allowInsecureStreams = true, allowEmbeddedCredentials = true)
            )
        }
    }

    @Test
    fun `canExoOpenUri allows only local media and remote https URLs`() {
        assertTrue(UrlValidator.canExoOpenUri("content://media/external/video/media/1", allowNetworkStream = false))
        assertTrue(UrlValidator.canExoOpenUri("file:///storage/emulated/0/Movies/a.mp4", allowNetworkStream = false))
        assertTrue(UrlValidator.canExoOpenUri("https://cdn.example.com/live.m3u8", allowNetworkStream = true))
        assertFalse(UrlValidator.canExoOpenUri("https://cdn.example.com/live.m3u8", allowNetworkStream = false))

        val rejectedInExo = listOf(
            "http://cdn.example.com/live.m3u8",
            "rtsp://cam.example.com:554/stream",
            "rtmp://live.example.com/app/key",
            "rtmps://live.example.com/app/key",
            "mms://radio.example.com/video",
            "mmsh://radio.example.com/video",
            "javascript:alert(1)"
        )
        for (url in rejectedInExo) {
            assertFalse("Expected ExoPlayer gate to reject $url", UrlValidator.canExoOpenUri(url, allowNetworkStream = true))
        }
    }

    @Test
    fun `uri helpers classify local vs remote URIs and gate VLC engine opening accurately`() {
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

        assertTrue(UrlValidator.canEngineOpenUri("content://media/external/video/media/1", allowNetworkStream = false, allowInsecureStreams = false))
        assertFalse(UrlValidator.canEngineOpenUri("https://cdn.example.com/live.m3u8", allowNetworkStream = false, allowInsecureStreams = false))
        assertTrue(UrlValidator.canEngineOpenUri("https://cdn.example.com/live.m3u8", allowNetworkStream = true, allowInsecureStreams = false))
        assertTrue(UrlValidator.canEngineOpenUri("rtmps://cdn.example.com/app/live", allowNetworkStream = true, allowInsecureStreams = false))

        assertFalse(UrlValidator.canEngineOpenUri("http://cdn.example.com/live.m3u8", allowNetworkStream = true, allowInsecureStreams = false))
        assertTrue(UrlValidator.canEngineOpenUri("http://cdn.example.com/live.m3u8", allowNetworkStream = true, allowInsecureStreams = true))
        assertFalse(UrlValidator.canEngineOpenUri("rtsp://cdn.example.com:554/live", allowNetworkStream = true, allowInsecureStreams = false))
        assertTrue(UrlValidator.canEngineOpenUri("rtsp://cdn.example.com:554/live", allowNetworkStream = true, allowInsecureStreams = true))
        assertFalse(UrlValidator.canEngineOpenUri("javascript:alert(1)", allowNetworkStream = true, allowInsecureStreams = true))
    }
}

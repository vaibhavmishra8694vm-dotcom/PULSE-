package com.pulse.player

import com.pulse.player.ui.videos.player.engine.EngineFallbackReason
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VLC_PREFERRED_EXTENSIONS
import com.pulse.player.ui.videos.player.engine.VideoEngineFactory
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import com.pulse.player.ui.videos.player.engine.classifyExoPlaybackError
import com.pulse.player.ui.videos.player.engine.decideFallbackEngine
import com.pulse.player.ui.videos.player.engine.extractVideoExtension
import com.pulse.player.ui.videos.player.engine.resolveInitialEngineForVideo
import com.pulse.player.ui.videos.player.engine.resolveVideoEngineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEngineFallbackTest {

    @Test
    fun `explicit engine preferences honor user selection and safely fall back only if VLC missing`() {
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.EXO, isVlcAvailable = true))
        assertEquals(EngineType.VLC, resolveVideoEngineType(VideoEnginePreference.VLC, isVlcAvailable = true))
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.VLC, isVlcAvailable = false))

        // All non-HTTPS remote streams MUST route to VLC when VLC is available, even under EXO preference
        listOf(
            "http://live.example.com/stream.m3u8",
            "rtsp://cam.example.com:554/feed",
            "rtmp://live.example.com/stream",
            "rtmps://live.example.com/stream",
            "mms://radio.example.com/feed",
            "mmsh://radio.example.com/feed"
        ).forEach { nonHttpsUrl ->
            assertEquals(
                "Expected VLC for non-HTTPS stream $nonHttpsUrl even with EXO preference",
                EngineType.VLC,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.EXO,
                    fileExtension = "mp4",
                    rememberedEngine = EngineType.EXO,
                    isVlcAvailable = true,
                    streamUrl = nonHttpsUrl
                )
            )
            assertEquals(
                "Expected VLC for non-HTTPS stream $nonHttpsUrl under AUTO preference",
                EngineType.VLC,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = "mp4",
                    rememberedEngine = EngineType.EXO,
                    isVlcAvailable = true,
                    streamUrl = nonHttpsUrl
                )
            )
        }

        // EXO preference still honors local files and https:// streams
        assertEquals(
            EngineType.EXO,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.EXO,
                fileExtension = "avi",
                rememberedEngine = EngineType.VLC,
                isVlcAvailable = true,
                streamUrl = "https://cdn.example.com/live.m3u8"
            )
        )

        // VLC preference uses VLC when available and EXO when unavailable
        assertEquals(
            EngineType.VLC,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.VLC,
                fileExtension = "mp4",
                rememberedEngine = EngineType.EXO,
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.EXO,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.VLC,
                fileExtension = "mkv",
                rememberedEngine = EngineType.VLC,
                isVlcAvailable = false
            )
        )
    }

    @Test
    fun `auto mode routes legacy extensions to VLC and modern containers to ExoPlayer`() {
        for (ext in VLC_PREFERRED_EXTENSIONS) {
            assertEquals(
                "Expected VLC for .$ext in AUTO mode",
                EngineType.VLC,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = ext,
                    isVlcAvailable = true
                )
            )
            assertEquals(
                "Expected EXO fallback when VLC unavailable for .$ext",
                EngineType.EXO,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = ext,
                    isVlcAvailable = false
                )
            )
        }

        listOf("mp4", "mkv", "webm", "mov", "m4v").forEach { modernExt ->
            assertEquals(
                "Expected EXO for .$modernExt in AUTO mode",
                EngineType.EXO,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = modernExt,
                    isVlcAvailable = true
                )
            )
        }
    }

    @Test
    fun `auto mode respects remembered working engine unless VLC is unavailable`() {
        assertEquals(
            EngineType.VLC,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.AUTO,
                fileExtension = "mp4",
                rememberedEngine = EngineType.VLC,
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.EXO,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.AUTO,
                fileExtension = "mp4",
                rememberedEngine = EngineType.VLC,
                isVlcAvailable = false
            )
        )
        assertEquals(
            EngineType.EXO,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.AUTO,
                fileExtension = "avi",
                rememberedEngine = EngineType.EXO,
                isVlcAvailable = true
            )
        )
    }

    @Test
    fun `extractVideoExtension parses displayName filePath and contentUri safely`() {
        assertEquals("mkv", extractVideoExtension("Movie.MKV"))
        assertEquals("avi", extractVideoExtension(displayName = "NoExtension", filePath = "/Movies/clip.avi"))
        assertEquals("m3u8", extractVideoExtension(displayName = null, filePath = null, contentUri = "https://cdn.example.com/live.m3u8?token=1#frag"))
        assertNull(extractVideoExtension(displayName = ".hidden", filePath = "/Movies/noext", contentUri = "content://media/external/video/media/42"))

        assertEquals(
            EngineType.VLC,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "classic_clip.WMV",
                filePath = null,
                contentUri = "content://media/external/video/media/9",
                isVlcAvailable = true
            )
        )
    }

    @Test
    fun `classifyExoPlaybackError maps error codes and causes to expected fallback reasons`() {
        val fileNotFoundByCode = classifyExoPlaybackError(errorCode = 2005)
        assertEquals(EngineFallbackReason.FILE_NOT_FOUND, fileNotFoundByCode)
        assertFalse(fileNotFoundByCode.allowsFallback)

        val fileNotFoundByCause = classifyExoPlaybackError(
            errorCode = 2000,
            causeClassName = "java.io.FileNotFoundException"
        )
        assertEquals(EngineFallbackReason.FILE_NOT_FOUND, fileNotFoundByCause)

        listOf(3001, 3004, 4001, 4005, 5001, 5002).forEach { code ->
            val reason = classifyExoPlaybackError(errorCode = code)
            assertEquals("Code $code should map to unsupported container/codec", EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC, reason)
            assertTrue(reason.allowsFallback)
        }

        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(errorCode = 1000, causeClassName = "UnrecognizedInputFormatException")
        )
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(errorCode = 1000, message = "MediaCodec init failed")
        )
        assertEquals(
            EngineFallbackReason.NETWORK_STREAM_ERROR,
            classifyExoPlaybackError(errorCode = 2001, message = "Socket timeout", isNetworkStream = true)
        )
        assertEquals(
            EngineFallbackReason.OTHER_ERROR,
            classifyExoPlaybackError(errorCode = 2001, message = "Unknown IO error", isNetworkStream = false)
        )
    }

    @Test
    fun `decideFallbackEngine enforces auto-only EXO-to-VLC single-hop fallback rules`() {
        val fallbackReasons = listOf(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            EngineFallbackReason.UNSUPPORTED_VIDEO_TRACK,
            EngineFallbackReason.UNSUPPORTED_AUDIO_TRACK,
            EngineFallbackReason.UNSEEKABLE_OR_UNKNOWN_DURATION,
            EngineFallbackReason.NETWORK_STREAM_ERROR
        )
        for (reason in fallbackReasons) {
            assertEquals(
                "AUTO mode should fall back EXO -> VLC for $reason",
                EngineType.VLC,
                decideFallbackEngine(
                    preference = VideoEnginePreference.AUTO,
                    currentEngine = EngineType.EXO,
                    attemptedEnginesForVideo = setOf(EngineType.EXO),
                    reason = reason,
                    isVlcAvailable = true
                )
            )
        }

        // Disallowed reasons must never trigger fallback
        listOf(EngineFallbackReason.FILE_NOT_FOUND, EngineFallbackReason.OTHER_ERROR).forEach { reason ->
            assertNull(
                decideFallbackEngine(
                    preference = VideoEnginePreference.AUTO,
                    currentEngine = EngineType.EXO,
                    attemptedEnginesForVideo = setOf(EngineType.EXO),
                    reason = reason,
                    isVlcAvailable = true
                )
            )
        }

        // Explicit EXO or VLC preferences never auto-fallback
        listOf(VideoEnginePreference.EXO, VideoEnginePreference.VLC).forEach { pref ->
            assertNull(
                decideFallbackEngine(
                    preference = pref,
                    currentEngine = EngineType.EXO,
                    attemptedEnginesForVideo = setOf(EngineType.EXO),
                    reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                    isVlcAvailable = true
                )
            )
        }

        // Never bounces back from VLC to EXO, never retries VLC twice, and never picks unavailable VLC
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.VLC,
                attemptedEnginesForVideo = setOf(EngineType.VLC),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = true
            )
        )
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO, EngineType.VLC),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = true
            )
        )
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = false
            )
        )
    }
}

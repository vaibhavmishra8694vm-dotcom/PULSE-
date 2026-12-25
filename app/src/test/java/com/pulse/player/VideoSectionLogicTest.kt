package com.pulse.player

import com.pulse.player.domain.model.NETWORK_STREAM_VIDEO_ID
import com.pulse.player.domain.model.StreamFormatHint
import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.buildFavoriteVideos
import com.pulse.player.domain.model.buildRecentPlayedVideos
import com.pulse.player.domain.model.buildRecentlyAddedVideos
import com.pulse.player.domain.model.calculateTrashDaysLeft
import com.pulse.player.domain.model.createNetworkStreamVideo
import com.pulse.player.domain.model.findOrphanVideoMetadataIds
import com.pulse.player.domain.model.formatRelativeTimeAgo
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.isNetworkStreamUri
import com.pulse.player.domain.model.isVlcPreferredStreamUrl
import com.pulse.player.domain.model.shouldUseSystemTrash
import com.pulse.player.domain.model.validateAndParseStreamUrl
import com.pulse.player.ui.videos.player.engine.EngineFallbackReason
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngineFactory
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import com.pulse.player.ui.videos.player.engine.classifyExoPlaybackError
import com.pulse.player.ui.videos.player.engine.decideFallbackEngine
import com.pulse.player.ui.videos.player.engine.resolveInitialEngineForVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSectionLogicTest {

    // -------------------------------------------------------------------------
    // 1. Network Stream URL Validation & Classification
    // -------------------------------------------------------------------------

    @Test
    fun validateStreamUrl_acceptsHttpHttpsRtspRtmpMmsAndDetectsFormats() {
        val hls = validateAndParseStreamUrl("https://cdn.example.com/live/channel1.m3u8?token=abc")
        assertTrue(hls is StreamUrlValidationResult.Valid)
        hls as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.HTTPS, hls.scheme)
        assertEquals(StreamFormatHint.HLS, hls.formatHint)
        assertFalse(hls.isInsecure)
        assertFalse(hls.scheme.prefersVlc)
        assertEquals("channel1", hls.suggestedTitle)

        val dash = validateAndParseStreamUrl("http://media.example.org:8080/vod/manifest.mpd", allowInsecureStreams = true)
        assertTrue(dash is StreamUrlValidationResult.Valid)
        dash as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.HTTP, dash.scheme)
        assertEquals(StreamFormatHint.DASH, dash.formatHint)
        assertTrue(dash.isInsecure)
        assertTrue(dash.scheme.prefersVlc)

        val rtsp = validateAndParseStreamUrl("rtsp://192.168.1.50:554/stream1", allowInsecureStreams = true)
        assertTrue(rtsp is StreamUrlValidationResult.Valid)
        rtsp as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.RTSP, rtsp.scheme)
        assertEquals(StreamFormatHint.DIRECT, rtsp.formatHint)
        assertTrue(rtsp.isInsecure)
        assertTrue(rtsp.scheme.prefersVlc)

        val rtmp = validateAndParseStreamUrl("rtmp://live.example.net/app/key", allowInsecureStreams = true)
        assertTrue(rtmp is StreamUrlValidationResult.Valid)
        rtmp as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.RTMP, rtmp.scheme)
        assertTrue(rtmp.isInsecure)
        assertTrue(rtmp.scheme.prefersVlc)

        val rtmps = validateAndParseStreamUrl("rtmps://live.example.net/app/key", allowInsecureStreams = false)
        assertTrue(rtmps is StreamUrlValidationResult.Valid)
        rtmps as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.RTMPS, rtmps.scheme)
        assertFalse(rtmps.isInsecure)
        assertTrue(rtmps.scheme.prefersVlc)

        val mms = validateAndParseStreamUrl("mms://radio.example.net/video", allowInsecureStreams = true)
        assertTrue(mms is StreamUrlValidationResult.Valid)
        mms as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.MMS, mms.scheme)
        assertTrue(mms.isInsecure)
        assertTrue(mms.scheme.prefersVlc)

        val mmsh = validateAndParseStreamUrl("mmsh://radio.example.net/video", allowInsecureStreams = true)
        assertTrue(mmsh is StreamUrlValidationResult.Valid)
        mmsh as StreamUrlValidationResult.Valid
        assertEquals(StreamScheme.MMSH, mmsh.scheme)
        assertTrue(mmsh.isInsecure)
        assertTrue(mmsh.scheme.prefersVlc)
    }

    @Test
    fun validateStreamUrl_rejectsUnsafeAndMalformedInputs() {
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.EMPTY),
            validateAndParseStreamUrl("   ")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.CONTAINS_WHITESPACE),
            validateAndParseStreamUrl("https://example.com/my video.mp4")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_SCHEME),
            validateAndParseStreamUrl("example.com/stream.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
            validateAndParseStreamUrl("javascript:alert(1)")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
            validateAndParseStreamUrl("file:///sdcard/movie.mp4")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
            validateAndParseStreamUrl("content://media/external/video/media/42")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
            validateAndParseStreamUrl("ftp://files.example.com/clip.mp4")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.UNSUPPORTED_SCHEME),
            validateAndParseStreamUrl("data:text/html,hello")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MISSING_HOST),
            validateAndParseStreamUrl("https:///missing-host/stream.m3u8")
        )
        assertEquals(
            StreamUrlValidationResult.Invalid(StreamUrlValidationError.MALFORMED_URL),
            validateAndParseStreamUrl("https://example.com:99999/stream.mp4")
        )
    }

    @Test
    fun networkStreamHelpers_identifyStreamsAndCreateValidModel() {
        assertTrue(isNetworkStreamUri("https://example.com/video.mp4"))
        assertTrue(isNetworkStreamUri("rtmp://example.com/live"))
        assertFalse(isNetworkStreamUri("content://media/external/video/media/10"))
        assertFalse(isNetworkStreamUri(null))

        assertTrue(isVlcPreferredStreamUrl("http://live.example.com/app.m3u8"))
        assertTrue(isVlcPreferredStreamUrl("rtsp://example.com/cam"))
        assertTrue(isVlcPreferredStreamUrl("rtmp://live.example.com/app"))
        assertTrue(isVlcPreferredStreamUrl("rtmps://live.example.com/app"))
        assertTrue(isVlcPreferredStreamUrl("mms://media.example.com/channel"))
        assertTrue(isVlcPreferredStreamUrl("mmsh://media.example.com/channel"))
        assertFalse(isVlcPreferredStreamUrl("https://example.com/live.m3u8"))

        val streamVideo = createNetworkStreamVideo("https://cdn.example.com/live/news.m3u8", "")
        assertEquals(NETWORK_STREAM_VIDEO_ID, streamVideo.id)
        assertTrue(streamVideo.isNetworkStream())
        assertEquals("news", streamVideo.title)
    }

    // -------------------------------------------------------------------------
    // 2. Hybrid Engine Routing & Fallback for Network Streams
    // -------------------------------------------------------------------------

    @Test
    fun engineRouting_routesAllNonHttpsToVlcAndHttpsToExoInAutoMode() {
        assertEquals(
            EngineType.VLC,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "Live",
                filePath = null,
                contentUri = "rtmp://live.example.com/stream",
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.VLC,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.AUTO,
                fileExtension = null,
                isVlcAvailable = true,
                streamUrl = "mms://stream.example.com/feed"
            )
        )
        assertEquals(
            EngineType.VLC,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "RTSP",
                filePath = null,
                contentUri = "rtsp://camera.local:554/h264",
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.VLC,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "HTTP",
                filePath = null,
                contentUri = "http://cdn.example.com/playlist.m3u8",
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.EXO,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.AUTO,
                fileExtension = null,
                isVlcAvailable = false,
                streamUrl = "rtmp://live.example.com/stream"
            )
        )
        assertEquals(
            EngineType.EXO,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "HLS",
                filePath = null,
                contentUri = "https://cdn.example.com/playlist.m3u8",
                isVlcAvailable = true
            )
        )
        assertEquals(
            EngineType.EXO,
            VideoEngineFactory.resolveForVideo(
                preference = VideoEnginePreference.AUTO,
                displayName = "DASH",
                filePath = null,
                contentUri = "https://cdn.example.com/manifest.mpd",
                isVlcAvailable = true
            )
        )
    }

    @Test
    fun engineFallback_fallsBackToVlcOnNetworkStreamErrorWithoutLooping() {
        val reason = classifyExoPlaybackError(
            errorCode = 2001, // IO_NETWORK_CONNECTION_FAILED
            causeClassName = "HttpDataSourceException",
            message = "Connection reset",
            isNetworkStream = true
        )
        assertEquals(EngineFallbackReason.NETWORK_STREAM_ERROR, reason)
        assertTrue(reason.allowsFallback)

        val fallback = decideFallbackEngine(
            preference = VideoEnginePreference.AUTO,
            currentEngine = EngineType.EXO,
            attemptedEnginesForVideo = setOf(EngineType.EXO),
            reason = reason,
            isVlcAvailable = true
        )
        assertEquals(EngineType.VLC, fallback)

        // Never loops once VLC has already been tried
        val noLoop = decideFallbackEngine(
            preference = VideoEnginePreference.AUTO,
            currentEngine = EngineType.EXO,
            attemptedEnginesForVideo = setOf(EngineType.EXO, EngineType.VLC),
            reason = reason,
            isVlcAvailable = true
        )
        assertNull(noLoop)
    }

    // -------------------------------------------------------------------------
    // 3. Trash Retention Days & API Level Policy
    // -------------------------------------------------------------------------

    @Test
    fun shouldUseSystemTrash_respectsApiLevelAndSkipTrashSetting() {
        assertFalse(shouldUseSystemTrash(sdkInt = 26, deleteDirectlySkipTrash = false))
        assertFalse(shouldUseSystemTrash(sdkInt = 28, deleteDirectlySkipTrash = false))
        assertFalse(shouldUseSystemTrash(sdkInt = 29, deleteDirectlySkipTrash = false))

        assertTrue(shouldUseSystemTrash(sdkInt = 30, deleteDirectlySkipTrash = false))
        assertTrue(shouldUseSystemTrash(sdkInt = 33, deleteDirectlySkipTrash = false))
        assertTrue(shouldUseSystemTrash(sdkInt = 35, deleteDirectlySkipTrash = false))

        assertFalse(shouldUseSystemTrash(sdkInt = 30, deleteDirectlySkipTrash = true))
        assertFalse(shouldUseSystemTrash(sdkInt = 34, deleteDirectlySkipTrash = true))
    }

    @Test
    fun calculateTrashDaysLeft_handlesFutureExpiredAndFallbackTimestamps() {
        val now = 1_700_000_000L
        val day = 86_400L

        // Exact 10 days remaining
        assertEquals(10, calculateTrashDaysLeft(dateExpiresSeconds = now + 10 * day, dateModifiedSeconds = null, nowEpochSeconds = now))

        // Partial day (5 days + 1 hour) rounds up to 6 days left
        assertEquals(6, calculateTrashDaysLeft(dateExpiresSeconds = now + 5 * day + 3600L, dateModifiedSeconds = null, nowEpochSeconds = now))

        // Past expiry returns 0
        assertEquals(0, calculateTrashDaysLeft(dateExpiresSeconds = now - 60L, dateModifiedSeconds = null, nowEpochSeconds = now))
        assertEquals(0, calculateTrashDaysLeft(dateExpiresSeconds = now, dateModifiedSeconds = null, nowEpochSeconds = now))

        // Null dateExpires falls back to 30 days after dateModified
        assertEquals(20, calculateTrashDaysLeft(dateExpiresSeconds = null, dateModifiedSeconds = now - 10 * day, nowEpochSeconds = now))

        // Both null returns default 30 days
        assertEquals(30, calculateTrashDaysLeft(dateExpiresSeconds = null, dateModifiedSeconds = null, nowEpochSeconds = now))
    }

    // -------------------------------------------------------------------------
    // 4. Favorites & Trash-Aware Orphan Cleanup
    // -------------------------------------------------------------------------

    @Test
    fun buildFavoriteVideos_preservesOrderAndExcludesNonVisible() {
        val v1 = sampleVideo(id = 1L, title = "First")
        val v2 = sampleVideo(id = 2L, title = "Second")
        val v3 = sampleVideo(id = 3L, title = "Third")

        val favorites = buildFavoriteVideos(
            visibleVideos = listOf(v1, v2, v3),
            favoriteVideoIdsOrdered = listOf(3L, 99L, 1L)
        )
        assertEquals(listOf(3L, 1L), favorites.map { it.id })
    }

    @Test
    fun findOrphanVideoMetadataIds_cleansPermanentlyDeletedButPreservesTrashed() {
        val storedIds = listOf(1L, 2L, 3L, 4L)
        val visibleIds = setOf(1L)
        val trashedIds = setOf(2L)

        val orphans = findOrphanVideoMetadataIds(
            storedIds = storedIds,
            visibleVideoIds = visibleIds,
            trashedVideoIds = trashedIds
        )
        assertEquals(listOf(3L, 4L), orphans)
    }

    // -------------------------------------------------------------------------
    // 5. Watch History Ordering, Recently Added & Relative Time
    // -------------------------------------------------------------------------

    @Test
    fun buildRecentPlayedVideos_ordersNewestFirstAndMergesLegacyProgressWithoutDuplicates() {
        val v1 = sampleVideo(id = 1L, title = "Old Played", dateAddedSeconds = 100L, watchedPositionMs = 5_000L)
        val v2 = sampleVideo(id = 2L, title = "Newest Played", dateAddedSeconds = 200L, watchedPositionMs = 15_000L)
        val v3 = sampleVideo(id = 3L, title = "Legacy Progress Only", dateAddedSeconds = 300L, watchedPositionMs = 25_000L)
        val v4 = sampleVideo(id = 4L, title = "Unwatched", dateAddedSeconds = 400L, watchedPositionMs = 0L)

        val history = listOf(
            VideoHistoryEntry(videoId = 1L, lastPlayedAtMs = 1_000L),
            VideoHistoryEntry(videoId = 2L, lastPlayedAtMs = 5_000L),
            VideoHistoryEntry(videoId = 999L, lastPlayedAtMs = 9_000L) // deleted video ignored
        )

        val recent = buildRecentPlayedVideos(
            visibleVideos = listOf(v1, v2, v3, v4),
            historyEntries = history
        )

        assertEquals(listOf(2L, 1L, 3L), recent.map { it.video.id })
        assertEquals(5_000L, recent[0].lastPlayedAtMs)
        assertEquals(1_000L, recent[1].lastPlayedAtMs)
        assertEquals(0L, recent[2].lastPlayedAtMs)
    }

    @Test
    fun buildRecentlyAddedVideos_filtersLastSevenDaysNewestFirst() {
        val now = 1_700_000_000L
        val day = 86_400L

        val recentNewest = sampleVideo(id = 1L, title = "Today", dateAddedSeconds = now - 60L)
        val recentWithinWeek = sampleVideo(id = 2L, title = "6 Days Ago", dateAddedSeconds = now - 6 * day)
        val olderThanWeek = sampleVideo(id = 3L, title = "8 Days Ago", dateAddedSeconds = now - 8 * day)

        val result = buildRecentlyAddedVideos(
            visibleVideos = listOf(olderThanWeek, recentWithinWeek, recentNewest),
            nowEpochSeconds = now
        )
        assertEquals(listOf(1L, 2L), result.map { it.id })
    }

    @Test
    fun formatRelativeTimeAgo_formatsExpectedBuckets() {
        val now = 1_700_000_000_000L
        assertEquals("", formatRelativeTimeAgo(0L, now))
        assertEquals("Just now", formatRelativeTimeAgo(now - 20_000L, now))
        assertEquals("12 min ago", formatRelativeTimeAgo(now - 12 * 60_000L, now))
        assertEquals("3 hr ago", formatRelativeTimeAgo(now - 3 * 3_600_000L, now))
        assertEquals("1 day ago", formatRelativeTimeAgo(now - 24 * 3_600_000L, now))
        assertEquals("5 days ago", formatRelativeTimeAgo(now - 5 * 86_400_000L, now))
    }

    private fun sampleVideo(
        id: Long,
        title: String,
        dateAddedSeconds: Long = 1_700_000_000L,
        watchedPositionMs: Long = 0L
    ): Video = Video(
        id = id,
        title = title,
        displayName = "$title.mp4",
        durationMs = 120_000L,
        sizeBytes = 10_000_000L,
        width = 1920,
        height = 1080,
        folderName = "Movies",
        folderPath = "/storage/emulated/0/Movies",
        dateAddedSeconds = dateAddedSeconds,
        contentUri = "content://media/external/video/media/$id",
        mimeType = "video/mp4",
        filePath = "/storage/emulated/0/Movies/$title.mp4",
        watchedPositionMs = watchedPositionMs
    )
}

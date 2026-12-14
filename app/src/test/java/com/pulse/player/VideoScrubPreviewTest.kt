package com.pulse.player

import com.pulse.player.ui.videos.player.computeClampedPreviewOffsetPx
import com.pulse.player.ui.videos.player.computeSeekPositionMsForX
import com.pulse.player.ui.videos.player.isLocalScrubPreviewSupported
import com.pulse.player.ui.videos.player.isSeekStillSettling
import com.pulse.player.ui.videos.player.quantizeScrubTimestampMs
import com.pulse.player.ui.videos.player.resolvePreviewAspectRatio
import com.pulse.player.ui.videos.player.resolvePreviewCardDimensionsDp
import com.pulse.player.ui.videos.player.resolveScrubBucketIntervalMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoScrubPreviewTest {

    @Test
    fun bucketInterval_scalesWithDuration() {
        assertEquals(500L, resolveScrubBucketIntervalMs(30_000L))
        assertEquals(500L, resolveScrubBucketIntervalMs(120_000L))
        assertEquals(1_000L, resolveScrubBucketIntervalMs(300_000L))
        assertEquals(1_000L, resolveScrubBucketIntervalMs(1_200_000L))
        assertEquals(2_000L, resolveScrubBucketIntervalMs(3_600_000L))
    }

    @Test
    fun quantizeScrubTimestamp_roundsAndClampsWithinDuration() {
        // 90s video -> 500ms buckets
        assertEquals(0L, quantizeScrubTimestampMs(-1_000L, 90_000L))
        assertEquals(1_000L, quantizeScrubTimestampMs(1_200L, 90_000L))
        assertEquals(1_500L, quantizeScrubTimestampMs(1_300L, 90_000L))
        assertEquals(90_000L, quantizeScrubTimestampMs(120_000L, 90_000L))

        // 10m video -> 1000ms buckets
        assertEquals(42_000L, quantizeScrubTimestampMs(42_400L, 600_000L))
        assertEquals(43_000L, quantizeScrubTimestampMs(42_600L, 600_000L))

        // 1h video -> 2000ms buckets
        assertEquals(60_000L, quantizeScrubTimestampMs(60_900L, 3_600_000L))
        assertEquals(62_000L, quantizeScrubTimestampMs(61_100L, 3_600_000L))
    }

    @Test
    fun computeClampedPreviewOffset_clampsLeftCenterAndRightEdges() {
        val containerW = 1000f
        val cardW = 200f
        val pad = 16f

        // Far left thumb -> clamped to edge padding
        assertEquals(16f, computeClampedPreviewOffsetPx(20f, cardW, containerW, pad), 0.01f)
        // Center thumb -> centered on thumb
        assertEquals(400f, computeClampedPreviewOffsetPx(500f, cardW, containerW, pad), 0.01f)
        // Far right thumb -> clamped to containerW - cardW - pad = 784f
        assertEquals(784f, computeClampedPreviewOffsetPx(980f, cardW, containerW, pad), 0.01f)
    }

    @Test
    fun computeClampedPreviewOffset_handlesNarrowContainerSafely() {
        assertEquals(10f, computeClampedPreviewOffsetPx(50f, 180f, 200f, 20f), 0.01f)
        assertEquals(0f, computeClampedPreviewOffsetPx(50f, 240f, 200f, 12f), 0.01f)
    }

    @Test
    fun previewAspectRatioAndDimensions_handleLandscapePortraitAndUnknown() {
        // Unknown dimensions default to 16:9
        assertEquals(16f / 9f, resolvePreviewAspectRatio(0, 0), 0.001f)
        assertEquals(16f / 9f, resolvePreviewAspectRatio(-1, 720), 0.001f)

        // 16:9 landscape stays compact (156 x 88 dp)
        val (landW, landH) = resolvePreviewCardDimensionsDp(resolvePreviewAspectRatio(1920, 1080))
        assertEquals(156f, landW.value, 0.5f)
        assertEquals(87.75f, landH.value, 0.5f)

        // Vertical 9:16 video is clamped so height never crowds landscape controls
        val (portW, portH) = resolvePreviewCardDimensionsDp(resolvePreviewAspectRatio(1080, 1920))
        assertTrue(portW.value >= 88f)
        assertTrue(portH.value <= 104f)
    }

    @Test
    fun localScrubPreviewSupport_allowsLocalMediaAndRejectsNetworkStreams() {
        assertTrue(
            isLocalScrubPreviewSupported(
                contentUri = "content://media/external/video/media/42",
                filePath = "/storage/emulated/0/Movies/sample.mp4",
                isNetworkStream = false
            )
        )
        assertTrue(
            isLocalScrubPreviewSupported(
                contentUri = "file:///storage/emulated/0/Movies/sample.mp4",
                filePath = null,
                isNetworkStream = false
            )
        )
        assertFalse(
            isLocalScrubPreviewSupported(
                contentUri = "https://example.com/stream.m3u8",
                filePath = null,
                isNetworkStream = true
            )
        )
        assertFalse(
            isLocalScrubPreviewSupported(
                contentUri = "rtsp://camera.local/live",
                filePath = null,
                isNetworkStream = false
            )
        )
    }

    @Test
    fun computeSeekPositionMsForX_mapsThumbSpanAccuratelyAndClamps() {
        // Track width 1020px with 10px thumb radius => active span [10f, 1010f] (1000px)
        assertEquals(0L, computeSeekPositionMsForX(0f, 1020f, 10f, 100_000L))
        assertEquals(0L, computeSeekPositionMsForX(10f, 1020f, 10f, 100_000L))
        assertEquals(50_000L, computeSeekPositionMsForX(510f, 1020f, 10f, 100_000L))
        assertEquals(100_000L, computeSeekPositionMsForX(1010f, 1020f, 10f, 100_000L))
        assertEquals(100_000L, computeSeekPositionMsForX(1200f, 1020f, 10f, 100_000L))
        assertEquals(0L, computeSeekPositionMsForX(500f, 1020f, 10f, 0L))
    }

    @Test
    fun isSeekStillSettling_holdsTargetUntilEngineCatchesUpOrGraceExpires() {
        // Stale engine position right after seek -> still settling
        assertTrue(
            isSeekStillSettling(
                pendingTargetMs = 60_000L,
                pendingSetAtMs = 1_000L,
                enginePositionMs = 10_000L,
                nowMs = 1_250L
            )
        )
        // Engine converged near target (within keyframe tolerance) -> settled
        assertFalse(
            isSeekStillSettling(
                pendingTargetMs = 60_000L,
                pendingSetAtMs = 1_000L,
                enginePositionMs = 58_800L,
                nowMs = 1_250L
            )
        )
        // Grace window expired -> settled even if engine landed far away
        assertFalse(
            isSeekStillSettling(
                pendingTargetMs = 60_000L,
                pendingSetAtMs = 1_000L,
                enginePositionMs = 10_000L,
                nowMs = 1_800L
            )
        )
        // No pending seek -> not settling
        assertFalse(
            isSeekStillSettling(
                pendingTargetMs = null,
                pendingSetAtMs = 0L,
                enginePositionMs = 10_000L,
                nowMs = 1_250L
            )
        )
    }
}

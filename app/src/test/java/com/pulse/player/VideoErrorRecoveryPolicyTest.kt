package com.pulse.player.ui.videos.player

import androidx.media3.common.PlaybackException
import com.pulse.player.ui.videos.player.engine.EngineFallbackReason
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngineError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException

class VideoErrorRecoveryPolicyTest {

    @Test
    fun midPlaybackError_retriesOnceThenSwitchesThenGivesUp() {
        val policy = VideoErrorRecoveryPolicy(retryDelayMs = 500L)
        val err = VideoEngineError(
            message = "decoder error",
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            fallbackReason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC
        )

        // 1st error at > 0 ms -> retry once on same engine after 500 ms
        val first = policy.onError(
            currentEngine = EngineType.EXO,
            lastKnownGoodPositionMs = 42_000L,
            error = err,
            isNonHttpsRemoteStream = false,
            canSwitchToAlternateEngine = true
        )
        assertEquals(RecoveryDecision.RetrySameEngine(EngineType.EXO, 42_000L, 500L), first)

        // 2nd error on same engine -> switch to VLC at same position
        val second = policy.onError(
            currentEngine = EngineType.EXO,
            lastKnownGoodPositionMs = 42_000L,
            error = err,
            isNonHttpsRemoteStream = false,
            canSwitchToAlternateEngine = true
        )
        assertEquals(RecoveryDecision.SwitchEngine(EngineType.VLC, 42_000L), second)

        // Error on VLC retries once, then gives up WITHOUT switching back to Exo
        val third = policy.onError(
            currentEngine = EngineType.VLC,
            lastKnownGoodPositionMs = 42_000L,
            error = err,
            isNonHttpsRemoteStream = false,
            canSwitchToAlternateEngine = true
        )
        assertEquals(RecoveryDecision.RetrySameEngine(EngineType.VLC, 42_000L, 500L), third)

        val fourth = policy.onError(
            currentEngine = EngineType.VLC,
            lastKnownGoodPositionMs = 42_000L,
            error = err,
            isNonHttpsRemoteStream = false,
            canSwitchToAlternateEngine = true
        )
        assertEquals(RecoveryDecision.GiveUp(PlaybackErrorReason.UNSUPPORTED_FORMAT), fourth)
    }

    @Test
    fun nonHttpsRemoteStream_neverSwitchesToExoPlayer() {
        val policy = VideoErrorRecoveryPolicy()
        val err = VideoEngineError(
            message = "VLC playback error",
            fallbackReason = EngineFallbackReason.NETWORK_STREAM_ERROR
        )

        val decision = policy.onError(
            currentEngine = EngineType.VLC,
            lastKnownGoodPositionMs = 0L,
            error = err,
            isNonHttpsRemoteStream = true,
            canSwitchToAlternateEngine = true
        )
        assertEquals(RecoveryDecision.GiveUp(PlaybackErrorReason.NETWORK_ERROR), decision)
    }

    @Test
    fun fileMissingAndPermissionLost_skipRetryAndClassifyReason() {
        val missingPolicy = VideoErrorRecoveryPolicy()
        val missing = VideoEngineError(
            message = "open failed",
            cause = FileNotFoundException("missing"),
            fallbackReason = EngineFallbackReason.FILE_NOT_FOUND
        )
        assertEquals(
            RecoveryDecision.GiveUp(PlaybackErrorReason.FILE_MISSING),
            missingPolicy.onError(
                currentEngine = EngineType.EXO,
                lastKnownGoodPositionMs = 10_000L,
                error = missing,
                isNonHttpsRemoteStream = false,
                canSwitchToAlternateEngine = false
            )
        )

        val permPolicy = VideoErrorRecoveryPolicy()
        val perm = VideoEngineError(
            message = "permission denied",
            cause = SecurityException("no read permission")
        )
        assertEquals(
            RecoveryDecision.GiveUp(PlaybackErrorReason.PERMISSION_LOST),
            permPolicy.onError(
                currentEngine = EngineType.EXO,
                lastKnownGoodPositionMs = 10_000L,
                error = perm,
                isNonHttpsRemoteStream = false,
                canSwitchToAlternateEngine = false
            )
        )
    }

    @Test
    fun reset_clearsRetryAndSwitchCounters() {
        val policy = VideoErrorRecoveryPolicy()
        val err = VideoEngineError(
            message = "malformed container",
            errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        )

        policy.onError(EngineType.EXO, 5_000L, err, false, true)
        policy.onError(EngineType.EXO, 5_000L, err, false, true)
        assertTrue(policy.hasSwitchedEngines())

        policy.reset()
        assertFalse(policy.hasSwitchedEngines())
        assertFalse(policy.hasRetriedSameEngine())
        assertTrue(policy.failedEngineSet().isEmpty())
    }

    @Test
    fun shouldStartFromZeroOnOpen_respectsThreeSecondEndedThreshold() {
        assertTrue(shouldStartFromZeroOnOpen(savedPositionMs = 120_000L, durationMs = 120_000L))
        assertTrue(shouldStartFromZeroOnOpen(savedPositionMs = 117_000L, durationMs = 120_000L))
        assertFalse(shouldStartFromZeroOnOpen(savedPositionMs = 116_999L, durationMs = 120_000L))
        assertTrue(shouldStartFromZeroOnOpen(savedPositionMs = 0L, durationMs = 120_000L))
    }
}

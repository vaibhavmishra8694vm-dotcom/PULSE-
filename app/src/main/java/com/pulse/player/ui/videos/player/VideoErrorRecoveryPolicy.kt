package com.pulse.player.ui.videos.player

import androidx.media3.common.PlaybackException
import com.pulse.player.domain.model.resolveResumePositionMs
import com.pulse.player.ui.videos.player.engine.EngineFallbackReason
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngineError
import java.io.FileNotFoundException

/**
 * User-facing error reason classification for terminal video playback failures.
 */
enum class PlaybackErrorReason {
    UNSUPPORTED_FORMAT,
    DAMAGED_OR_INCOMPLETE,
    FILE_MISSING,
    PERMISSION_LOST,
    NETWORK_ERROR,
    UNKNOWN
}

sealed interface RecoveryDecision {
    /**
     * Retry once on the same engine from [positionMs] after [delayMs] ms.
     */
    data class RetrySameEngine(
        val engine: EngineType,
        val positionMs: Long,
        val delayMs: Long
    ) : RecoveryDecision

    /**
     * Switch to [targetEngine] from [positionMs] (never switching back for the same video/session).
     */
    data class SwitchEngine(
        val targetEngine: EngineType,
        val positionMs: Long
    ) : RecoveryDecision

    /**
     * Both engines (or the only permitted engine) failed. Keep the player screen open and
     * let the user retry, switch engine (when allowed), or skip.
     */
    data class GiveUp(
        val reason: PlaybackErrorReason
    ) : RecoveryDecision
}

/**
 * Pure, unit-testable per-video playback error recovery policy.
 *
 * Rules:
 * 1. First failure at `lastKnownGoodPositionMs > 0`: retry once on the same engine after ~500 ms.
 * 2. Second failure (or first failure at position 0 when switching is allowed): switch to the
 *    alternate engine once (never switch back for the same video in this session).
 *    Security invariant: never switch to ExoPlayer for non-HTTPS remote streams.
 * 3. Only after all allowed engines fail: return [RecoveryDecision.GiveUp] with a classified
 *    [PlaybackErrorReason].
 * 4. Reset counters when opening a different video or when the user taps "Try again".
 */
class VideoErrorRecoveryPolicy(
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS
) {
    private var sameEngineRetried: Boolean = false
    private var switchedEngines: Boolean = false
    private val failedEngines: MutableSet<EngineType> = mutableSetOf()

    fun hasRetriedSameEngine(): Boolean = sameEngineRetried
    fun hasSwitchedEngines(): Boolean = switchedEngines
    fun failedEngineSet(): Set<EngineType> = failedEngines.toSet()

    fun reset() {
        sameEngineRetried = false
        switchedEngines = false
        failedEngines.clear()
    }

    /**
     * Marks an engine switch performed outside an error event (e.g., manual switch or
     * proactive fallback recommendation) so the policy never switches back in the same session.
     */
    fun recordEngineSwitch(fromEngine: EngineType) {
        failedEngines.add(fromEngine)
        switchedEngines = true
        sameEngineRetried = false
    }

    fun onError(
        currentEngine: EngineType,
        lastKnownGoodPositionMs: Long,
        error: VideoEngineError,
        isNonHttpsRemoteStream: Boolean,
        canSwitchToAlternateEngine: Boolean
    ): RecoveryDecision {
        val safePos = lastKnownGoodPositionMs.coerceAtLeast(0L)
        val reason = classifyPlaybackErrorReason(error)

        // Step 1: First error mid-playback (> 0 ms) -> retry once on same engine after ~500 ms.
        if (safePos > 0L && !sameEngineRetried && canRetrySameEngine(reason)) {
            sameEngineRetried = true
            return RecoveryDecision.RetrySameEngine(
                engine = currentEngine,
                positionMs = safePos,
                delayMs = retryDelayMs
            )
        }

        failedEngines.add(currentEngine)

        // Step 2: Switch to the other engine once, honoring security invariant for non-HTTPS streams.
        val targetEngine = if (currentEngine == EngineType.EXO) EngineType.VLC else EngineType.EXO
        val blockedBySecurityPolicy = targetEngine == EngineType.EXO && isNonHttpsRemoteStream
        if (canSwitchToAlternateEngine &&
            !switchedEngines &&
            !blockedBySecurityPolicy &&
            targetEngine !in failedEngines
        ) {
            switchedEngines = true
            sameEngineRetried = false
            return RecoveryDecision.SwitchEngine(
                targetEngine = targetEngine,
                positionMs = safePos
            )
        }

        // Step 3: Terminal failure — do not auto-skip or close the screen.
        return RecoveryDecision.GiveUp(reason = reason)
    }

    private fun canRetrySameEngine(reason: PlaybackErrorReason): Boolean {
        return reason != PlaybackErrorReason.FILE_MISSING &&
            reason != PlaybackErrorReason.PERMISSION_LOST
    }

    companion object {
        const val DEFAULT_RETRY_DELAY_MS: Long = 500L
    }
}

/**
 * Classifies a [VideoEngineError] into a user-facing [PlaybackErrorReason] without exposing
 * paths, URIs, or internal exception messages.
 */
fun classifyPlaybackErrorReason(error: VideoEngineError): PlaybackErrorReason {
    val cause = error.cause
    val causeChainNames = generateSequence(cause) { it.cause }
        .take(5)
        .map { it.javaClass.name }
        .toList()
    val msg = error.message.lowercase()

    if (cause is SecurityException ||
        causeChainNames.any { it.contains("SecurityException", ignoreCase = true) } ||
        msg.contains("permission") ||
        msg.contains("eacces")
    ) {
        return PlaybackErrorReason.PERMISSION_LOST
    }

    if (error.fallbackReason == EngineFallbackReason.FILE_NOT_FOUND ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
        cause is FileNotFoundException ||
        causeChainNames.any { it.contains("FileNotFoundException", ignoreCase = true) } ||
        msg.contains("no such file") ||
        msg.contains("file not found") ||
        msg.contains("enoent")
    ) {
        return PlaybackErrorReason.FILE_MISSING
    }

    if (error.fallbackReason == EngineFallbackReason.NETWORK_STREAM_ERROR ||
        error.errorCode in setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        ) ||
        msg.contains("network") ||
        msg.contains("timeout") ||
        msg.contains("connection")
    ) {
        return PlaybackErrorReason.NETWORK_ERROR
    }

    if (error.fallbackReason in setOf(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            EngineFallbackReason.UNSUPPORTED_VIDEO_TRACK,
            EngineFallbackReason.UNSUPPORTED_AUDIO_TRACK
        ) ||
        error.errorCode in setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
        ) ||
        msg.contains("unsupported") ||
        msg.contains("decoder") ||
        msg.contains("codec")
    ) {
        return PlaybackErrorReason.UNSUPPORTED_FORMAT
    }

    if (error.errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
        ) ||
        msg.contains("malformed") ||
        msg.contains("corrupt") ||
        msg.contains("damaged") ||
        msg.contains("truncated") ||
        msg.contains("incomplete")
    ) {
        return PlaybackErrorReason.DAMAGED_OR_INCOMPLETE
    }

    return PlaybackErrorReason.UNKNOWN
}

/**
 * Returns `true` when reopening a video with [savedPositionMs] and [durationMs] should start
 * fresh from `0L` (finished or within the last 3 seconds).
 */
fun shouldStartFromZeroOnOpen(savedPositionMs: Long, durationMs: Long): Boolean {
    return resolveResumePositionMs(savedPositionMs, durationMs) == 0L
}

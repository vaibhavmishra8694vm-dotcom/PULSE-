package com.pulse.player.ui.videos.player.engine

import android.content.Context
import android.net.Uri
import android.view.View
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class VideoPlaybackState {
    IDLE,
    BUFFERING,
    READY,
    ENDED,
    ERROR
}

data class VideoSizeInfo(
    val width: Int = 0,
    val height: Int = 0
)

data class VideoEngineError(
    val message: String,
    val errorCode: Int = 0,
    val cause: Throwable? = null,
    val fallbackReason: EngineFallbackReason = EngineFallbackReason.OTHER_ERROR
)

data class VideoEngineState(
    val playbackState: VideoPlaybackState = VideoPlaybackState.IDLE,
    val isPlaying: Boolean = false,
    val isSeekable: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoSize: VideoSizeInfo = VideoSizeInfo(),
    val audioTracks: List<VideoAudioTrackOption> = emptyList(),
    val subtitleTracks: List<VideoSubtitleTrackOption> = emptyList(),
    val audioSessionId: Int? = null,
    val decoderMode: VideoDecoderMode = VideoDecoderMode.HW,
    val aspectRatioMode: VideoAspectRatioMode = VideoAspectRatioMode.FIT,
    val playbackSpeed: Float = 1.0f,
    val isMuted: Boolean = false,
    val volume: Float = 1.0f,
    val subtitleDelayMs: Long = 0L,
    val audioDelayMs: Long = 0L,
    val lastError: VideoEngineError? = null
)

sealed interface VideoEngineEvent {
    data class StateChanged(
        val playbackState: VideoPlaybackState,
        val isPlaying: Boolean
    ) : VideoEngineEvent

    data class Error(val error: VideoEngineError) : VideoEngineEvent

    data class TracksChanged(
        val audioTracks: List<VideoAudioTrackOption>,
        val subtitleTracks: List<VideoSubtitleTrackOption>
    ) : VideoEngineEvent

    data class VideoSizeChanged(val size: VideoSizeInfo) : VideoEngineEvent

    data class FallbackRecommended(val reason: EngineFallbackReason) : VideoEngineEvent

    data object Ended : VideoEngineEvent
}

/**
 * Engine-agnostic abstraction for video playback used by VideoPlayerScreen and its helpers.
 * Implementations ([ExoVideoEngine], [VlcVideoEngine]) encapsulate all player, track,
 * decoder, audio-delay, subtitle, equalizer, and rendering surface details behind this contract.
 */
interface VideoEngine {
    val engineType: EngineType
    val state: StateFlow<VideoEngineState>
    val events: Flow<VideoEngineEvent>

    val currentPositionMs: Long
    val durationMs: Long
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val isSeekable: Boolean
    val playbackState: VideoPlaybackState
    val audioTracks: List<VideoAudioTrackOption>
    val subtitleTracks: List<VideoSubtitleTrackOption>
    val videoSize: VideoSizeInfo
    val audioSessionId: Int?
    val supportsEqualizer: Boolean get() = true

    fun prepare(
        uri: Uri,
        startPositionMs: Long = 0L,
        playWhenReady: Boolean = true,
        mediaId: String? = null,
        allowNetworkStream: Boolean = false,
        allowInsecureStreams: Boolean = false
    )

    fun play()
    fun pause()
    fun stop()
    fun release()
    fun seekTo(positionMs: Long)

    /**
     * Restarts the current media cleanly from position 0.
     * Engines override this to guarantee no duplicate prepares (VLC) or timeline reset issues (Exo).
     */
    fun restartFromStart() {
        seekTo(0L)
        play()
    }

    /**
     * Enables or disables fastest keyframe/position seeking mode for smooth scrubbing/rewind,
     * restoring the engine's previous seek parameters when disabled.
     */
    fun setFastSeekMode(enabled: Boolean) = Unit

    /**
     * Issues a single seek to [positionMs] and suspends until the engine reports seek completion
     * or [timeoutMs] elapses so rapid rewind loops never queue overlapping seeks.
     */
    suspend fun seekToAndAwaitComplete(positionMs: Long, timeoutMs: Long = 500L): Boolean {
        seekTo(positionMs)
        return true
    }

    fun setSpeed(speed: Float)
    fun setMuted(muted: Boolean)
    fun setVolume(volume: Float)

    fun selectAudioTrack(trackKey: String?)
    fun selectSubtitleTrack(disabled: Boolean, trackKey: String?)
    fun addExternalSubtitle(
        uri: Uri?,
        videoId: Long = 0L,
        reloadCurrentMedia: Boolean = true
    )

    fun setSubtitleDelayMs(delayMs: Long, reloadIfExternalActive: Boolean = true)
    fun setAudioDelayMs(delayMs: Long, flushPipeline: Boolean = true)
    fun setSubtitleStyle(style: SubtitleStyleSettings)

    fun setAspectRatio(mode: VideoAspectRatioMode)
    fun setMirrored(mirrored: Boolean)
    fun setDecoderMode(mode: VideoDecoderMode)

    /**
     * Optional engine-native equalizer hook (e.g. VLC's built-in MediaPlayer.Equalizer).
     * Engines that expose an Android [audioSessionId] (like ExoPlayer) may leave this as a no-op
     * and rely on [com.pulse.player.player.ServiceAudioDspController].
     */
    fun applyEqualizer(enabled: Boolean, bandLevelsMb: List<Int>, bassBoostStrength: Int) = Unit

    /**
     * Compose AndroidView factory creating the engine's native video rendering surface view.
     */
    fun createVideoView(context: Context): View

    /**
     * Compose AndroidView update hook synchronizing player attachment, aspect ratio, mirror, and subtitle styling.
     */
    fun updateVideoView(view: View)
}

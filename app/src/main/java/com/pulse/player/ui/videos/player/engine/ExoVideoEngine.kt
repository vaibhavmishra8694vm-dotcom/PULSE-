package com.pulse.player.ui.videos.player.engine

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import com.pulse.player.domain.model.isNetworkStreamUri
import com.pulse.player.security.LocalPlaybackLog
import com.pulse.player.security.UrlValidator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Media3 ExoPlayer implementation of [VideoEngine].
 *
 * Encapsulates:
 * - Isolated ExoPlayer instance (separate from background music PlaybackService)
 * - HW / SW decoder mode switching with decoder fallback and exact-position reload
 * - Custom [AudioDelayProcessor] for real-time lip-sync audio delay (+/- 50 ms)
 * - Embedded & external subtitle loading with timestamp delay shifting and global styling
 * - Audio focus handling & pause on audio becoming noisy (headphone unplug)
 * - [PlayerView] surface creation, aspect-ratio resize modes, and video-only horizontal mirror
 */
@OptIn(UnstableApi::class)
class ExoVideoEngine(
    context: Context,
    initialDecoderMode: VideoDecoderMode = VideoDecoderMode.HW,
    initialAudioDelayMs: Long = 0L
) : VideoEngine {

    private val appContext: Context = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var released = false
    private var activeDecoderMode: VideoDecoderMode = initialDecoderMode
    private var audioDelayProcessor: AudioDelayProcessor = AudioDelayProcessor().apply {
        delayMs = initialAudioDelayMs
    }
    private var exoPlayer: ExoPlayer = buildExoPlayer(initialDecoderMode, audioDelayProcessor)

    private var attachedViewRef: WeakReference<PlayerView>? = null
    private var prepareJob: Job? = null

    private var currentMediaUri: Uri? = null
    private var currentMediaId: String? = null
    private var currentAllowNetworkStream: Boolean = false
    private var currentAllowInsecureStreams: Boolean = false
    private var externalSubtitleUri: Uri? = null
    private var externalSubtitleVideoId: Long = 0L
    private var subtitleDelayMsValue: Long = 0L
    private var subtitleDisabledValue: Boolean = false
    private var selectedSubtitleKeyValue: String? = null
    private var selectedAudioKeyValue: String? = null

    private var playbackSpeedValue: Float = 1.0f
    private var isMutedValue: Boolean = false
    private var volumeValue: Float = 1.0f
    private var aspectRatioModeValue: VideoAspectRatioMode = VideoAspectRatioMode.FIT
    private var isMirroredValue: Boolean = false
    private var subtitleStyleValue: SubtitleStyleSettings = SubtitleStyleSettings()
    private var lastAppliedSubtitleStyle: SubtitleStyleSettings? = null
    private var lastAppliedSubtitleViewRef: WeakReference<SubtitleView>? = null
    private var hasEmittedFallbackForCurrentMedia: Boolean = false
    private var fastSeekModeEnabled: Boolean = false
    private var savedSeekParameters: SeekParameters = SeekParameters.CLOSEST_SYNC
    private var pendingSeekCompletion: CompletableDeferred<Boolean>? = null
    private var awaitingSeekReadyAfterDiscontinuity: Boolean = false
    private var sawSeekBuffering: Boolean = false
    private var inSeekCall: Boolean = false

    private val _state = MutableStateFlow(
        VideoEngineState(
            decoderMode = initialDecoderMode,
            audioDelayMs = initialAudioDelayMs.coerceIn(-3_000L, 3_000L),
            audioSessionId = normalizeAudioSessionId(exoPlayer.audioSessionId)
        )
    )
    override val state: StateFlow<VideoEngineState> = _state.asStateFlow()

    private var lastContainerName: String? = null
    private var lastCodecName: String? = null

    private val _events = Channel<VideoEngineEvent>(Channel.UNLIMITED)
    override val events: Flow<VideoEngineEvent> = _events.receiveAsFlow()

    override val engineType: EngineType = EngineType.EXO

    override val currentPositionMs: Long
        get() = if (released) 0L else runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)

    override val durationMs: Long
        get() = if (released) 0L else runCatching { exoPlayer.duration.takeIf { it > 0L } ?: 0L }.getOrDefault(0L)

    override val isPlaying: Boolean
        get() = if (released) false else runCatching { exoPlayer.isPlaying }.getOrDefault(false)

    override val playWhenReady: Boolean
        get() = if (released) false else runCatching { exoPlayer.playWhenReady }.getOrDefault(false)

    override val isSeekable: Boolean
        get() = if (released) false else runCatching { exoPlayer.isCurrentMediaItemSeekable }.getOrDefault(false)

    override val playbackState: VideoPlaybackState
        get() = _state.value.playbackState

    override val audioTracks: List<VideoAudioTrackOption>
        get() = _state.value.audioTracks

    override val subtitleTracks: List<VideoSubtitleTrackOption>
        get() = _state.value.subtitleTracks

    override val videoSize: VideoSizeInfo
        get() = _state.value.videoSize

    override val audioSessionId: Int?
        get() = if (released) null else normalizeAudioSessionId(runCatching { exoPlayer.audioSessionId }.getOrDefault(C.AUDIO_SESSION_ID_UNSET))

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            val mappedState = mapExoState(exoPlayer.playbackState)
            _state.update {
                it.copy(
                    isPlaying = playing,
                    playbackState = mappedState,
                    currentPositionMs = currentPositionMs,
                    isSeekable = isSeekable
                )
            }
            emitEvent(VideoEngineEvent.StateChanged(mappedState, playing))
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            _state.update { it.copy(audioSessionId = normalizeAudioSessionId(audioSessionId)) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val extractedAudio = ExoTrackHelper.extractAudioTracks(tracks)
            val extractedSubs = ExoTrackHelper.extractSubtitleTracks(tracks)
            ExoTrackHelper.applyAudioTrackSelection(exoPlayer, selectedAudioKeyValue)
            ExoTrackHelper.applySubtitleTrackSelection(exoPlayer, subtitleDisabledValue, selectedSubtitleKeyValue)
            extractMediaMetaFromTracks(tracks)
            _state.update {
                it.copy(
                    audioTracks = extractedAudio,
                    subtitleTracks = extractedSubs
                )
            }
            emitEvent(VideoEngineEvent.TracksChanged(extractedAudio, extractedSubs))

            // Detect unsupported video or audio tracks (e.g. DTS, AC3, E-AC3, TrueHD, WMA, DivX/XviD)
            if (!hasEmittedFallbackForCurrentMedia && tracks.groups.isNotEmpty()) {
                val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                val hasUnsupportedVideo = videoGroups.isNotEmpty() && videoGroups.none { it.isSupported }
                val hasUnsupportedAudio = audioGroups.isNotEmpty() && audioGroups.none { it.isSupported }
                when {
                    hasUnsupportedVideo -> {
                        hasEmittedFallbackForCurrentMedia = true
                        emitEvent(
                            VideoEngineEvent.FallbackRecommended(EngineFallbackReason.UNSUPPORTED_VIDEO_TRACK)
                        )
                    }
                    hasUnsupportedAudio -> {
                        hasEmittedFallbackForCurrentMedia = true
                        emitEvent(
                            VideoEngineEvent.FallbackRecommended(EngineFallbackReason.UNSUPPORTED_AUDIO_TRACK)
                        )
                    }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val mapped = mapExoState(playbackState)
            val rawDur = exoPlayer.duration
            val dur = rawDur.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
            val seekable = exoPlayer.isCurrentMediaItemSeekable
            val session = normalizeAudioSessionId(exoPlayer.audioSessionId) ?: _state.value.audioSessionId
            _state.update {
                it.copy(
                    playbackState = mapped,
                    isPlaying = exoPlayer.isPlaying,
                    isSeekable = seekable,
                    durationMs = dur,
                    currentPositionMs = currentPositionMs,
                    audioSessionId = session,
                    lastError = if (mapped != VideoPlaybackState.ERROR) null else it.lastError
                )
            }
            emitEvent(VideoEngineEvent.StateChanged(mapped, exoPlayer.isPlaying))

            if (playbackState == Player.STATE_READY) {
                if (!hasEmittedFallbackForCurrentMedia) {
                    val isStream = isNetworkStreamUri(currentMediaUri?.toString())
                    val unknownDuration = rawDur == C.TIME_UNSET || rawDur <= 0L
                    if (!isStream && (!seekable || unknownDuration)) {
                        hasEmittedFallbackForCurrentMedia = true
                        emitEvent(
                            VideoEngineEvent.FallbackRecommended(EngineFallbackReason.UNSEEKABLE_OR_UNKNOWN_DURATION)
                        )
                    }
                }
            }

            if (playbackState == Player.STATE_BUFFERING && pendingSeekCompletion != null) {
                sawSeekBuffering = true
                awaitingSeekReadyAfterDiscontinuity = true
            } else if ((playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) &&
                awaitingSeekReadyAfterDiscontinuity && sawSeekBuffering
            ) {
                awaitingSeekReadyAfterDiscontinuity = false
                sawSeekBuffering = false
                pendingSeekCompletion?.complete(true)
            }

            if (playbackState == Player.STATE_ENDED) {
                recordPlaybackLog("ended", positionMs = currentPositionMs, durationMs = dur)
                emitEvent(VideoEngineEvent.Ended)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && pendingSeekCompletion != null) {
                if (inSeekCall || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                    awaitingSeekReadyAfterDiscontinuity = true
                } else if (sawSeekBuffering) {
                    awaitingSeekReadyAfterDiscontinuity = false
                    sawSeekBuffering = false
                    pendingSeekCompletion?.complete(true)
                }
            }
        }

        override fun onRenderedFirstFrame() {
            awaitingSeekReadyAfterDiscontinuity = false
            sawSeekBuffering = false
            pendingSeekCompletion?.complete(true)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val info = VideoSizeInfo(videoSize.width, videoSize.height)
                _state.update { it.copy(videoSize = info) }
                emitEvent(VideoEngineEvent.VideoSizeChanged(info))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            awaitingSeekReadyAfterDiscontinuity = false
            pendingSeekCompletion?.complete(false)
            val isStream = isNetworkStreamUri(currentMediaUri?.toString())
            val fallbackReason = classifyExoPlaybackError(
                errorCode = error.errorCode,
                causeClassName = error.cause?.javaClass?.name,
                message = error.localizedMessage ?: error.errorCodeName,
                isNetworkStream = isStream
            )
            val engineError = VideoEngineError(
                message = error.localizedMessage ?: error.errorCodeName,
                errorCode = error.errorCode,
                cause = error,
                fallbackReason = fallbackReason
            )
            recordPlaybackLog(
                event = "error",
                errorName = error.errorCodeName,
                positionMs = currentPositionMs,
                durationMs = durationMs
            )
            _state.update {
                it.copy(
                    playbackState = VideoPlaybackState.ERROR,
                    isPlaying = false,
                    lastError = engineError
                )
            }
            emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
            emitEvent(VideoEngineEvent.Error(engineError))
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override fun prepare(
        uri: Uri,
        startPositionMs: Long,
        playWhenReady: Boolean,
        mediaId: String?,
        allowNetworkStream: Boolean,
        allowInsecureStreams: Boolean
    ) {
        if (released) return
        if (!UrlValidator.canExoOpenUri(
                uriString = uri.toString(),
                allowNetworkStream = allowNetworkStream
            )
        ) {
            val blockedError = VideoEngineError(
                message = "Blocked unsupported or insecure media URL",
                fallbackReason = EngineFallbackReason.OTHER_ERROR
            )
            _state.update {
                it.copy(
                    playbackState = VideoPlaybackState.ERROR,
                    isPlaying = false,
                    lastError = blockedError
                )
            }
            emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
            emitEvent(VideoEngineEvent.Error(blockedError))
            recordPlaybackLog(event = "error", errorName = "URL_BLOCKED", positionMs = 0L)
            return
        }
        currentMediaUri = uri
        currentMediaId = mediaId ?: uri.toString()
        currentAllowNetworkStream = allowNetworkStream
        currentAllowInsecureStreams = allowInsecureStreams
        hasEmittedFallbackForCurrentMedia = false
        lastContainerName = null
        lastCodecName = null
        val safeStart = startPositionMs.coerceAtLeast(0L)
        prepareInternal(uri, currentMediaId!!, safeStart, playWhenReady)
    }

    private fun prepareInternal(
        uri: Uri,
        mediaId: String,
        startPositionMs: Long,
        playWhenReady: Boolean
    ) {
        prepareJob?.cancel()
        val extSubUri = externalSubtitleUri
        val extSubVideoId = externalSubtitleVideoId
        val subDelay = subtitleDelayMsValue

        prepareJob = engineScope.launch {
            if (released) return@launch
            val mediaItemBuilder = MediaItem.Builder()
                .setMediaId(mediaId)
                .setUri(uri)

            if (extSubUri != null) {
                val subConfig = ExoTrackHelper.buildExternalSubtitleConfiguration(
                    context = appContext,
                    videoId = extSubVideoId,
                    subtitleUri = extSubUri,
                    delayMs = subDelay
                )
                if (subConfig != null) {
                    mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
                }
            }

            if (released) return@launch
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(mediaItemBuilder.build(), startPositionMs)
            applyRuntimeParametersToPlayer(exoPlayer)
            exoPlayer.playWhenReady = playWhenReady
            exoPlayer.prepare()
            recordPlaybackLog("prepared", positionMs = startPositionMs, durationMs = durationMs)
            _state.update {
                it.copy(
                    currentPositionMs = startPositionMs,
                    lastError = null
                )
            }
        }
    }

    override fun play() {
        if (released) return
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            restartFromStart()
            return
        }
        exoPlayer.playWhenReady = true
        exoPlayer.play()
    }

    override fun restartFromStart() {
        if (released) return
        cancelPendingSeek()
        exoPlayer.seekToDefaultPosition()
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        recordPlaybackLog("replay", positionMs = 0L, durationMs = durationMs)
        _state.update { it.copy(currentPositionMs = 0L, lastError = null) }
    }

    override fun pause() {
        if (released) return
        exoPlayer.playWhenReady = false
        exoPlayer.pause()
    }

    override fun stop() {
        if (released) return
        prepareJob?.cancel()
        cancelPendingSeek()
        exoPlayer.stop()
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        val clamped = positionMs.coerceAtLeast(0L)
        cancelPendingSeek()
        exoPlayer.seekTo(clamped)
        recordPlaybackLog("seek", positionMs = clamped, durationMs = durationMs)
        _state.update { it.copy(currentPositionMs = clamped) }
    }

    override fun setFastSeekMode(enabled: Boolean) {
        if (released) return
        if (enabled && !fastSeekModeEnabled) {
            savedSeekParameters = exoPlayer.seekParameters
            fastSeekModeEnabled = true
            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        } else if (!enabled && fastSeekModeEnabled) {
            fastSeekModeEnabled = false
            exoPlayer.setSeekParameters(savedSeekParameters)
        }
    }

    override suspend fun seekToAndAwaitComplete(positionMs: Long, timeoutMs: Long): Boolean {
        if (released) return false
        val clamped = positionMs.coerceAtLeast(0L)
        if (abs(clamped - currentPositionMs) < 50L) {
            return true
        }
        cancelPendingSeek()
        val deferred = CompletableDeferred<Boolean>()
        pendingSeekCompletion = deferred
        awaitingSeekReadyAfterDiscontinuity = true
        sawSeekBuffering = false
        return try {
            inSeekCall = true
            try {
                exoPlayer.seekTo(clamped)
            } finally {
                inSeekCall = false
            }
            if (exoPlayer.playbackState == Player.STATE_BUFFERING) {
                sawSeekBuffering = true
            }
            _state.update { it.copy(currentPositionMs = clamped) }
            // Give ExoPlayerImplInternal a brief window to report STATE_BUFFERING or render a frame;
            // if the seek stayed on the same buffered keyframe and never buffered, finish promptly.
            val quickResult = withTimeoutOrNull(minOf(65L, timeoutMs)) { deferred.await() }
            if (quickResult != null) {
                quickResult
            } else if (!sawSeekBuffering && exoPlayer.playbackState == Player.STATE_READY) {
                true
            } else {
                val remainingMs = (timeoutMs - 65L).coerceAtLeast(50L)
                withTimeoutOrNull(remainingMs) { deferred.await() } ?: false
            }
        } finally {
            if (pendingSeekCompletion === deferred) {
                pendingSeekCompletion = null
                awaitingSeekReadyAfterDiscontinuity = false
                sawSeekBuffering = false
            }
        }
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        val clamped = speed.coerceIn(0.25f, 8.0f)
        playbackSpeedValue = clamped
        exoPlayer.setPlaybackParameters(PlaybackParameters(clamped, 1.0f))
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    override fun setMuted(muted: Boolean) {
        if (released) return
        isMutedValue = muted
        exoPlayer.volume = if (muted) 0f else volumeValue
        _state.update { it.copy(isMuted = muted) }
    }

    override fun setVolume(volume: Float) {
        if (released) return
        val clamped = volume.coerceIn(0f, 1f)
        volumeValue = clamped
        exoPlayer.volume = if (isMutedValue) 0f else clamped
        _state.update { it.copy(volume = clamped) }
    }

    override fun selectAudioTrack(trackKey: String?) {
        if (released) return
        selectedAudioKeyValue = trackKey
        ExoTrackHelper.applyAudioTrackSelection(exoPlayer, trackKey)
    }

    override fun selectSubtitleTrack(disabled: Boolean, trackKey: String?) {
        if (released) return
        subtitleDisabledValue = disabled
        selectedSubtitleKeyValue = if (disabled) null else trackKey
        ExoTrackHelper.applySubtitleTrackSelection(exoPlayer, disabled, selectedSubtitleKeyValue)
    }

    override fun addExternalSubtitle(
        uri: Uri?,
        videoId: Long,
        reloadCurrentMedia: Boolean
    ) {
        if (released) return
        if (uri != null && !UrlValidator.isLocalMediaUri(uri.toString())) {
            return
        }
        externalSubtitleUri = uri
        externalSubtitleVideoId = videoId
        if (uri != null) {
            subtitleDisabledValue = false
            selectedSubtitleKeyValue = "external"
        }
        val mediaUri = currentMediaUri
        if (reloadCurrentMedia && mediaUri != null) {
            val pos = currentPositionMs
            val shouldPlay = playWhenReady
            prepareInternal(mediaUri, currentMediaId ?: mediaUri.toString(), pos, shouldPlay)
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long, reloadIfExternalActive: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        subtitleDelayMsValue = clamped
        _state.update { it.copy(subtitleDelayMs = clamped) }
        val mediaUri = currentMediaUri
        if (reloadIfExternalActive && externalSubtitleUri != null && mediaUri != null) {
            val pos = currentPositionMs
            val shouldPlay = playWhenReady
            prepareInternal(mediaUri, currentMediaId ?: mediaUri.toString(), pos, shouldPlay)
        }
    }

    override fun setAudioDelayMs(delayMs: Long, flushPipeline: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-3_000L, 3_000L)
        audioDelayProcessor.delayMs = clamped
        _state.update { it.copy(audioDelayMs = clamped) }
        if (flushPipeline && currentMediaUri != null) {
            exoPlayer.seekTo(currentPositionMs)
        }
    }

    override fun setSubtitleStyle(style: SubtitleStyleSettings) {
        subtitleStyleValue = style
        attachedViewRef?.get()?.let { applyViewSettings(it) }
    }

    override fun setAspectRatio(mode: VideoAspectRatioMode) {
        aspectRatioModeValue = mode
        _state.update { it.copy(aspectRatioMode = mode) }
        attachedViewRef?.get()?.let { applyViewSettings(it) }
    }

    override fun setMirrored(mirrored: Boolean) {
        isMirroredValue = mirrored
        attachedViewRef?.get()?.let { applyViewSettings(it) }
    }

    override fun setDecoderMode(mode: VideoDecoderMode) {
        if (released || mode == activeDecoderMode) return
        val resumePos = currentPositionMs
        val resumePlayWhenReady = playWhenReady
        val mediaUri = currentMediaUri
        val mediaId = currentMediaId

        prepareJob?.cancel()
        cancelPendingSeek()
        val oldPlayer = exoPlayer
        oldPlayer.removeListener(playerListener)
        attachedViewRef?.get()?.player = null
        oldPlayer.release()

        activeDecoderMode = mode
        val newProcessor = AudioDelayProcessor().apply {
            delayMs = audioDelayProcessor.delayMs
        }
        audioDelayProcessor = newProcessor
        val newPlayer = buildExoPlayer(mode, newProcessor)
        exoPlayer = newPlayer
        newPlayer.addListener(playerListener)
        applyRuntimeParametersToPlayer(newPlayer)
        attachedViewRef?.get()?.let { view ->
            view.player = newPlayer
            applyViewSettings(view)
        }

        _state.update {
            it.copy(
                decoderMode = mode,
                audioSessionId = normalizeAudioSessionId(newPlayer.audioSessionId)
            )
        }

        if (mediaUri != null) {
            prepareInternal(
                uri = mediaUri,
                mediaId = mediaId ?: mediaUri.toString(),
                startPositionMs = resumePos,
                playWhenReady = resumePlayWhenReady
            )
        }
    }

    override fun createVideoView(context: Context): View {
        val playerView = PlayerView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            setShutterBackgroundColor(android.graphics.Color.BLACK)
            player = if (released) null else exoPlayer
        }
        attachedViewRef = WeakReference(playerView)
        applyViewSettings(playerView)
        return playerView
    }

    override fun updateVideoView(view: View) {
        val playerView = view as? PlayerView ?: return
        attachedViewRef = WeakReference(playerView)
        if (!released && playerView.player !== exoPlayer) {
            playerView.player = exoPlayer
        }
        applyViewSettings(playerView)
    }

    override fun release() {
        if (released) return
        val pos = currentPositionMs
        val dur = durationMs
        released = true
        recordPlaybackLog("release", positionMs = pos, durationMs = dur)
        prepareJob?.cancel()
        cancelPendingSeek()
        engineScope.cancel()
        _events.close()
        attachedViewRef?.get()?.player = null
        attachedViewRef = null
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }

    private fun emitEvent(event: VideoEngineEvent) {
        if (released) return
        _events.trySend(event)
    }

    private fun extractMediaMetaFromTracks(tracks: Tracks) {
        for (group in tracks.groups) {
            if (!group.isSelected && lastContainerName != null && lastCodecName != null) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i) && lastCodecName != null) continue
                val format = group.getTrackFormat(i)
                if (lastContainerName == null && !format.containerMimeType.isNullOrBlank()) {
                    lastContainerName = format.containerMimeType
                }
                if (group.type == C.TRACK_TYPE_VIDEO) {
                    lastCodecName = format.codecs ?: format.sampleMimeType ?: lastCodecName
                } else if (lastCodecName == null && group.type == C.TRACK_TYPE_AUDIO) {
                    lastCodecName = format.codecs ?: format.sampleMimeType
                }
            }
        }
    }

    private fun recordPlaybackLog(
        event: String,
        errorName: String? = null,
        positionMs: Long = -1L,
        durationMs: Long = -1L
    ) {
        LocalPlaybackLog.record(
            context = appContext,
            engine = "EXO",
            event = event,
            errorName = errorName,
            positionMs = positionMs,
            durationMs = durationMs,
            extension = LocalPlaybackLog.extractSafeExtension(currentMediaUri),
            container = lastContainerName,
            codec = lastCodecName
        )
    }

    private fun cancelPendingSeek() {
        awaitingSeekReadyAfterDiscontinuity = false
        sawSeekBuffering = false
        pendingSeekCompletion?.complete(false)
        pendingSeekCompletion = null
    }

    private fun applyRuntimeParametersToPlayer(player: ExoPlayer) {
        player.setPlaybackParameters(PlaybackParameters(playbackSpeedValue, 1.0f))
        player.volume = if (isMutedValue) 0f else volumeValue
        player.setSeekParameters(if (fastSeekModeEnabled) SeekParameters.CLOSEST_SYNC else savedSeekParameters)
    }

    private fun applyViewSettings(playerView: PlayerView) {
        val targetResizeMode = when (aspectRatioModeValue) {
            VideoAspectRatioMode.FIT,
            VideoAspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT

            VideoAspectRatioMode.FILL,
            VideoAspectRatioMode.RATIO_16_9,
            VideoAspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL

            VideoAspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
        if (playerView.resizeMode != targetResizeMode) {
            playerView.resizeMode = targetResizeMode
        }

        // Horizontal mirror applied only to videoSurfaceView so subtitles stay readable
        val targetScaleX = if (isMirroredValue) -1f else 1f
        playerView.videoSurfaceView?.let { surface ->
            if (surface.scaleX != targetScaleX) {
                surface.scaleX = targetScaleX
            }
        }

        // Apply global SubtitleStyleSettings to Media3 SubtitleView only when changed
        val style = subtitleStyleValue
        playerView.subtitleView?.let { sv ->
            if (lastAppliedSubtitleViewRef?.get() !== sv || lastAppliedSubtitleStyle != style) {
                val density = playerView.resources.displayMetrics.density
                val bottomPaddingPx = (style.bottomPaddingDp * density).roundToInt()
                sv.setStyle(
                    CaptionStyleCompat(
                        style.textColor.argb,
                        style.background.argb,
                        android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        android.graphics.Color.BLACK,
                        null
                    )
                )
                sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp)
                sv.setPadding(0, 0, 0, bottomPaddingPx)
                lastAppliedSubtitleStyle = style
                lastAppliedSubtitleViewRef = WeakReference(sv)
            }
        }
    }

    private fun buildExoPlayer(
        decoderMode: VideoDecoderMode,
        delayProcessor: AudioDelayProcessor
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(delayProcessor))
                    .build()
            }
        }.apply {
            setEnableDecoderFallback(true)
            when (decoderMode) {
                VideoDecoderMode.HW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    setMediaCodecSelector(MediaCodecSelector.DEFAULT)
                }

                VideoDecoderMode.SW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                    setMediaCodecSelector(SoftwarePreferredCodecSelector)
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .build()
    }

    private fun mapExoState(state: Int): VideoPlaybackState = when (state) {
        Player.STATE_BUFFERING -> VideoPlaybackState.BUFFERING
        Player.STATE_READY -> VideoPlaybackState.READY
        Player.STATE_ENDED -> VideoPlaybackState.ENDED
        else -> VideoPlaybackState.IDLE
    }

    private fun normalizeAudioSessionId(sessionId: Int): Int? =
        sessionId.takeIf { it > 0 && it != C.AUDIO_SESSION_ID_UNSET }

    private object SoftwarePreferredCodecSelector : MediaCodecSelector {
        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean
        ): MutableList<MediaCodecInfo> {
            val allCodecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (allCodecs.size <= 1) return allCodecs.toMutableList()
            return allCodecs.sortedBy { codec ->
                if (isSoftwareCodec(codec)) 0 else 1
            }.toMutableList()
        }

        private fun isSoftwareCodec(codec: MediaCodecInfo): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codec.softwareOnly) {
                return true
            }
            val lower = codec.name.lowercase()
            return lower.startsWith("c2.android.") ||
                lower.startsWith("omx.google.") ||
                lower.contains(".sw.")
        }
    }
}

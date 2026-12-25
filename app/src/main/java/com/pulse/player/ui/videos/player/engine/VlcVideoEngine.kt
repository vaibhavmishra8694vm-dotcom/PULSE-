package com.pulse.player.ui.videos.player.engine

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import com.pulse.player.domain.model.isNetworkStreamUri
import com.pulse.player.security.LocalPlaybackLog
import com.pulse.player.security.UrlValidator
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.FileNotFoundException
import java.lang.ref.WeakReference

/**
 * libVLC 3.x implementation of [VideoEngine].
 *
 * Delegates audio focus/noisy handling to [VlcAudioFocusHelper] and media/subtitle/track/EQ
 * operations to [VlcMediaAndSubtitleHelper].
 */
class VlcVideoEngine(
    context: Context,
    initialDecoderMode: VideoDecoderMode = VideoDecoderMode.HW,
    initialAudioDelayMs: Long = 0L
) : VideoEngine {

    private val appContext: Context = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var released = false
    private var activeDecoderMode: VideoDecoderMode = initialDecoderMode
    private var subtitleStyleValue: SubtitleStyleSettings = SubtitleStyleSettings()

    private var libVLC: LibVLC = VlcMediaAndSubtitleHelper.buildLibVlc(appContext, subtitleStyleValue)
    private var mediaPlayer: MediaPlayer = MediaPlayer(libVLC)
    private var activePfd: ParcelFileDescriptor? = null
    private var attachedLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var prepareJob: Job? = null
    private var subtitleSlaveJob: Job? = null

    private var currentMediaUri: Uri? = null
    private var currentMediaId: String? = null
    private var currentAllowNetworkStream: Boolean = false
    private var currentAllowInsecureStreams: Boolean = false
    private var externalSubtitleUri: Uri? = null
    private var externalSubtitleVideoId: Long = 0L
    private var subtitleDelayMsValue: Long = 0L
    private var audioDelayMsValue: Long = initialAudioDelayMs.coerceIn(-3_000L, 3_000L)
    private var subtitleDisabledValue: Boolean = false
    private var selectedSubtitleKeyValue: String? = null
    private var selectedAudioKeyValue: String? = null

    private var playbackSpeedValue: Float = 1.0f
    private var isMutedValue: Boolean = false
    private var volumeValue: Float = 1.0f
    private var isDucked: Boolean = false
    private var aspectRatioModeValue: VideoAspectRatioMode = VideoAspectRatioMode.FIT
    private var lastAppliedAspectRatio: VideoAspectRatioMode? = null
    private var isMirroredValue: Boolean = false
    private var lastAppliedMirror: Boolean? = null

    private var eqEnabled: Boolean = false
    private var eqBandsMb: List<Int> = emptyList()
    private var eqBassBoostStrength: Int = 0

    @Volatile private var desiredPlayWhenReady: Boolean = false
    @Volatile private var isPreparing: Boolean = false
    @Volatile private var pendingStartSeekMs: Long = 0L
    @Volatile private var pauseAfterInitialStart: Boolean = false
    @Volatile private var lastKnownPositionMs: Long = 0L
    @Volatile private var lastKnownDurationMs: Long = 0L
    @Volatile private var lastCodecName: String? = null
    private var fastSeekModeEnabled: Boolean = false
    private var pendingSeekCompletion: CompletableDeferred<Boolean>? = null
    private var pendingSeekStartPosMs: Long = 0L
    private var pendingSeekTargetMs: Long = -1L

    private val audioFocusHelper = VlcAudioFocusHelper(
        appContext = appContext,
        onPauseRequested = { pause() },
        onDuckingChanged = { ducked ->
            isDucked = ducked
            applyEffectiveVolume()
        }
    )

    private val _state = MutableStateFlow(
        VideoEngineState(
            decoderMode = initialDecoderMode,
            audioDelayMs = audioDelayMsValue,
            audioSessionId = null
        )
    )
    override val state: StateFlow<VideoEngineState> = _state.asStateFlow()

    private val _events = Channel<VideoEngineEvent>(Channel.UNLIMITED)
    override val events: Flow<VideoEngineEvent> = _events.receiveAsFlow()

    override val engineType: EngineType = EngineType.VLC
    override val supportsEqualizer: Boolean = true
    override val audioSessionId: Int? = null

    override val currentPositionMs: Long
        get() {
            if (released) return 0L
            val vlcTime = runCatching { mediaPlayer.time }.getOrDefault(-1L)
            return if (vlcTime >= 0L) vlcTime else lastKnownPositionMs
        }

    override val durationMs: Long
        get() {
            if (released) return 0L
            val vlcLength = runCatching { mediaPlayer.length }.getOrDefault(-1L)
            return if (vlcLength > 0L) vlcLength else lastKnownDurationMs
        }

    override val isPlaying: Boolean
        get() = if (released) false else runCatching { mediaPlayer.isPlaying }.getOrDefault(false)

    override val playWhenReady: Boolean
        get() = if (released) false else desiredPlayWhenReady

    override val isSeekable: Boolean
        get() = if (released) false else runCatching { mediaPlayer.isSeekable }.getOrDefault(false)

    override val playbackState: VideoPlaybackState get() = _state.value.playbackState
    override val audioTracks: List<VideoAudioTrackOption> get() = _state.value.audioTracks
    override val subtitleTracks: List<VideoSubtitleTrackOption> get() = _state.value.subtitleTracks
    override val videoSize: VideoSizeInfo get() = _state.value.videoSize

    private val vlcEventListener = MediaPlayer.EventListener { event ->
        if (released) return@EventListener
        engineScope.launch {
            if (!released) handleVlcEvent(event)
        }
    }

    init {
        mediaPlayer.setEventListener(vlcEventListener)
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
        if (!UrlValidator.canEngineOpenUri(
                uriString = uri.toString(),
                allowNetworkStream = allowNetworkStream,
                allowInsecureStreams = allowInsecureStreams
            )
        ) {
            emitError(
                VideoEngineError(
                    message = "Blocked unsupported or insecure media URL",
                    fallbackReason = EngineFallbackReason.OTHER_ERROR
                )
            )
            return
        }
        currentMediaUri = uri
        currentMediaId = mediaId ?: uri.toString()
        currentAllowNetworkStream = allowNetworkStream
        currentAllowInsecureStreams = allowInsecureStreams
        lastCodecName = null
        prepareInternal(uri, startPositionMs.coerceAtLeast(0L), playWhenReady)
    }

    private fun prepareInternal(
        uri: Uri,
        startPositionMs: Long,
        playWhenReady: Boolean,
        isReplay: Boolean = false
    ) {
        if (released) return
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        isPreparing = true
        desiredPlayWhenReady = playWhenReady
        pendingStartSeekMs = startPositionMs
        pauseAfterInitialStart = !playWhenReady
        lastKnownPositionMs = startPositionMs
        lastKnownDurationMs = 0L

        val extSub = externalSubtitleUri
        val extSubVid = externalSubtitleVideoId
        val decMode = activeDecoderMode

        prepareJob = engineScope.launch {
            try {
                if (released) return@launch
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.BUFFERING,
                        currentPositionMs = startPositionMs,
                        lastError = null
                    )
                }

            val isNetworkStream = isNetworkStreamUri(uri.toString())
            val openResult = withContext(Dispatchers.IO) {
                runCatchingCancellable {
                    val pfd = when {
                        isNetworkStream || "file".equals(uri.scheme, ignoreCase = true) -> null
                        else -> appContext.contentResolver.openFileDescriptor(uri, "r")
                            ?: throw FileNotFoundException("Cannot open video URI: $uri")
                    }
                    val cachedSubUri = extSub?.let {
                        VlcMediaAndSubtitleHelper.copySubtitleToCacheUri(appContext, it, extSubVid)
                    }
                    Pair(pfd, cachedSubUri)
                }
            }

            if (released) {
                openResult.getOrNull()?.first?.let { runCatchingCancellable { it.close() } }
                return@launch
            }

            val (newPfd, cachedSubUri) = openResult.getOrElse { throwable ->
                val reason = if (throwable is FileNotFoundException) {
                    EngineFallbackReason.FILE_NOT_FOUND
                } else {
                    EngineFallbackReason.OTHER_ERROR
                }
                emitError(
                    VideoEngineError(
                        message = throwable.localizedMessage ?: "Unable to open media",
                        cause = throwable,
                        fallbackReason = reason
                    )
                )
                return@launch
            }

            runCatchingCancellable { mediaPlayer.stop() }
            runCatchingCancellable { mediaPlayer.media = null }
            closeActivePfd()
            activePfd = newPfd

            val media = try {
                when {
                    newPfd != null -> Media(libVLC, newPfd.fileDescriptor)
                    isNetworkStream -> Media(libVLC, uri)
                    else -> Media(libVLC, uri.path ?: uri.toString())
                }
            } catch (e: CancellationException) {
                closeActivePfd()
                throw e
            } catch (t: Throwable) {
                closeActivePfd()
                emitError(VideoEngineError(t.localizedMessage ?: "Failed to create VLC media", cause = t))
                return@launch
            }

            when (decMode) {
                VideoDecoderMode.HW -> media.setHWDecoderEnabled(true, false)
                VideoDecoderMode.SW -> media.setHWDecoderEnabled(false, true)
            }
            if (startPositionMs > 0L) {
                media.addOption(":start-time=${startPositionMs / 1000.0}")
            }
            media.addOption(":audio-time-stretch")

            mediaPlayer.media = media
            media.release()

            applyPlaybackParameters()
            if (cachedSubUri != null) {
                runCatchingCancellable {
                    mediaPlayer.addSlave(IMedia.Slave.Type.Subtitle, cachedSubUri, !subtitleDisabledValue)
                }
            }
            if (playWhenReady) {
                audioFocusHelper.requestAudioFocusAndRegisterNoisy()
            }
            mediaPlayer.play()
            recordPlaybackLog(
                event = if (isReplay) "replay" else "prepared",
                positionMs = startPositionMs,
                durationMs = durationMs
            )
            } finally {
                isPreparing = false
            }
        }
    }

    override fun play() {
        if (released) return
        desiredPlayWhenReady = true
        pauseAfterInitialStart = false
        audioFocusHelper.requestAudioFocusAndRegisterNoisy()
        if (playbackState == VideoPlaybackState.ENDED) {
            if (!isPreparing) {
                restartFromStart()
            }
            return
        }
        runCatching { mediaPlayer.play() }
    }

    override fun restartFromStart() {
        if (released || isPreparing) return
        val uri = currentMediaUri ?: return
        cancelPendingSeek()
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        closeActivePfd()
        prepareInternal(uri, startPositionMs = 0L, playWhenReady = true, isReplay = true)
    }

    override fun pause() {
        if (released) return
        desiredPlayWhenReady = false
        pauseAfterInitialStart = false
        audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
        if (runCatching { mediaPlayer.isPlaying }.getOrDefault(false)) {
            runCatching { mediaPlayer.pause() }
        }
        _state.update { it.copy(isPlaying = false) }
    }

    override fun stop() {
        if (released) return
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        isPreparing = false
        cancelPendingSeek()
        desiredPlayWhenReady = false
        audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        closeActivePfd()
        _state.update { it.copy(playbackState = VideoPlaybackState.IDLE, isPlaying = false) }
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        val clamped = positionMs.coerceAtLeast(0L)
        cancelPendingSeek()
        lastKnownPositionMs = clamped
        if (durationMs > 0L && playbackState == VideoPlaybackState.ENDED) {
            if (!isPreparing) {
                currentMediaUri?.let { prepareInternal(it, clamped, desiredPlayWhenReady) }
            }
            return
        }
        runCatching { mediaPlayer.setTime(clamped, /* fast = */ true) }
            .onFailure { runCatching { mediaPlayer.time = clamped } }
        recordPlaybackLog("seek", positionMs = clamped, durationMs = durationMs)
        _state.update { it.copy(currentPositionMs = clamped) }
    }

    override fun setFastSeekMode(enabled: Boolean) {
        if (released) return
        fastSeekModeEnabled = enabled
    }

    override suspend fun seekToAndAwaitComplete(positionMs: Long, timeoutMs: Long): Boolean {
        if (released) return false
        val clamped = positionMs.coerceAtLeast(0L)
        val startPos = currentPositionMs
        if (kotlin.math.abs(clamped - startPos) < 50L) {
            return true
        }
        cancelPendingSeek()
        val deferred = CompletableDeferred<Boolean>()
        pendingSeekStartPosMs = startPos
        pendingSeekTargetMs = clamped
        pendingSeekCompletion = deferred
        lastKnownPositionMs = clamped
        _state.update { it.copy(currentPositionMs = clamped) }
        return try {
            val dur = durationMs
            if (fastSeekModeEnabled) {
                if (dur > 0L) {
                    val fraction = (clamped.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    runCatching { mediaPlayer.setPosition(fraction, /* fast = */ true) }
                } else {
                    runCatching { mediaPlayer.setTime(clamped, /* fast = */ true) }
                }
            } else {
                runCatching { mediaPlayer.setTime(clamped, /* fast = */ true) }
                    .onFailure { runCatching { mediaPlayer.time = clamped } }
            }
            withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
        } finally {
            if (pendingSeekCompletion === deferred) {
                pendingSeekCompletion = null
                pendingSeekTargetMs = -1L
            }
        }
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        val clamped = speed.coerceIn(0.25f, 8.0f)
        playbackSpeedValue = clamped
        runCatching { mediaPlayer.rate = clamped }
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    override fun setMuted(muted: Boolean) {
        if (released) return
        isMutedValue = muted
        applyEffectiveVolume()
        _state.update { it.copy(isMuted = muted) }
    }

    override fun setVolume(volume: Float) {
        if (released) return
        val clamped = volume.coerceIn(0f, 1f)
        volumeValue = clamped
        applyEffectiveVolume()
        _state.update { it.copy(volume = clamped) }
    }

    override fun selectAudioTrack(trackKey: String?) {
        if (released) return
        selectedAudioKeyValue = trackKey
        VlcMediaAndSubtitleHelper.applySelectedAudioTrack(mediaPlayer, trackKey, _state.value.audioTracks)
    }

    override fun selectSubtitleTrack(disabled: Boolean, trackKey: String?) {
        if (released) return
        subtitleDisabledValue = disabled
        selectedSubtitleKeyValue = if (disabled) null else trackKey
        VlcMediaAndSubtitleHelper.applySelectedSubtitleTrack(
            mediaPlayer = mediaPlayer,
            subtitleDisabled = subtitleDisabledValue,
            selectedSubtitleKey = selectedSubtitleKeyValue,
            available = _state.value.subtitleTracks
        )
    }

    override fun addExternalSubtitle(uri: Uri?, videoId: Long, reloadCurrentMedia: Boolean) {
        if (released) return
        if (uri != null && !UrlValidator.isLocalMediaUri(uri.toString())) return
        externalSubtitleUri = uri
        externalSubtitleVideoId = videoId
        if (uri != null) {
            subtitleDisabledValue = false
            selectedSubtitleKeyValue = "external"
        }
        if (reloadCurrentMedia && uri != null && currentMediaUri != null) {
            subtitleSlaveJob?.cancel()
            subtitleSlaveJob = engineScope.launch {
                val cachedSubUri = withContext(Dispatchers.IO) {
                    VlcMediaAndSubtitleHelper.copySubtitleToCacheUri(appContext, uri, videoId)
                }
                if (!released && cachedSubUri != null) {
                    runCatching { mediaPlayer.addSlave(IMedia.Slave.Type.Subtitle, cachedSubUri, true) }
                    refreshTracksAndEmit()
                }
            }
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long, reloadIfExternalActive: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        subtitleDelayMsValue = clamped
        runCatching { mediaPlayer.spuDelay = clamped * 1_000L }
        _state.update { it.copy(subtitleDelayMs = clamped) }
    }

    override fun setAudioDelayMs(delayMs: Long, flushPipeline: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-3_000L, 3_000L)
        audioDelayMsValue = clamped
        runCatching { mediaPlayer.audioDelay = clamped * 1_000L }
        _state.update { it.copy(audioDelayMs = clamped) }
    }

    override fun setSubtitleStyle(style: SubtitleStyleSettings) {
        if (released || style == subtitleStyleValue) return
        subtitleStyleValue = style
        val mediaUri = currentMediaUri ?: return
        rebuildVlcEngineInstance(mediaUri, currentPositionMs, desiredPlayWhenReady)
    }

    override fun setAspectRatio(mode: VideoAspectRatioMode) {
        aspectRatioModeValue = mode
        _state.update { it.copy(aspectRatioMode = mode) }
        if (lastAppliedAspectRatio != mode) {
            VlcMediaAndSubtitleHelper.applyAspectRatio(mediaPlayer, mode)
            lastAppliedAspectRatio = mode
        }
    }

    override fun setMirrored(mirrored: Boolean) {
        isMirroredValue = mirrored
        attachedLayoutRef?.get()?.let {
            VlcMediaAndSubtitleHelper.applyMirrorToLayout(it, mirrored)
            lastAppliedMirror = mirrored
        }
    }

    override fun setDecoderMode(mode: VideoDecoderMode) {
        if (released || mode == activeDecoderMode) return
        val resumePos = currentPositionMs
        val resumePlay = desiredPlayWhenReady
        activeDecoderMode = mode
        _state.update { it.copy(decoderMode = mode) }
        currentMediaUri?.let { prepareInternal(it, resumePos, resumePlay) }
    }

    override fun applyEqualizer(enabled: Boolean, bandLevelsMb: List<Int>, bassBoostStrength: Int) {
        eqEnabled = enabled
        eqBandsMb = bandLevelsMb
        eqBassBoostStrength = bassBoostStrength
        if (!released) {
            VlcMediaAndSubtitleHelper.applyEqualizer(mediaPlayer, eqEnabled, eqBandsMb, eqBassBoostStrength)
        }
    }

    override fun createVideoView(context: Context): View {
        val layout = VLCVideoLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.BLACK)
        }
        attachedLayoutRef = WeakReference(layout)
        if (!released) attachPlayerToLayout(layout)
        VlcMediaAndSubtitleHelper.applyMirrorToLayout(layout, isMirroredValue)
        return layout
    }

    override fun updateVideoView(view: View) {
        val layout = view as? VLCVideoLayout ?: return
        val previous = attachedLayoutRef?.get()
        attachedLayoutRef = WeakReference(layout)
        val reattached = !released && previous !== layout
        if (reattached) {
            attachPlayerToLayout(layout)
            lastAppliedAspectRatio = null
            lastAppliedMirror = null
        }
        if (lastAppliedAspectRatio != aspectRatioModeValue) {
            VlcMediaAndSubtitleHelper.applyAspectRatio(mediaPlayer, aspectRatioModeValue)
            lastAppliedAspectRatio = aspectRatioModeValue
        }
        if (lastAppliedMirror != isMirroredValue) {
            VlcMediaAndSubtitleHelper.applyMirrorToLayout(layout, isMirroredValue)
            lastAppliedMirror = isMirroredValue
        }
    }

    override fun release() {
        if (released) return
        val pos = currentPositionMs
        val dur = durationMs
        released = true
        isPreparing = false
        recordPlaybackLog("release", positionMs = pos, durationMs = dur)
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        cancelPendingSeek()
        engineScope.cancel()
        _events.close()
        audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
        releaseVlcInstances()
        attachedLayoutRef = null
    }

    private fun cancelPendingSeek() {
        pendingSeekCompletion?.complete(false)
        pendingSeekCompletion = null
        pendingSeekTargetMs = -1L
    }

    private fun isStalePreSeekEvent(reportedPosMs: Long): Boolean {
        val target = pendingSeekTargetMs
        if (pendingSeekCompletion == null || target < 0L) return false
        val start = pendingSeekStartPosMs
        val seekDistance = kotlin.math.abs(target - start)
        if (seekDistance < 250L) return false
        val distToStart = kotlin.math.abs(reportedPosMs - start)
        val distToTarget = kotlin.math.abs(reportedPosMs - target)
        return distToStart <= 300L && distToTarget > 1_200L && distToStart < distToTarget
    }

    private fun rebuildVlcEngineInstance(mediaUri: Uri, resumePos: Long, resumePlay: Boolean) {
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        cancelPendingSeek()
        val layout = attachedLayoutRef?.get()
        releaseVlcInstances()

        libVLC = VlcMediaAndSubtitleHelper.buildLibVlc(appContext, subtitleStyleValue)
        mediaPlayer = MediaPlayer(libVLC)
        mediaPlayer.setEventListener(vlcEventListener)
        lastAppliedAspectRatio = null
        lastAppliedMirror = null
        if (layout != null) {
            attachPlayerToLayout(layout)
            VlcMediaAndSubtitleHelper.applyMirrorToLayout(layout, isMirroredValue)
            lastAppliedMirror = isMirroredValue
        }
        prepareInternal(mediaUri, resumePos, resumePlay)
    }

    private fun releaseVlcInstances() {
        runCatching { mediaPlayer.setEventListener(null) }
        runCatching { mediaPlayer.detachViews() }
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        runCatching { mediaPlayer.release() }
        closeActivePfd()
        runCatching { libVLC.release() }
    }

    private fun handleVlcEvent(event: MediaPlayer.Event) {
        when (event.type) {
            MediaPlayer.Event.Opening -> {
                _state.update { it.copy(playbackState = VideoPlaybackState.BUFFERING, lastError = null) }
                emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.BUFFERING, false))
            }

            MediaPlayer.Event.Buffering -> {
                val mapped = if (event.buffering < 100f) VideoPlaybackState.BUFFERING else VideoPlaybackState.READY
                _state.update { it.copy(playbackState = mapped) }
                emitEvent(VideoEngineEvent.StateChanged(mapped, isPlaying))
            }

            MediaPlayer.Event.Playing -> handlePlayingEvent()

            MediaPlayer.Event.Paused -> {
                _state.update {
                    it.copy(playbackState = VideoPlaybackState.READY, isPlaying = false, currentPositionMs = currentPositionMs)
                }
                emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, false))
            }

            MediaPlayer.Event.Stopped -> {
                cancelPendingSeek()
                _state.update { it.copy(playbackState = VideoPlaybackState.IDLE, isPlaying = false) }
                emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.IDLE, false))
            }

            MediaPlayer.Event.EndReached -> {
                cancelPendingSeek()
                desiredPlayWhenReady = false
                audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
                recordPlaybackLog("ended", positionMs = currentPositionMs, durationMs = durationMs)
                _state.update { it.copy(playbackState = VideoPlaybackState.ENDED, isPlaying = false) }
                emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.ENDED, false))
                emitEvent(VideoEngineEvent.Ended)
            }

            MediaPlayer.Event.EncounteredError -> {
                cancelPendingSeek()
                desiredPlayWhenReady = false
                audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
                emitError(VideoEngineError("VLC playback error", fallbackReason = EngineFallbackReason.OTHER_ERROR))
            }

            MediaPlayer.Event.SeekableChanged -> _state.update { it.copy(isSeekable = event.seekable) }

            MediaPlayer.Event.LengthChanged -> {
                val len = event.lengthChanged.coerceAtLeast(0L)
                if (len > 0L) {
                    lastKnownDurationMs = len
                    _state.update { it.copy(durationMs = len) }
                }
            }

            MediaPlayer.Event.TimeChanged -> {
                val t = event.timeChanged.coerceAtLeast(0L)
                if (isStalePreSeekEvent(t)) return
                lastKnownPositionMs = t
                _state.update { it.copy(currentPositionMs = t) }
                pendingSeekCompletion?.complete(true)
            }

            MediaPlayer.Event.PositionChanged -> {
                val dur = durationMs
                if (dur > 0L) {
                    val posMs = (event.positionChanged.coerceIn(0f, 1f) * dur).toLong().coerceAtLeast(0L)
                    if (isStalePreSeekEvent(posMs)) return
                    lastKnownPositionMs = posMs
                    _state.update { it.copy(currentPositionMs = posMs) }
                }
                pendingSeekCompletion?.complete(true)
            }

            MediaPlayer.Event.Vout,
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESDeleted,
            MediaPlayer.Event.ESSelected -> {
                attachedLayoutRef?.get()?.let { VlcMediaAndSubtitleHelper.applyMirrorToLayout(it, isMirroredValue) }
                refreshVideoSizeAndEmit()
                refreshTracksAndEmit()
            }
        }
    }

    private fun handlePlayingEvent() {
        applyPlaybackParameters()
        val seekTarget = pendingStartSeekMs
        if (seekTarget > 0L) {
            pendingStartSeekMs = 0L
            val current = runCatching { mediaPlayer.time }.getOrDefault(0L)
            if (kotlin.math.abs(current - seekTarget) > 750L) {
                runCatching { mediaPlayer.time = seekTarget }
            }
        }
        if (pauseAfterInitialStart) {
            pauseAfterInitialStart = false
            desiredPlayWhenReady = false
            runCatching { mediaPlayer.pause() }
            audioFocusHelper.abandonAudioFocusAndUnregisterNoisy()
            _state.update {
                it.copy(
                    playbackState = VideoPlaybackState.READY,
                    isPlaying = false,
                    durationMs = durationMs,
                    isSeekable = isSeekable
                )
            }
            emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, false))
            return
        }

        attachedLayoutRef?.get()?.let { VlcMediaAndSubtitleHelper.applyMirrorToLayout(it, isMirroredValue) }
        refreshVideoSizeAndEmit()
        refreshTracksAndEmit()

        _state.update {
            it.copy(
                playbackState = VideoPlaybackState.READY,
                isPlaying = true,
                durationMs = durationMs,
                currentPositionMs = currentPositionMs,
                isSeekable = isSeekable,
                lastError = null
            )
        }
        emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, true))
    }

    private fun refreshVideoSizeAndEmit() {
        val track = runCatching { mediaPlayer.currentVideoTrack }.getOrNull() ?: return
        if (lastCodecName == null && !track.codec.isNullOrBlank()) {
            lastCodecName = track.codec
        }
        if (track.width > 0 && track.height > 0) {
            val info = VideoSizeInfo(track.width, track.height)
            if (_state.value.videoSize != info) {
                _state.update { it.copy(videoSize = info) }
                emitEvent(VideoEngineEvent.VideoSizeChanged(info))
            }
        }
    }

    private fun refreshTracksAndEmit() {
        val audioList = VlcMediaAndSubtitleHelper.extractAudioTracks(mediaPlayer)
        val subList = VlcMediaAndSubtitleHelper.extractSubtitleTracks(mediaPlayer)
        VlcMediaAndSubtitleHelper.applySelectedAudioTrack(mediaPlayer, selectedAudioKeyValue, audioList)
        VlcMediaAndSubtitleHelper.applySelectedSubtitleTrack(
            mediaPlayer = mediaPlayer,
            subtitleDisabled = subtitleDisabledValue,
            selectedSubtitleKey = selectedSubtitleKeyValue,
            available = subList
        )
        val prev = _state.value
        if (prev.audioTracks != audioList || prev.subtitleTracks != subList) {
            _state.update { it.copy(audioTracks = audioList, subtitleTracks = subList) }
            emitEvent(VideoEngineEvent.TracksChanged(audioList, subList))
        }
    }

    private fun applyPlaybackParameters() {
        runCatching { mediaPlayer.rate = playbackSpeedValue }
        applyEffectiveVolume()
        runCatching { mediaPlayer.audioDelay = audioDelayMsValue * 1_000L }
        runCatching { mediaPlayer.spuDelay = subtitleDelayMsValue * 1_000L }
        VlcMediaAndSubtitleHelper.applyAspectRatio(mediaPlayer, aspectRatioModeValue)
        lastAppliedAspectRatio = aspectRatioModeValue
        VlcMediaAndSubtitleHelper.applyEqualizer(mediaPlayer, eqEnabled, eqBandsMb, eqBassBoostStrength)
    }

    private fun applyEffectiveVolume() {
        VlcMediaAndSubtitleHelper.applyEffectiveVolume(mediaPlayer, isMutedValue, isDucked, volumeValue)
    }

    private fun attachPlayerToLayout(layout: VLCVideoLayout) {
        runCatching { mediaPlayer.detachViews() }
        runCatching { mediaPlayer.attachViews(layout, null, true, true) }
    }

    private fun emitError(err: VideoEngineError) {
        val errorLabel = err.cause?.javaClass?.simpleName ?: err.fallbackReason.name
        recordPlaybackLog(
            event = "error",
            errorName = errorLabel,
            positionMs = currentPositionMs,
            durationMs = durationMs
        )
        _state.update {
            it.copy(playbackState = VideoPlaybackState.ERROR, isPlaying = false, lastError = err)
        }
        emitEvent(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
        emitEvent(VideoEngineEvent.Error(err))
    }

    private fun emitEvent(event: VideoEngineEvent) {
        if (released) return
        _events.trySend(event)
    }

    private fun recordPlaybackLog(
        event: String,
        errorName: String? = null,
        positionMs: Long = -1L,
        durationMs: Long = -1L
    ) {
        LocalPlaybackLog.record(
            context = appContext,
            engine = "VLC",
            event = event,
            errorName = errorName,
            positionMs = positionMs,
            durationMs = durationMs,
            extension = LocalPlaybackLog.extractSafeExtension(currentMediaUri),
            codec = lastCodecName
        )
    }

    private fun closeActivePfd() {
        val pfd = activePfd
        activePfd = null
        if (pfd != null) runCatching { pfd.close() }
    }
}

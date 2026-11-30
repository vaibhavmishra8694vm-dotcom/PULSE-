package com.vgm.player.ui.videos.player.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.vgm.player.domain.model.SubtitleBackgroundOption
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoAudioTrackOption
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.domain.model.isNetworkStreamUri
import com.vgm.player.security.BoundedFileReader
import com.vgm.player.security.UrlValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.math.roundToInt

/**
 * libVLC 3.x implementation of [VideoEngine].
 *
 * Encapsulates:
 * - Offline local file & Scoped Storage `content://` playback via [ParcelFileDescriptor]
 * - [VLCVideoLayout] rendering with TextureView for smooth Compose embedding & horizontal mirror
 * - Hardware (MediaCodec) and forced software decoder switching at the exact position
 * - Real-time microsecond audio & subtitle delay, embedded + external subtitles (ASS/SSA/SRT/VTT)
 * - Global subtitle styling (size, color, background opacity, bottom margin)
 * - Built-in 10-band [MediaPlayer.Equalizer] mapped from VGM Player's 5-band EQ & Bass Boost
 * - Proper Android AudioFocus & headphone unplug (`ACTION_AUDIO_BECOMING_NOISY`) handling
 */
class VlcVideoEngine(
    context: Context,
    initialDecoderMode: VideoDecoderMode = VideoDecoderMode.HW,
    initialAudioDelayMs: Long = 0L
) : VideoEngine {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var released = false
    private var activeDecoderMode: VideoDecoderMode = initialDecoderMode
    private var subtitleStyleValue: SubtitleStyleSettings = SubtitleStyleSettings()

    private var libVLC: LibVLC = buildLibVlc(subtitleStyleValue)
    private var mediaPlayer: MediaPlayer = buildMediaPlayer(libVLC)
    private var activePfd: ParcelFileDescriptor? = null
    private var attachedLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var prepareJob: Job? = null
    private var subtitleSlaveJob: Job? = null

    private var currentMediaUri: Uri? = null
    private var currentMediaId: String? = null
    private var currentAllowNetworkStream: Boolean = false
    private var currentAllowInsecureHttp: Boolean = false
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
    private var isMirroredValue: Boolean = false

    private var eqEnabled: Boolean = false
    private var eqBandsMb: List<Int> = emptyList()
    private var eqBassBoostStrength: Int = 0

    @Volatile
    private var desiredPlayWhenReady: Boolean = false
    @Volatile
    private var pendingStartSeekMs: Long = 0L
    @Volatile
    private var pauseAfterInitialStart: Boolean = false
    @Volatile
    private var lastKnownPositionMs: Long = 0L
    @Volatile
    private var lastKnownDurationMs: Long = 0L

    private var noisyReceiverRegistered = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(
        VideoEngineState(
            decoderMode = initialDecoderMode,
            audioDelayMs = audioDelayMsValue,
            audioSessionId = null
        )
    )
    override val state: StateFlow<VideoEngineState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<VideoEngineEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<VideoEngineEvent> = _events.asSharedFlow()

    override val engineType: EngineType = EngineType.VLC
    override val supportsEqualizer: Boolean = true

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

    override val playbackState: VideoPlaybackState
        get() = _state.value.playbackState

    override val audioTracks: List<VideoAudioTrackOption>
        get() = _state.value.audioTracks

    override val subtitleTracks: List<VideoSubtitleTrackOption>
        get() = _state.value.subtitleTracks

    override val videoSize: VideoSizeInfo
        get() = _state.value.videoSize

    override val audioSessionId: Int? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                isDucked = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                isDucked = true
                applyEffectiveVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isDucked) {
                    isDucked = false
                    applyEffectiveVolume()
                }
            }
        }
    }

    private val vlcEventListener = MediaPlayer.EventListener { event ->
        if (released) return@EventListener
        engineScope.launch {
            if (released) return@launch
            handleVlcEvent(event)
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
        allowInsecureHttp: Boolean
    ) {
        if (released) return
        if (!UrlValidator.canEngineOpenUri(
                uriString = uri.toString(),
                allowNetworkStream = allowNetworkStream,
                allowInsecureHttp = allowInsecureHttp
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
            _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
            _events.tryEmit(VideoEngineEvent.Error(blockedError))
            return
        }
        currentMediaUri = uri
        currentMediaId = mediaId ?: uri.toString()
        currentAllowNetworkStream = allowNetworkStream
        currentAllowInsecureHttp = allowInsecureHttp
        prepareInternal(uri, startPositionMs.coerceAtLeast(0L), playWhenReady)
    }

    private fun prepareInternal(
        uri: Uri,
        startPositionMs: Long,
        playWhenReady: Boolean
    ) {
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        desiredPlayWhenReady = playWhenReady
        pendingStartSeekMs = startPositionMs
        pauseAfterInitialStart = !playWhenReady
        lastKnownPositionMs = startPositionMs
        lastKnownDurationMs = 0L

        val extSub = externalSubtitleUri
        val extSubVid = externalSubtitleVideoId
        val decMode = activeDecoderMode

        prepareJob = engineScope.launch {
            if (released) return@launch
            _state.update {
                it.copy(
                    playbackState = VideoPlaybackState.BUFFERING,
                    currentPositionMs = startPositionMs,
                    lastError = null
                )
            }

            val isNetworkStream = isNetworkStreamUri(uri.toString())

            // Open file descriptor & prepare cached subtitle file off the main thread
            val openResult = withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = when {
                        isNetworkStream || "file".equals(uri.scheme, ignoreCase = true) -> null
                        else -> appContext.contentResolver.openFileDescriptor(uri, "r")
                            ?: throw java.io.FileNotFoundException("Cannot open video URI: $uri")
                    }
                    val cachedSubUri = extSub?.let { copySubtitleToCacheUri(it, extSubVid) }
                    Pair(pfd, cachedSubUri)
                }
            }

            if (released) {
                openResult.getOrNull()?.first?.let { runCatching { it.close() } }
                return@launch
            }

            val (newPfd, cachedSubUri) = openResult.getOrElse { throwable ->
                val reason = if (throwable is java.io.FileNotFoundException) {
                    EngineFallbackReason.FILE_NOT_FOUND
                } else {
                    EngineFallbackReason.OTHER_ERROR
                }
                val err = VideoEngineError(
                    message = throwable.localizedMessage ?: "Unable to open media",
                    cause = throwable,
                    fallbackReason = reason
                )
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.ERROR,
                        isPlaying = false,
                        lastError = err
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
                _events.tryEmit(VideoEngineEvent.Error(err))
                return@launch
            }

            // Stop previous media before closing previous ParcelFileDescriptor
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.media = null }
            closeActivePfd()
            activePfd = newPfd

            val media = try {
                when {
                    newPfd != null -> Media(libVLC, newPfd.fileDescriptor)
                    isNetworkStream -> Media(libVLC, uri)
                    else -> {
                        val path = uri.path ?: uri.toString()
                        Media(libVLC, path)
                    }
                }
            } catch (t: Throwable) {
                closeActivePfd()
                val err = VideoEngineError(
                    message = t.localizedMessage ?: "Failed to create VLC media",
                    cause = t
                )
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.ERROR,
                        isPlaying = false,
                        lastError = err
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
                _events.tryEmit(VideoEngineEvent.Error(err))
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

            applyAspectRatioToPlayer()
            applySpeedAndVolumeToPlayer()
            applyDelaysToPlayer()
            applyEqualizerToPlayer()

            if (cachedSubUri != null) {
                runCatching {
                    mediaPlayer.addSlave(IMedia.Slave.Type.Subtitle, cachedSubUri, !subtitleDisabledValue)
                }
            }

            if (playWhenReady) {
                requestAudioFocusAndRegisterNoisy()
            }
            mediaPlayer.play()
        }
    }

    override fun play() {
        if (released) return
        desiredPlayWhenReady = true
        pauseAfterInitialStart = false
        requestAudioFocusAndRegisterNoisy()
        if (playbackState == VideoPlaybackState.ENDED) {
            val uri = currentMediaUri
            if (uri != null) {
                prepareInternal(uri, 0L, true)
                return
            }
        }
        runCatching { mediaPlayer.play() }
    }

    override fun pause() {
        if (released) return
        desiredPlayWhenReady = false
        pauseAfterInitialStart = false
        abandonAudioFocusAndUnregisterNoisy()
        if (runCatching { mediaPlayer.isPlaying }.getOrDefault(false)) {
            runCatching { mediaPlayer.pause() }
        }
        _state.update { it.copy(isPlaying = false) }
    }

    override fun stop() {
        if (released) return
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        desiredPlayWhenReady = false
        abandonAudioFocusAndUnregisterNoisy()
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        closeActivePfd()
        _state.update {
            it.copy(
                playbackState = VideoPlaybackState.IDLE,
                isPlaying = false
            )
        }
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        val dur = durationMs
        if (dur > 0L && playbackState == VideoPlaybackState.ENDED) {
            val uri = currentMediaUri
            if (uri != null) {
                prepareInternal(uri, clamped, desiredPlayWhenReady)
                return
            }
        }
        runCatching { mediaPlayer.time = clamped }
        _state.update { it.copy(currentPositionMs = clamped) }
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
        applySelectedAudioTrack()
    }

    override fun selectSubtitleTrack(disabled: Boolean, trackKey: String?) {
        if (released) return
        subtitleDisabledValue = disabled
        selectedSubtitleKeyValue = if (disabled) null else trackKey
        applySelectedSubtitleTrack()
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
        if (reloadCurrentMedia && uri != null && currentMediaUri != null) {
            subtitleSlaveJob?.cancel()
            subtitleSlaveJob = engineScope.launch {
                val cachedSubUri = withContext(Dispatchers.IO) {
                    copySubtitleToCacheUri(uri, videoId)
                }
                if (!released && cachedSubUri != null) {
                    runCatching {
                        mediaPlayer.addSlave(IMedia.Slave.Type.Subtitle, cachedSubUri, true)
                    }
                    refreshTracksAndEmit()
                }
            }
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long, reloadIfExternalActive: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        subtitleDelayMsValue = clamped
        // libVLC uses microseconds for spuDelay
        runCatching { mediaPlayer.spuDelay = clamped * 1_000L }
        _state.update { it.copy(subtitleDelayMs = clamped) }
    }

    override fun setAudioDelayMs(delayMs: Long, flushPipeline: Boolean) {
        if (released) return
        val clamped = delayMs.coerceIn(-3_000L, 3_000L)
        audioDelayMsValue = clamped
        // libVLC uses microseconds for audioDelay
        runCatching { mediaPlayer.audioDelay = clamped * 1_000L }
        _state.update { it.copy(audioDelayMs = clamped) }
    }

    override fun setSubtitleStyle(style: SubtitleStyleSettings) {
        if (released || style == subtitleStyleValue) return
        subtitleStyleValue = style
        // Rebuild LibVLC instance with updated freetype subtitle styling if media is already loaded
        val mediaUri = currentMediaUri ?: return
        val resumePos = currentPositionMs
        val resumePlay = desiredPlayWhenReady
        rebuildVlcEngineInstance(mediaUri, resumePos, resumePlay)
    }

    override fun setAspectRatio(mode: VideoAspectRatioMode) {
        aspectRatioModeValue = mode
        _state.update { it.copy(aspectRatioMode = mode) }
        applyAspectRatioToPlayer()
    }

    override fun setMirrored(mirrored: Boolean) {
        isMirroredValue = mirrored
        attachedLayoutRef?.get()?.let { applyMirrorToLayout(it) }
    }

    override fun setDecoderMode(mode: VideoDecoderMode) {
        if (released || mode == activeDecoderMode) return
        val resumePos = currentPositionMs
        val resumePlay = desiredPlayWhenReady
        val mediaUri = currentMediaUri
        activeDecoderMode = mode
        _state.update { it.copy(decoderMode = mode) }
        if (mediaUri != null) {
            prepareInternal(mediaUri, resumePos, resumePlay)
        }
    }

    override fun applyEqualizer(
        enabled: Boolean,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int
    ) {
        eqEnabled = enabled
        eqBandsMb = bandLevelsMb
        eqBassBoostStrength = bassBoostStrength
        if (!released) {
            applyEqualizerToPlayer()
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
        if (!released) {
            attachPlayerToLayout(layout)
        }
        applyMirrorToLayout(layout)
        return layout
    }

    override fun updateVideoView(view: View) {
        val layout = view as? VLCVideoLayout ?: return
        val previous = attachedLayoutRef?.get()
        attachedLayoutRef = WeakReference(layout)
        if (!released && previous !== layout) {
            attachPlayerToLayout(layout)
        }
        applyAspectRatioToPlayer()
        applyMirrorToLayout(layout)
    }

    override fun release() {
        if (released) return
        released = true
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        engineScope.cancel()
        abandonAudioFocusAndUnregisterNoisy()
        runCatching { mediaPlayer.setEventListener(null) }
        runCatching { mediaPlayer.detachViews() }
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        runCatching { mediaPlayer.release() }
        closeActivePfd()
        runCatching { libVLC.release() }
        attachedLayoutRef = null
    }

    private fun rebuildVlcEngineInstance(
        mediaUri: Uri,
        resumePos: Long,
        resumePlay: Boolean
    ) {
        prepareJob?.cancel()
        subtitleSlaveJob?.cancel()
        val layout = attachedLayoutRef?.get()

        runCatching { mediaPlayer.setEventListener(null) }
        runCatching { mediaPlayer.detachViews() }
        runCatching { mediaPlayer.stop() }
        runCatching { mediaPlayer.media = null }
        runCatching { mediaPlayer.release() }
        closeActivePfd()
        runCatching { libVLC.release() }

        libVLC = buildLibVlc(subtitleStyleValue)
        mediaPlayer = buildMediaPlayer(libVLC)
        mediaPlayer.setEventListener(vlcEventListener)
        if (layout != null) {
            attachPlayerToLayout(layout)
            applyMirrorToLayout(layout)
        }
        prepareInternal(mediaUri, resumePos, resumePlay)
    }

    private fun handleVlcEvent(event: MediaPlayer.Event) {
        when (event.type) {
            MediaPlayer.Event.Opening -> {
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.BUFFERING,
                        lastError = null
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.BUFFERING, false))
            }

            MediaPlayer.Event.Buffering -> {
                val pct = event.buffering
                val mapped = if (pct < 100f) VideoPlaybackState.BUFFERING else VideoPlaybackState.READY
                _state.update { it.copy(playbackState = mapped) }
                _events.tryEmit(VideoEngineEvent.StateChanged(mapped, isPlaying))
            }

            MediaPlayer.Event.Playing -> {
                applySpeedAndVolumeToPlayer()
                applyDelaysToPlayer()
                applyAspectRatioToPlayer()
                applyEqualizerToPlayer()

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
                    abandonAudioFocusAndUnregisterNoisy()
                    _state.update {
                        it.copy(
                            playbackState = VideoPlaybackState.READY,
                            isPlaying = false,
                            durationMs = durationMs,
                            isSeekable = isSeekable
                        )
                    }
                    _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, false))
                    return
                }

                attachedLayoutRef?.get()?.let { applyMirrorToLayout(it) }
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
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, true))
            }

            MediaPlayer.Event.Paused -> {
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.READY,
                        isPlaying = false,
                        currentPositionMs = currentPositionMs
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, false))
            }

            MediaPlayer.Event.Stopped -> {
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.IDLE,
                        isPlaying = false
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.IDLE, false))
            }

            MediaPlayer.Event.EndReached -> {
                desiredPlayWhenReady = false
                abandonAudioFocusAndUnregisterNoisy()
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.ENDED,
                        isPlaying = false
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.ENDED, false))
                _events.tryEmit(VideoEngineEvent.Ended)
            }

            MediaPlayer.Event.EncounteredError -> {
                desiredPlayWhenReady = false
                abandonAudioFocusAndUnregisterNoisy()
                val err = VideoEngineError(
                    message = "VLC playback error",
                    fallbackReason = EngineFallbackReason.OTHER_ERROR
                )
                _state.update {
                    it.copy(
                        playbackState = VideoPlaybackState.ERROR,
                        isPlaying = false,
                        lastError = err
                    )
                }
                _events.tryEmit(VideoEngineEvent.StateChanged(VideoPlaybackState.ERROR, false))
                _events.tryEmit(VideoEngineEvent.Error(err))
            }

            MediaPlayer.Event.SeekableChanged -> {
                _state.update { it.copy(isSeekable = event.seekable) }
            }

            MediaPlayer.Event.LengthChanged -> {
                val len = event.lengthChanged.coerceAtLeast(0L)
                if (len > 0L) {
                    lastKnownDurationMs = len
                    _state.update { it.copy(durationMs = len) }
                }
            }

            MediaPlayer.Event.TimeChanged -> {
                val t = event.timeChanged.coerceAtLeast(0L)
                lastKnownPositionMs = t
                _state.update { it.copy(currentPositionMs = t) }
            }

            MediaPlayer.Event.Vout,
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESDeleted,
            MediaPlayer.Event.ESSelected -> {
                attachedLayoutRef?.get()?.let { applyMirrorToLayout(it) }
                refreshVideoSizeAndEmit()
                refreshTracksAndEmit()
            }
        }
    }

    private fun refreshVideoSizeAndEmit() {
        val track = runCatching { mediaPlayer.currentVideoTrack }.getOrNull() ?: return
        val width = track.width
        val height = track.height
        if (width > 0 && height > 0) {
            val info = VideoSizeInfo(width, height)
            if (_state.value.videoSize != info) {
                _state.update { it.copy(videoSize = info) }
                _events.tryEmit(VideoEngineEvent.VideoSizeChanged(info))
            }
        }
    }

    private fun refreshTracksAndEmit() {
        val rawAudio = runCatching { mediaPlayer.audioTracks }.getOrNull().orEmpty()
        val audioList = rawAudio
            .filter { it.id >= 0 }
            .mapIndexed { idx, desc ->
                VideoAudioTrackOption(
                    key = desc.id.toString(),
                    label = desc.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${idx + 1}",
                    language = null,
                    channelCount = 0,
                    groupIndex = idx,
                    trackIndex = desc.id
                )
            }

        val rawSubs = runCatching { mediaPlayer.spuTracks }.getOrNull().orEmpty()
        val subList = rawSubs
            .filter { it.id >= 0 }
            .mapIndexed { idx, desc ->
                VideoSubtitleTrackOption(
                    key = desc.id.toString(),
                    label = desc.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${idx + 1}",
                    language = null,
                    groupIndex = idx,
                    trackIndex = desc.id,
                    isExternal = desc.name?.contains("external", ignoreCase = true) == true
                )
            }

        applySelectedAudioTrack(audioList)
        applySelectedSubtitleTrack(subList)

        val prev = _state.value
        if (prev.audioTracks != audioList || prev.subtitleTracks != subList) {
            _state.update {
                it.copy(
                    audioTracks = audioList,
                    subtitleTracks = subList
                )
            }
            _events.tryEmit(VideoEngineEvent.TracksChanged(audioList, subList))
        }
    }

    private fun applySelectedAudioTrack(available: List<VideoAudioTrackOption> = _state.value.audioTracks) {
        val key = selectedAudioKeyValue ?: return
        val id = key.toIntOrNull() ?: return
        if (available.isEmpty() || available.any { it.trackIndex == id }) {
            if (runCatching { mediaPlayer.audioTrack }.getOrDefault(-1) != id) {
                runCatching { mediaPlayer.audioTrack = id }
            }
        }
    }

    private fun applySelectedSubtitleTrack(available: List<VideoSubtitleTrackOption> = _state.value.subtitleTracks) {
        if (subtitleDisabledValue) {
            if (runCatching { mediaPlayer.spuTrack }.getOrDefault(-1) != -1) {
                runCatching { mediaPlayer.spuTrack = -1 }
            }
            return
        }
        val key = selectedSubtitleKeyValue ?: return
        val targetId = if (key == "external") {
            available.lastOrNull()?.trackIndex
        } else {
            key.toIntOrNull()
        } ?: return

        if (available.isEmpty() || available.any { it.trackIndex == targetId }) {
            if (runCatching { mediaPlayer.spuTrack }.getOrDefault(-1) != targetId) {
                runCatching { mediaPlayer.spuTrack = targetId }
            }
        }
    }

    private fun applySpeedAndVolumeToPlayer() {
        runCatching { mediaPlayer.rate = playbackSpeedValue }
        applyEffectiveVolume()
    }

    private fun applyEffectiveVolume() {
        val targetPct = when {
            isMutedValue -> 0
            isDucked -> (volumeValue * 25f).roundToInt().coerceIn(0, 100)
            else -> (volumeValue * 100f).roundToInt().coerceIn(0, 100)
        }
        runCatching { mediaPlayer.volume = targetPct }
    }

    private fun applyDelaysToPlayer() {
        runCatching { mediaPlayer.audioDelay = audioDelayMsValue * 1_000L }
        runCatching { mediaPlayer.spuDelay = subtitleDelayMsValue * 1_000L }
    }

    private fun applyAspectRatioToPlayer() {
        val scaleType = when (aspectRatioModeValue) {
            VideoAspectRatioMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            VideoAspectRatioMode.FILL -> MediaPlayer.ScaleType.SURFACE_FILL
            VideoAspectRatioMode.ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            VideoAspectRatioMode.RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
            VideoAspectRatioMode.RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
            VideoAspectRatioMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
        }
        runCatching { mediaPlayer.videoScale = scaleType }
    }

    private fun applyEqualizerToPlayer() {
        if (!eqEnabled) {
            runCatching { mediaPlayer.setEqualizer(null) }
            return
        }
        runCatching {
            val vlcEq = MediaPlayer.Equalizer.create()
            val bandCount = MediaPlayer.Equalizer.getBandCount()
            // Map VGM's 5 bands (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz in millibels) + bassBoost (0..1000)
            // onto VLC's 10 bands (60, 170, 310, 600, 1k, 3k, 6k, 12k, 14k, 16k in dB [-20..20])
            val bassBoostDb = (eqBassBoostStrength.coerceIn(0, 1000) / 1000f) * 6.0f
            val fiveBandsDb = List(5) { idx ->
                val mb = eqBandsMb.getOrElse(idx) { 0 }
                (mb / 100f).coerceIn(-15f, 15f)
            }
            val tenBandValues = floatArrayOf(
                (fiveBandsDb[0] + bassBoostDb).coerceIn(-20f, 20f),
                (fiveBandsDb[0] * 0.5f + fiveBandsDb[1] * 0.5f + bassBoostDb * 0.6f).coerceIn(-20f, 20f),
                fiveBandsDb[1],
                (fiveBandsDb[1] * 0.5f + fiveBandsDb[2] * 0.5f).coerceIn(-20f, 20f),
                fiveBandsDb[2],
                fiveBandsDb[3],
                (fiveBandsDb[3] * 0.7f + fiveBandsDb[4] * 0.3f).coerceIn(-20f, 20f),
                (fiveBandsDb[3] * 0.3f + fiveBandsDb[4] * 0.7f).coerceIn(-20f, 20f),
                fiveBandsDb[4],
                fiveBandsDb[4]
            )
            vlcEq.preAmp = 0f
            for (i in 0 until minOf(bandCount, tenBandValues.size)) {
                vlcEq.setAmp(i, tenBandValues[i])
            }
            mediaPlayer.setEqualizer(vlcEq)
        }
    }

    private fun attachPlayerToLayout(layout: VLCVideoLayout) {
        runCatching { mediaPlayer.detachViews() }
        // TextureView=true ensures smooth Compose AndroidView clipping, PiP resizing, and horizontal mirroring
        runCatching { mediaPlayer.attachViews(layout, null, true, true) }
    }

    private fun applyMirrorToLayout(layout: VLCVideoLayout) {
        val targetScaleX = if (isMirroredValue) -1f else 1f
        val videoTexture = findFirstTextureView(layout)
        if (videoTexture != null) {
            if (videoTexture.scaleX != targetScaleX) {
                videoTexture.scaleX = targetScaleX
            }
            if (layout.scaleX != 1f) {
                layout.scaleX = 1f
            }
        } else if (layout.scaleX != targetScaleX) {
            layout.scaleX = targetScaleX
        }
    }

    private fun findFirstTextureView(root: View): TextureView? {
        if (root is TextureView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findFirstTextureView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun copySubtitleToCacheUri(uri: Uri, videoId: Long): Uri? {
        if (!UrlValidator.isLocalMediaUri(uri.toString())) {
            return null
        }
        if ("file".equals(uri.scheme, ignoreCase = true)) {
            val filePath = uri.path ?: return null
            val localFile = File(filePath)
            if (!localFile.exists() || !localFile.isFile || localFile.length() > BoundedFileReader.MAX_SUBTITLE_BYTES) {
                return null
            }
            return uri
        }
        return runCatching {
            val ext = resolveSubtitleExtension(uri)
            val cacheDir = File(appContext.cacheDir, "vlc_subtitles").apply { mkdirs() }
            val outFile = File(cacheDir, "sub_${videoId}_${System.currentTimeMillis()}.$ext")
            val copied = appContext.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    BoundedFileReader.copyStreamWithinLimit(
                        input = input,
                        output = output,
                        maxBytes = BoundedFileReader.MAX_SUBTITLE_BYTES
                    )
                }
            } ?: false
            if (!copied) {
                runCatching { outFile.delete() }
                return null
            }
            Uri.fromFile(outFile)
        }.getOrNull()
    }

    private fun resolveSubtitleExtension(uri: Uri): String {
        val displayName = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val rawName = displayName ?: uri.lastPathSegment.orEmpty()
        val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "srt", "vtt", "ass", "ssa", "sub" -> ext
            else -> "srt"
        }
    }

    private fun buildLibVlc(style: SubtitleStyleSettings): LibVLC {
        val bgOpacity = when (style.background) {
            SubtitleBackgroundOption.SEMI_TRANSPARENT -> 140
            SubtitleBackgroundOption.SOLID_BLACK -> 255
            SubtitleBackgroundOption.NONE -> 0
        }
        val textColorRgb = style.textColor.argb and 0x00FFFFFF
        val options = arrayListOf(
            "--no-metadata-network-access",
            "--no-sub-autodetect-file",
            "--no-playlist-autostart",
            "--no-auto-preparse",
            "--audio-time-stretch",
            "--freetype-fontsize=${style.textSizeSp.roundToInt().coerceIn(12, 36)}",
            "--freetype-color=$textColorRgb",
            "--freetype-background-opacity=$bgOpacity",
            "--freetype-background-color=0",
            "--sub-margin=${style.bottomPaddingDp.coerceIn(8, 120)}"
        )
        return LibVLC(appContext, options)
    }

    private fun buildMediaPlayer(vlc: LibVLC): MediaPlayer = MediaPlayer(vlc)

    private fun closeActivePfd() {
        val pfd = activePfd
        activePfd = null
        if (pfd != null) {
            runCatching { pfd.close() }
        }
    }

    private fun requestAudioFocusAndRegisterNoisy() {
        if (!noisyReceiverRegistered) {
            runCatching {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    appContext.registerReceiver(noisyReceiver, filter)
                }
                noisyReceiverRegistered = true
            }
        }
        if (audioFocusRequest == null) {
            val attrs = AndroidAudioAttributes.Builder()
                .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
                .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
        }
        audioFocusRequest?.let { req ->
            runCatching { audioManager.requestAudioFocus(req) }
        }
    }

    private fun abandonAudioFocusAndUnregisterNoisy() {
        if (noisyReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        isDucked = false
    }
}

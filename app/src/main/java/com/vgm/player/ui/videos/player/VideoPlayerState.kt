package com.vgm.player.ui.videos.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.vgm.player.R
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.LongPressSeekDirection
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoAudioTrackOption
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.domain.model.VideoTrackPrefs
import com.vgm.player.domain.model.computePositionToPersistMs
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.domain.model.isNetworkStream
import com.vgm.player.domain.model.nextAbRepeatState
import com.vgm.player.domain.model.resolveLongPressSpeed
import com.vgm.player.domain.model.selectNextVideoIndex
import com.vgm.player.domain.model.selectPreviousVideoIndex
import com.vgm.player.player.BackgroundVideoHandoff
import com.vgm.player.player.ServiceAudioDspController
import com.vgm.player.player.SleepTimerManager
import com.vgm.player.player.VideoBackgroundSessionBridge
import com.vgm.player.ui.videos.player.engine.EngineType
import com.vgm.player.ui.videos.player.engine.VideoEngine
import com.vgm.player.ui.videos.player.engine.VideoEngineFactory
import com.vgm.player.ui.videos.player.engine.VideoPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val CONTROLS_AUTO_HIDE_MS = 3_000L
internal const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
internal const val BUTTON_SKIP_DELTA_MS = 10_000L

internal enum class ActivePlayerSheet {
    NONE,
    TOOLS_DRAWER,
    SPEED,
    ASPECT_RATIO,
    REPEAT_MODE,
    DECODER,
    NIGHT_MODE,
    SUBTITLES,
    AUDIO_TRACK,
    TIMER
}

@Stable
internal class VideoPlayerState(
    initialEngineType: EngineType,
    initialEngine: VideoEngine,
    context: Context,
    activity: Activity?,
    val audioManager: AudioManager,
    val coroutineScope: CoroutineScope,
    val persistScope: CoroutineScope,
    val snackbarHostState: SnackbarHostState,
    initialVideoId: Long,
    initialQueue: List<Video>,
    initialPreferences: VideoPreferences
) {
    // Hold applicationContext so long-lived engine/persist references never retain an Activity.
    val context: Context = context.applicationContext
    var activity: Activity? = activity

    var isDspInitialized: Boolean = false
        private set
    val videoDspController: ServiceAudioDspController by lazy(LazyThreadSafetyMode.NONE) {
        isDspInitialized = true
        ServiceAudioDspController()
    }

    var isSleepTimerInitialized: Boolean = false
        private set

    var activeEngineType by mutableStateOf(initialEngineType)
    var engine by mutableStateOf(initialEngine)
    var lastWorkingEngine by mutableStateOf<EngineType?>(null)
    var attemptedEnginesForCurrentVideo by mutableStateOf<Set<EngineType>>(setOf(initialEngineType))
    var manualEngineOverrideForVideoId by mutableStateOf<Pair<Long, EngineType>?>(null)
    // Latest external dependencies updated on each recomposition
    var videoPreferences: VideoPreferences by mutableStateOf(initialPreferences)
    var favoriteVideoIds: Set<Long> by mutableStateOf(emptySet())
    var onBack: () -> Unit = {}
    var onPauseMusicPlayer: () -> Unit = {}
    var onSaveWatchProgress: suspend (videoId: Long, positionMs: Long) -> Unit = { _, _ -> }
    var onLoadWatchProgress: suspend (videoId: Long) -> Long = { 0L }
    var onLoadTrackPrefs: suspend (videoId: Long) -> VideoTrackPrefs? = { null }
    var onSaveTrackPrefs: suspend (VideoTrackPrefs) -> Unit = {}
    var onToggleFavoriteVideo: (Long) -> Unit = {}
    var onSetDecoderMode: (VideoDecoderMode) -> Unit = {}
    var onSetAspectRatioMode: (VideoAspectRatioMode) -> Unit = {}
    var onSetOrientationMode: (VideoOrientationMode) -> Unit = {}
    var onSetRepeatMode: (VideoRepeatMode) -> Unit = {}
    var onSetSavedBrightness: (Float) -> Unit = {}
    var onMarkVideoSeen: (Long) -> Unit = {}
    var onRecordVideoPlayed: (Long) -> Unit = {}

    // Queue state
    var queue by mutableStateOf(initialQueue)
    var currentIndex by mutableIntStateOf(
        initialQueue.indexOfFirst { it.id == initialVideoId }.let { if (it >= 0) it else 0 }
    )
    val currentVideo: Video?
        get() = queue.getOrNull(currentIndex)
    val isFavorite: Boolean
        get() = currentVideo?.id?.let { it in favoriteVideoIds } ?: false
    val isNetworkStream: Boolean
        get() = currentVideo?.isNetworkStream() == true

    // Core & V3 Playback state
    var activeDecoderMode by mutableStateOf(initialPreferences.decoderMode)
    var aspectRatioMode by mutableStateOf(initialPreferences.aspectRatioMode)
    var orientationMode by mutableStateOf(initialPreferences.orientationMode)
    var repeatMode by mutableStateOf(initialPreferences.repeatMode)

    val autoPlayNext: Boolean
        get() = videoPreferences.autoPlayNext
    val doubleTapSeekSeconds: Int
        get() = videoPreferences.doubleTapSeekSeconds
    val configuredLongPressSpeed: Float
        get() = videoPreferences.longPressSpeed
    val longPressRampUp: Boolean
        get() = videoPreferences.longPressRampUp
    val rememberBrightness: Boolean
        get() = videoPreferences.rememberBrightness
    val backgroundPlayEnabled: Boolean
        get() = videoPreferences.backgroundPlayEnabled

    var playbackSpeed by mutableFloatStateOf(1.0f)
    var activeLongPressDirection by mutableStateOf<LongPressSeekDirection?>(null)
    var preLongPressSpeed by mutableFloatStateOf(1.0f)
    var preLongPressWasPlaying by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(true)
    var isSeekable by mutableStateOf(true)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(currentVideo?.durationMs ?: 0L)
    var videoWidth by mutableIntStateOf(currentVideo?.width ?: 0)
    var videoHeight by mutableIntStateOf(currentVideo?.height ?: 0)
    var videoAudioSessionId by mutableStateOf<Int?>(initialEngine.audioSessionId)
    var streamErrorMessage by mutableStateOf<String?>(null)
    var isStreamOfflineError by mutableStateOf(false)

    val isLiveOrUnseekable: Boolean
        get() = isNetworkStream && (!isSeekable || durationMs <= 0L)

    // V3 Extras state
    var abRepeatState by mutableStateOf(AbRepeatState())
    var isMirrored by mutableStateOf(false)
    var isMuted by mutableStateOf(false)
    var showEqualizerOverlay by mutableStateOf(false)
    var sleepTimerState by mutableStateOf(SleepTimerState())

    // Per-video subtitle & audio track state
    var subtitleTracks by mutableStateOf<List<VideoSubtitleTrackOption>>(emptyList())
    var audioTracks by mutableStateOf<List<VideoAudioTrackOption>>(emptyList())
    var subtitleDisabled by mutableStateOf(false)
    var selectedSubtitleKey by mutableStateOf<String?>(null)
    var externalSubtitleUri by mutableStateOf<String?>(null)
    var subtitleDelayMs by mutableLongStateOf(0L)
    var selectedAudioKey by mutableStateOf<String?>(null)
    var audioDelayMs by mutableLongStateOf(0L)
    var mediaReloadNonce by mutableIntStateOf(0)

    var currentBrightness by mutableFloatStateOf(
        if (initialPreferences.rememberBrightness && initialPreferences.savedBrightness in 0.01f..1f) {
            initialPreferences.savedBrightness
        } else {
            0.5f
        }
    )
    var currentVolumeFraction by mutableFloatStateOf(readSystemVolumeFraction())

    // UI overlay & sheet state
    var isLocked by mutableStateOf(false)
    var controlsVisible by mutableStateOf(true)
    var showUnlockButton by mutableStateOf(false)
    var isSeekBarDragging by mutableStateOf(false)
    var activeSheet by mutableStateOf(ActivePlayerSheet.NONE)
    var interactionNonce by mutableIntStateOf(0)
    var gestureFeedback by mutableStateOf<VideoGestureFeedback?>(null)
    var feedbackNonce by mutableIntStateOf(0)
    var isActivelyDraggingGesture by mutableStateOf(false)
    var isHandingOffToBackground by mutableStateOf(false)

    // For seamless background-return reload at exact position
    var pendingReloadPosMs by mutableStateOf<Long?>(null)
    var pendingReloadPlayWhenReady by mutableStateOf(true)
    var failedVideoIds by mutableStateOf<Set<Long>>(emptySet())

    val sleepTimerManager: SleepTimerManager by lazy(LazyThreadSafetyMode.NONE) {
        isSleepTimerInitialized = true
        SleepTimerManager(
            scope = coroutineScope,
            onStateUpdate = { transform -> sleepTimerState = transform(sleepTimerState) },
            onTimerExpired = {
                engine.pause()
                if (!isMuted) {
                    engine.setVolume(1.0f)
                }
                showTransientFeedback(
                    VideoGestureFeedback.StatusBadge(this.context.getString(R.string.video_timer_expired))
                )
            },
            onFadeVolume = { volume ->
                if (!isMuted) {
                    engine.setVolume(volume.coerceIn(0f, 1f))
                }
            }
        )
    }

    fun releaseNonEngineResources() {
        if (isSleepTimerInitialized) {
            runCatching { sleepTimerManager.cancel() }
        }
        if (isDspInitialized) {
            runCatching { videoDspController.release() }
        }
        activity = null
    }

    val canGoPrevious: Boolean
        get() = selectPreviousVideoIndex(currentIndex, queue.size, repeatMode) != null

    val canGoNext: Boolean
        get() = selectNextVideoIndex(
            currentIndex = currentIndex,
            queueSize = queue.size,
            repeatMode = repeatMode,
            autoPlayNext = autoPlayNext,
            isManualNext = true
        ) != null

    fun showTransientFeedback(feedback: VideoGestureFeedback) {
        gestureFeedback = feedback
        feedbackNonce++
    }

    fun persistTrackPrefsNow() {
        val current = currentVideo ?: return
        if (current.isNetworkStream() || current.id < 0L) return
        val vid = current.id
        val prefs = VideoTrackPrefs(
            videoId = vid,
            subtitleDisabled = subtitleDisabled,
            subtitleTrackKey = selectedSubtitleKey,
            externalSubtitleUri = externalSubtitleUri,
            subtitleDelayMs = subtitleDelayMs,
            audioTrackKey = selectedAudioKey,
            audioDelayMs = audioDelayMs,
            lastWorkingEngine = lastWorkingEngine?.key
        )
        val saveCallback = onSaveTrackPrefs
        persistScope.launch {
            withContext(NonCancellable) {
                runCatching { saveCallback(prefs) }
            }
        }
    }

    fun replaceEngineInstance(targetType: EngineType) {
        if (targetType == activeEngineType) return
        val previousEngine = engine
        val nextEngine = VideoEngineFactory.create(
            context = context,
            type = targetType,
            initialDecoderMode = activeDecoderMode,
            initialAudioDelayMs = audioDelayMs
        )
        activeEngineType = targetType
        engine = nextEngine
        videoAudioSessionId = nextEngine.audioSessionId
        subtitleTracks = emptyList()
        audioTracks = emptyList()
        runCatching { previousEngine.release() }
    }

    fun switchEngine(
        targetType: EngineType,
        preservePosition: Boolean = true,
        showSwitchedToast: Boolean = false,
        isManualSwitch: Boolean = false
    ) {
        if (targetType == activeEngineType) return
        if (targetType == EngineType.VLC && !VideoEngineFactory.isEngineAvailable(EngineType.VLC)) {
            return
        }
        val enginePos = engine.currentPositionMs
        val preservedPos = if (preservePosition) {
            (if (enginePos > 0L) enginePos else positionMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val shouldPlay = engine.isPlaying || engine.playWhenReady

        replaceEngineInstance(targetType)
        pendingReloadPosMs = preservedPos
        pendingReloadPlayWhenReady = shouldPlay
        mediaReloadNonce++

        if (isManualSwitch) {
            manualEngineOverrideForVideoId = currentVideo?.id?.let { it to targetType }
            attemptedEnginesForCurrentVideo = setOf(targetType)
            lastWorkingEngine = targetType
            persistTrackPrefsNow()
            val labelRes = if (targetType == EngineType.VLC) {
                R.string.video_engine_name_vlc
            } else {
                R.string.video_engine_name_exo
            }
            showTransientFeedback(
                VideoGestureFeedback.StatusBadge(
                    context.getString(R.string.video_engine_manual_switched, context.getString(labelRes))
                )
            )
        }
        if (showSwitchedToast) {
            Toast.makeText(
                context,
                context.getString(R.string.video_engine_switched_toast),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun handleSwitchToOtherEngine() {
        switchEngine(
            targetType = activeEngineType.other(),
            preservePosition = true,
            showSwitchedToast = false,
            isManualSwitch = true
        )
    }

    fun saveCurrentProgressNow(explicitVideoId: Long? = null, explicitPos: Long? = null) {
        if (!videoPreferences.rememberPlaybackPosition) return
        val vid = explicitVideoId ?: currentVideo?.id ?: return
        if (vid < 0L) return
        if (explicitVideoId == null && currentVideo?.isNetworkStream() == true) return
        val rawPos = explicitPos ?: engine.currentPositionMs
        val engineDur = engine.durationMs
        val rawDur = if (engineDur > 0L) engineDur else currentVideo?.durationMs ?: 0L
        val toPersist = computePositionToPersistMs(rawPos, rawDur)
        val saveCallback = onSaveWatchProgress
        persistScope.launch {
            withContext(NonCancellable) {
                runCatching { saveCallback(vid, toPersist) }
            }
        }
    }

    fun retryCurrentStream() {
        streamErrorMessage = null
        isStreamOfflineError = false
        if (!isDeviceOnline(context)) {
            isStreamOfflineError = true
            isBuffering = false
            controlsVisible = true
            return
        }
        attemptedEnginesForCurrentVideo = setOf(activeEngineType)
        isBuffering = true
        pendingReloadPosMs = 0L
        pendingReloadPlayWhenReady = true
        mediaReloadNonce++
    }

    fun navigateToIndex(targetIndex: Int) {
        if (targetIndex in queue.indices && targetIndex != currentIndex) {
            saveCurrentProgressNow()
            abRepeatState = AbRepeatState()
            currentIndex = targetIndex
        }
    }

    fun handleTogglePlayPause() {
        if (engine.isPlaying) {
            engine.pause()
        } else {
            onPauseMusicPlayer()
            if (engine.playbackState == VideoPlaybackState.ENDED) {
                engine.seekTo(0L)
            }
            engine.play()
        }
    }

    fun handlePrevious() {
        val prevIdx = selectPreviousVideoIndex(currentIndex, queue.size, repeatMode)
        if (prevIdx != null) {
            navigateToIndex(prevIdx)
        } else {
            engine.seekTo(0L)
            positionMs = 0L
        }
    }

    fun handleNext() {
        val nextIdx = selectNextVideoIndex(
            currentIndex = currentIndex,
            queueSize = queue.size,
            repeatMode = repeatMode,
            autoPlayNext = autoPlayNext,
            isManualNext = true
        )
        if (nextIdx != null) {
            navigateToIndex(nextIdx)
        }
    }

    fun handleRewind10s() {
        if (isLiveOrUnseekable) return
        val target = (engine.currentPositionMs - BUTTON_SKIP_DELTA_MS).coerceAtLeast(0L)
        engine.seekTo(target)
        positionMs = target
        showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(10))
    }

    fun handleForward10s() {
        if (isLiveOrUnseekable) return
        val dur = engine.durationMs.takeIf { it > 0L } ?: durationMs
        val target = if (dur > 0L) {
            (engine.currentPositionMs + BUTTON_SKIP_DELTA_MS).coerceAtMost(dur)
        } else {
            engine.currentPositionMs + BUTTON_SKIP_DELTA_MS
        }
        engine.seekTo(target)
        positionMs = target
        showTransientFeedback(VideoGestureFeedback.DoubleTapForward(10))
    }

    fun handleDoubleTapRewind() {
        if (isLiveOrUnseekable) return
        val deltaMs = doubleTapSeekSeconds * 1_000L
        val target = (engine.currentPositionMs - deltaMs).coerceAtLeast(0L)
        engine.seekTo(target)
        positionMs = target
        showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(doubleTapSeekSeconds))
    }

    fun handleDoubleTapForward() {
        if (isLiveOrUnseekable) return
        val deltaMs = doubleTapSeekSeconds * 1_000L
        val dur = engine.durationMs.takeIf { it > 0L } ?: durationMs
        val target = if (dur > 0L) {
            (engine.currentPositionMs + deltaMs).coerceAtMost(dur)
        } else {
            engine.currentPositionMs + deltaMs
        }
        engine.seekTo(target)
        positionMs = target
        showTransientFeedback(VideoGestureFeedback.DoubleTapForward(doubleTapSeekSeconds))
    }

    fun handleDoubleTapCenter() {
        if (engine.isPlaying) {
            engine.pause()
            showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = false))
        } else {
            onPauseMusicPlayer()
            engine.play()
            showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = true))
        }
    }

    fun handleSeekCommit(targetMs: Long) {
        if (isLiveOrUnseekable) return
        engine.seekTo(targetMs)
        positionMs = targetMs
    }

    fun handleLongPressStart(direction: LongPressSeekDirection) {
        if (isLiveOrUnseekable) return
        if (!isLocked && activeLongPressDirection == null) {
            preLongPressSpeed = playbackSpeed
            preLongPressWasPlaying = engine.isPlaying || engine.playWhenReady
            isActivelyDraggingGesture = true
            activeLongPressDirection = direction
            val initialSpeed = resolveLongPressSpeed(
                configuredMaxSpeed = configuredLongPressSpeed,
                rampUpEnabled = longPressRampUp,
                heldDurationMs = 0L
            )
            gestureFeedback = when (direction) {
                LongPressSeekDirection.FAST_FORWARD -> VideoGestureFeedback.LongPressFastForward(initialSpeed)
                LongPressSeekDirection.REWIND -> VideoGestureFeedback.LongPressRewind(initialSpeed)
            }
            feedbackNonce++
        }
    }

    fun handleLongPressEnd() {
        if (activeLongPressDirection != null) {
            activeLongPressDirection = null
            isActivelyDraggingGesture = false
            gestureFeedback = null
            engine.setSpeed(preLongPressSpeed)
            if (preLongPressWasPlaying) {
                onPauseMusicPlayer()
                engine.play()
            } else {
                engine.pause()
            }
        }
    }

    fun handleCycleOrientation() {
        val nextMode = orientationMode.next()
        orientationMode = nextMode
        onSetOrientationMode(nextMode)
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(context.getString(orientationModeLabelRes(nextMode)))
        )
    }

    fun handleAbRepeatClick() {
        if (isLiveOrUnseekable) return
        val pos = engine.currentPositionMs
        val dur = engine.durationMs.takeIf { it > 0L } ?: durationMs
        val next = nextAbRepeatState(abRepeatState, pos, dur)
        abRepeatState = next
        val msg = when {
            next.isLooping -> {
                engine.seekTo(next.pointAMs ?: 0L)
                context.getString(
                    R.string.video_ab_loop_active,
                    formatVideoTimestamp(next.pointAMs ?: 0L),
                    formatVideoTimestamp(next.pointBMs ?: 0L)
                )
            }
            next.hasPointA -> context.getString(
                R.string.video_ab_point_a_set,
                formatVideoTimestamp(next.pointAMs ?: 0L)
            )
            else -> context.getString(R.string.video_ab_cleared)
        }
        showTransientFeedback(VideoGestureFeedback.StatusBadge(msg))
    }

    fun handleToggleMirror() {
        isMirrored = !isMirrored
        engine.setMirrored(isMirrored)
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(
                context.getString(if (isMirrored) R.string.video_mirror_on else R.string.video_mirror_off)
            )
        )
    }

    fun handleToggleMute() {
        isMuted = !isMuted
        engine.setMuted(isMuted)
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(
                context.getString(if (isMuted) R.string.video_muted_status else R.string.video_unmuted_status)
            )
        )
    }

    fun handleSelectDecoder(newMode: VideoDecoderMode) {
        if (newMode != activeDecoderMode) {
            activeDecoderMode = newMode
            engine.setDecoderMode(newMode)
            onSetDecoderMode(newMode)
            showTransientFeedback(
                VideoGestureFeedback.StatusBadge(
                    "${context.getString(R.string.video_player_decoder_label)}: ${context.getString(decoderShortLabelRes(newMode))}"
                )
            )
        }
    }

    fun handleSelectAspectRatio(mode: VideoAspectRatioMode) {
        if (aspectRatioMode != mode) {
            aspectRatioMode = mode
            engine.setAspectRatio(mode)
            onSetAspectRatioMode(mode)
        }
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(context.getString(aspectRatioLabelRes(mode)))
        )
    }

    fun handleSelectRepeatMode(mode: VideoRepeatMode) {
        repeatMode = mode
        onSetRepeatMode(mode)
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(context.getString(repeatModeLabelRes(mode)))
        )
    }

    fun handleExternalSubtitlePicked(pickedUri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                pickedUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        externalSubtitleUri = pickedUri.toString()
        subtitleDisabled = false
        selectedSubtitleKey = "external"
        engine.addExternalSubtitle(
            uri = pickedUri,
            videoId = currentVideo?.id ?: 0L,
            reloadCurrentMedia = true
        )
        persistTrackPrefsNow()
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(context.getString(R.string.video_subtitles_loaded))
        )
    }

    fun handleDisableSubtitles() {
        subtitleDisabled = true
        engine.selectSubtitleTrack(disabled = true, trackKey = null)
        persistTrackPrefsNow()
    }

    fun handleSelectSubtitleTrack(track: VideoSubtitleTrackOption) {
        subtitleDisabled = false
        selectedSubtitleKey = track.key
        engine.selectSubtitleTrack(disabled = false, trackKey = track.key)
        persistTrackPrefsNow()
    }

    fun handleAdjustSubtitleDelay(newDelay: Long) {
        val clamped = newDelay.coerceIn(-10_000L, 10_000L)
        subtitleDelayMs = clamped
        persistTrackPrefsNow()
        engine.setSubtitleDelayMs(delayMs = clamped, reloadIfExternalActive = true)
    }

    fun handleSelectAudioTrack(track: VideoAudioTrackOption) {
        selectedAudioKey = track.key
        engine.selectAudioTrack(track.key)
        persistTrackPrefsNow()
    }

    fun handleAdjustAudioDelay(newDelay: Long) {
        val clamped = newDelay.coerceIn(-3_000L, 3_000L)
        audioDelayMs = clamped
        engine.setAudioDelayMs(delayMs = clamped, flushPipeline = true)
        persistTrackPrefsNow()
    }

    fun handlePopupPlay() {
        if (!VideoPipController.isPipSupported(context)) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.video_pip_unsupported))
            }
        } else {
            activeSheet = ActivePlayerSheet.NONE
            controlsVisible = false
            VideoPipController.enterPipMode(activity)
        }
    }

    fun handleBackgroundPlay() {
        if (!backgroundPlayEnabled) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.video_bg_play_disabled))
            }
        } else if (queue.isNotEmpty()) {
            activeSheet = ActivePlayerSheet.NONE
            isHandingOffToBackground = true
            onPauseMusicPlayer()
            val pos = engine.currentPositionMs
            val wasPlaying = engine.isPlaying || engine.playWhenReady
            saveCurrentProgressNow(explicitPos = pos)
            engine.pause()
            val started = VideoBackgroundSessionBridge.startBackgroundPlayback(
                context = context,
                handoff = BackgroundVideoHandoff(
                    queue = queue,
                    currentIndex = currentIndex,
                    positionMs = pos,
                    playbackSpeed = playbackSpeed,
                    isMuted = isMuted,
                    repeatMode = repeatMode,
                    playWhenReady = wasPlaying,
                    engineType = activeEngineType,
                    allowInsecureHttpStreams = videoPreferences.allowInsecureHttpStreams
                )
            )
            if (started) {
                showTransientFeedback(
                    VideoGestureFeedback.StatusBadge(context.getString(R.string.video_bg_play_started))
                )
                activity?.moveTaskToBack(true)
            } else {
                isHandingOffToBackground = false
                if (wasPlaying) {
                    engine.play()
                }
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(context.getString(R.string.video_bg_play_unavailable))
                }
            }
        }
    }

    fun applyWindowBrightness(fraction: Float) {
        val clamped = fraction.coerceIn(0.01f, 1.0f)
        currentBrightness = clamped
        activity?.window?.let { win ->
            val attrs = win.attributes
            attrs.screenBrightness = clamped
            win.attributes = attrs
        }
        if (rememberBrightness) {
            onSetSavedBrightness(clamped)
        }
    }

    fun applySystemVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        currentVolumeFraction = clamped
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetVol = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
    }

    fun readSystemVolumeFraction(): Float {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    fun readCurrentBrightnessFraction(): Float {
        val currentAttr = activity?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        return if (currentAttr in 0.01f..1.0f) currentAttr else currentBrightness
    }

    fun dismissSheetAndTouch() {
        activeSheet = ActivePlayerSheet.NONE
        interactionNonce++
    }
}

@Composable
internal fun rememberVideoPlayerState(
    context: Context,
    activity: Activity?,
    initialVideoId: Long,
    initialQueue: List<Video>,
    favoriteVideoIds: Set<Long>,
    videoPreferences: VideoPreferences,
    onBack: () -> Unit,
    onPauseMusicPlayer: () -> Unit,
    onSaveWatchProgress: suspend (videoId: Long, positionMs: Long) -> Unit,
    onLoadWatchProgress: suspend (videoId: Long) -> Long,
    onLoadTrackPrefs: suspend (videoId: Long) -> VideoTrackPrefs?,
    onSaveTrackPrefs: suspend (VideoTrackPrefs) -> Unit,
    onToggleFavoriteVideo: (Long) -> Unit,
    onSetDecoderMode: (VideoDecoderMode) -> Unit,
    onSetAspectRatioMode: (VideoAspectRatioMode) -> Unit,
    onSetOrientationMode: (VideoOrientationMode) -> Unit,
    onSetRepeatMode: (VideoRepeatMode) -> Unit,
    onSetSavedBrightness: (Float) -> Unit,
    onMarkVideoSeen: (Long) -> Unit,
    onRecordVideoPlayed: (Long) -> Unit = {}
): VideoPlayerState {
    val coroutineScope = rememberCoroutineScope()
    val persistScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val snackbarHostState = remember { SnackbarHostState() }

    val state = remember(initialVideoId, initialQueue) {
        val appContext = context.applicationContext
        val initialVideo = initialQueue.firstOrNull { it.id == initialVideoId } ?: initialQueue.firstOrNull()
        val initialEngineType = VideoEngineFactory.resolveForVideo(
            preference = videoPreferences.enginePreference,
            displayName = initialVideo?.displayName,
            filePath = initialVideo?.filePath,
            contentUri = initialVideo?.contentUri,
            rememberedEngine = null
        )
        val initialEngine = VideoEngineFactory.create(
            context = appContext,
            type = initialEngineType,
            initialDecoderMode = videoPreferences.decoderMode
        )
        VideoPlayerState(
            initialEngineType = initialEngineType,
            initialEngine = initialEngine,
            context = appContext,
            activity = activity,
            audioManager = audioManager,
            coroutineScope = coroutineScope,
            persistScope = persistScope,
            snackbarHostState = snackbarHostState,
            initialVideoId = initialVideoId,
            initialQueue = initialQueue,
            initialPreferences = videoPreferences
        )
    }

    state.activity = activity
    state.videoPreferences = videoPreferences
    state.favoriteVideoIds = favoriteVideoIds
    state.onBack = onBack
    state.onPauseMusicPlayer = onPauseMusicPlayer
    state.onSaveWatchProgress = onSaveWatchProgress
    state.onLoadWatchProgress = onLoadWatchProgress
    state.onLoadTrackPrefs = onLoadTrackPrefs
    state.onSaveTrackPrefs = onSaveTrackPrefs
    state.onToggleFavoriteVideo = onToggleFavoriteVideo
    state.onSetDecoderMode = onSetDecoderMode
    state.onSetAspectRatioMode = onSetAspectRatioMode
    state.onSetOrientationMode = onSetOrientationMode
    state.onSetRepeatMode = onSetRepeatMode
    state.onSetSavedBrightness = onSetSavedBrightness
    state.onMarkVideoSeen = onMarkVideoSeen
    state.onRecordVideoPlayed = onRecordVideoPlayed

    return state
}

internal fun isDeviceOnline(context: Context): Boolean {
    return runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}

internal fun findNextNonFailedIndex(
    currentIndex: Int,
    queue: List<Video>,
    failedIds: Set<Long>,
    repeatMode: VideoRepeatMode
): Int? {
    if (queue.size <= 1) return null
    var probe = currentIndex
    repeat(queue.size) {
        val next = selectNextVideoIndex(
            currentIndex = probe,
            queueSize = queue.size,
            repeatMode = repeatMode,
            autoPlayNext = true,
            isManualNext = true
        ) ?: return null
        if (queue[next].id !in failedIds) return next
        probe = next
    }
    return null
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

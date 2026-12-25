package com.pulse.player.ui.videos.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pulse.player.R
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.LongPressSeekDirection
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.resolveLongPressSpeed
import com.pulse.player.domain.model.selectNextVideoIndex
import com.pulse.player.domain.model.selectPreviousVideoIndex
import com.pulse.player.player.ServiceAudioDspController
import com.pulse.player.player.SleepTimerManager
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngine
import com.pulse.player.ui.videos.player.engine.VideoPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs

internal const val CONTROLS_AUTO_HIDE_MS = 3_000L
internal const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
internal const val BUTTON_SKIP_DELTA_MS = 10_000L
internal const val SEEK_SETTLE_GRACE_MS = 750L
internal const val SEEK_SETTLE_TOLERANCE_MS = 2_000L

/**
 * Returns true while an engine is still catching up to a recently committed seek target so
 * periodic position polling does not snap the UI back to stale pre-seek timestamps.
 */
internal fun isSeekStillSettling(
    pendingTargetMs: Long?,
    pendingSetAtMs: Long,
    enginePositionMs: Long,
    nowMs: Long
): Boolean {
    val target = pendingTargetMs ?: return false
    val elapsed = nowMs - pendingSetAtMs
    if (elapsed < 0L || elapsed >= SEEK_SETTLE_GRACE_MS) return false
    return abs(enginePositionMs - target) > SEEK_SETTLE_TOLERANCE_MS
}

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

    var isScrubPreviewLoaderInitialized: Boolean = false
        private set
    val scrubPreviewLoader: VideoScrubPreviewLoader by lazy(LazyThreadSafetyMode.NONE) {
        isScrubPreviewLoaderInitialized = true
        VideoScrubPreviewLoader(this.context)
    }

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
    val currentScrubPreviewSource: ScrubPreviewSource?
        get() {
            val video = currentVideo ?: return null
            val effectiveDuration = durationMs.takeIf { it > 0L } ?: video.durationMs
            val effectiveWidth = videoWidth.takeIf { it > 0 } ?: video.width
            val effectiveHeight = videoHeight.takeIf { it > 0 } ?: video.height
            return ScrubPreviewSource(
                key = "${video.id}:${video.contentUri}",
                contentUri = video.contentUri,
                filePath = video.filePath,
                isNetworkStream = video.isNetworkStream(),
                durationMs = effectiveDuration,
                videoWidth = effectiveWidth,
                videoHeight = effectiveHeight
            )
        }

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
    var lastLongPressRewindPosMs: Long? = null
    var isPlaying by mutableStateOf(false)
    var isEnded by mutableStateOf(false)
    var isBuffering by mutableStateOf(true)
    var isSeekable by mutableStateOf(true)
    var positionMs by mutableLongStateOf(0L)
    var lastKnownGoodPositionMs by mutableLongStateOf(0L)
    var pendingSeekTargetMs: Long? = null
        private set
    var pendingSeekSetAtMs: Long = 0L
        private set
    var durationMs by mutableLongStateOf(currentVideo?.durationMs ?: 0L)
    var videoWidth by mutableIntStateOf(currentVideo?.width ?: 0)
    var videoHeight by mutableIntStateOf(currentVideo?.height ?: 0)
    var videoAudioSessionId by mutableStateOf<Int?>(initialEngine.audioSessionId)
    var streamErrorMessage by mutableStateOf<String?>(null)
    var isStreamOfflineError by mutableStateOf(false)
    val errorRecoveryPolicy: VideoErrorRecoveryPolicy = VideoErrorRecoveryPolicy()
    var terminalErrorReason by mutableStateOf<PlaybackErrorReason?>(null)
    var terminalErrorVideoTitle by mutableStateOf<String?>(null)
    var retryJob: kotlinx.coroutines.Job? = null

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
        retryJob?.cancel()
        retryJob = null
        failedVideoIds = emptySet()
        terminalErrorReason = null
        terminalErrorVideoTitle = null
        isEnded = false
        if (isScrubPreviewLoaderInitialized) {
            runCatching { scrubPreviewLoader.release(cleanupScope = persistScope) }
        }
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

    fun recordSeekTarget(targetMs: Long) {
        val clamped = targetMs.coerceAtLeast(0L)
        pendingSeekTargetMs = clamped
        pendingSeekSetAtMs = SystemClock.elapsedRealtime()
        positionMs = clamped
    }

    fun clearPendingSeek() {
        pendingSeekTargetMs = null
        pendingSeekSetAtMs = 0L
    }

    fun isSettlingSeek(enginePosMs: Long): Boolean {
        val settling = isSeekStillSettling(
            pendingTargetMs = pendingSeekTargetMs,
            pendingSetAtMs = pendingSeekSetAtMs,
            enginePositionMs = enginePosMs,
            nowMs = SystemClock.elapsedRealtime()
        )
        if (!settling && pendingSeekTargetMs != null) {
            clearPendingSeek()
        }
        return settling
    }

    fun effectiveCurrentPositionMs(): Long {
        val enginePos = engine.currentPositionMs
        val pending = pendingSeekTargetMs
        if (pending != null && isSettlingSeek(enginePos)) {
            return pending
        }
        return enginePos
    }

    fun navigateToIndex(targetIndex: Int) {
        if (targetIndex in queue.indices && targetIndex != currentIndex) {
            saveCurrentProgressNow()
            clearPendingSeek()
            retryJob?.cancel()
            retryJob = null
            errorRecoveryPolicy.reset()
            terminalErrorReason = null
            terminalErrorVideoTitle = null
            isEnded = false
            lastKnownGoodPositionMs = 0L
            abRepeatState = AbRepeatState()
            currentIndex = targetIndex
        }
    }

    fun handleTogglePlayPause() {
        if (engine.isPlaying) {
            engine.pause()
        } else {
            onPauseMusicPlayer()
            if (isEnded || engine.playbackState == VideoPlaybackState.ENDED) {
                isEnded = false
                recordSeekTarget(0L)
                lastKnownGoodPositionMs = 0L
                engine.restartFromStart()
            } else {
                engine.play()
            }
        }
    }

    fun handlePrevious() {
        val prevIdx = selectPreviousVideoIndex(currentIndex, queue.size, repeatMode)
        if (prevIdx != null) {
            navigateToIndex(prevIdx)
        } else {
            engine.seekTo(0L)
            recordSeekTarget(0L)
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
        val basePos = effectiveCurrentPositionMs()
        val target = (basePos - BUTTON_SKIP_DELTA_MS).coerceAtLeast(0L)
        engine.seekTo(target)
        recordSeekTarget(target)
        showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(10))
    }

    fun handleForward10s() {
        if (isLiveOrUnseekable) return
        val basePos = effectiveCurrentPositionMs()
        val dur = engine.durationMs.takeIf { it > 0L } ?: durationMs
        val target = if (dur > 0L) {
            (basePos + BUTTON_SKIP_DELTA_MS).coerceAtMost(dur)
        } else {
            basePos + BUTTON_SKIP_DELTA_MS
        }
        engine.seekTo(target)
        recordSeekTarget(target)
        showTransientFeedback(VideoGestureFeedback.DoubleTapForward(10))
    }

    fun handleDoubleTapRewind() {
        if (isLiveOrUnseekable) return
        val deltaMs = doubleTapSeekSeconds * 1_000L
        val basePos = effectiveCurrentPositionMs()
        val target = (basePos - deltaMs).coerceAtLeast(0L)
        engine.seekTo(target)
        recordSeekTarget(target)
        showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(doubleTapSeekSeconds))
    }

    fun handleDoubleTapForward() {
        if (isLiveOrUnseekable) return
        val deltaMs = doubleTapSeekSeconds * 1_000L
        val basePos = effectiveCurrentPositionMs()
        val dur = engine.durationMs.takeIf { it > 0L } ?: durationMs
        val target = if (dur > 0L) {
            (basePos + deltaMs).coerceAtMost(dur)
        } else {
            basePos + deltaMs
        }
        engine.seekTo(target)
        recordSeekTarget(target)
        showTransientFeedback(VideoGestureFeedback.DoubleTapForward(doubleTapSeekSeconds))
    }

    fun handleDoubleTapCenter() {
        if (engine.isPlaying) {
            engine.pause()
            showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = false))
        } else {
            onPauseMusicPlayer()
            if (isEnded || engine.playbackState == VideoPlaybackState.ENDED) {
                isEnded = false
                recordSeekTarget(0L)
                lastKnownGoodPositionMs = 0L
                engine.restartFromStart()
            } else {
                engine.play()
            }
            showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = true))
        }
    }

    fun handleSeekCommit(targetMs: Long) {
        if (isLiveOrUnseekable) return
        val clamped = targetMs.coerceAtLeast(0L)
        engine.seekTo(clamped)
        recordSeekTarget(clamped)
    }

    fun handleLongPressStart(direction: LongPressSeekDirection) {
        if (isLiveOrUnseekable) return
        if (!isLocked && activeLongPressDirection == null) {
            preLongPressSpeed = playbackSpeed
            preLongPressWasPlaying = engine.isPlaying || engine.playWhenReady
            lastLongPressRewindPosMs = null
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
        val endedDirection = activeLongPressDirection ?: return
        val finalRewindPos = lastLongPressRewindPosMs
        activeLongPressDirection = null
        lastLongPressRewindPosMs = null
        isActivelyDraggingGesture = false
        gestureFeedback = null
        engine.setFastSeekMode(false)
        engine.setMuted(isMuted)
        engine.setSpeed(preLongPressSpeed)
        if (endedDirection == LongPressSeekDirection.REWIND && finalRewindPos != null) {
            engine.seekTo(finalRewindPos)
            recordSeekTarget(finalRewindPos)
        }
        if (preLongPressWasPlaying) {
            onPauseMusicPlayer()
            engine.play()
        } else {
            engine.pause()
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

    fun readSystemVolumeFraction(): Float {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    fun dismissSheetAndTouch() {
        activeSheet = ActivePlayerSheet.NONE
        interactionNonce++
    }
}

package com.pulse.player.ui.videos.player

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.pulse.player.R
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.domain.model.computePositionToPersistMs
import com.pulse.player.domain.model.formatVideoTimestamp
import com.pulse.player.domain.model.isHttpsStreamUrl
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.nextAbRepeatState
import com.pulse.player.domain.model.selectNextVideoIndex
import com.pulse.player.player.BackgroundVideoHandoff
import com.pulse.player.player.VideoBackgroundSessionBridge
import com.pulse.player.security.LocalPlaybackLog
import com.pulse.player.security.runCatchingCancellable
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngineFactory
import com.pulse.player.ui.videos.player.engine.VideoPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun VideoPlayerState.persistTrackPrefsNow() {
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
            runCatchingCancellable { saveCallback(prefs) }
        }
    }
}

internal fun VideoPlayerState.replaceEngineInstance(targetType: EngineType) {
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

internal fun VideoPlayerState.switchEngine(
    targetType: EngineType,
    preservePosition: Boolean = true,
    showSwitchedToast: Boolean = false,
    isManualSwitch: Boolean = false,
    explicitPositionMs: Long? = null
) {
    if (targetType == activeEngineType) return
    if (targetType == EngineType.EXO &&
        currentVideo?.isNetworkStream() == true &&
        !isHttpsStreamUrl(currentVideo?.contentUri)
    ) {
        if (isManualSwitch) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.videos_network_error_vlc_required))
            }
        }
        return
    }
    if (targetType == EngineType.VLC && !VideoEngineFactory.isEngineAvailable(EngineType.VLC)) {
        if (isManualSwitch) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.video_engine_vlc_unavailable))
            }
        }
        return
    }
    val enginePos = engine.currentPositionMs
    val preservedPos = if (preservePosition) {
        (explicitPositionMs
            ?: if (lastKnownGoodPositionMs > 0L && enginePos <= 0L) lastKnownGoodPositionMs
            else if (enginePos > 0L) enginePos else positionMs).coerceAtLeast(0L)
    } else {
        0L
    }
    val shouldPlay = explicitPositionMs != null || engine.isPlaying || engine.playWhenReady

    val prevType = activeEngineType
    LocalPlaybackLog.record(
        context = context,
        engine = targetType.name,
        event = "engine-switch",
        positionMs = preservedPos,
        durationMs = durationMs,
        extension = LocalPlaybackLog.extractSafeExtension(currentVideo?.contentUri?.let(Uri::parse))
    )
    errorRecoveryPolicy.recordEngineSwitch(prevType)
    terminalErrorReason = null
    terminalErrorVideoTitle = null
    isEnded = false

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

internal fun VideoPlayerState.handleSwitchToOtherEngine() {
    switchEngine(
        targetType = activeEngineType.other(),
        preservePosition = true,
        showSwitchedToast = false,
        isManualSwitch = true
    )
}

internal fun VideoPlayerState.saveCurrentProgressNow(explicitVideoId: Long? = null, explicitPos: Long? = null) {
    if (!videoPreferences.rememberPlaybackPosition) return
    val vid = explicitVideoId ?: currentVideo?.id ?: return
    if (vid < 0L) return
    if (explicitVideoId == null && currentVideo?.isNetworkStream() == true) return
    val rawPos = if (explicitPos != null) {
        explicitPos
    } else {
        val playbackState = engine.playbackState
        val enginePos = engine.currentPositionMs
        if (playbackState == VideoPlaybackState.IDLE ||
            playbackState == VideoPlaybackState.ERROR
        ) {
            return
        }
        if (enginePos <= 0L) {
            return
        } else {
            enginePos
        }
    }
    val engineDur = engine.durationMs
    val rawDur = if (engineDur > 0L) engineDur else currentVideo?.durationMs ?: 0L
    val toPersist = computePositionToPersistMs(rawPos, rawDur)
    val saveCallback = onSaveWatchProgress
    persistScope.launch {
        withContext(NonCancellable) {
            runCatchingCancellable { saveCallback(vid, toPersist) }
        }
    }
}

internal fun VideoPlayerState.retryCurrentStream() {
    streamErrorMessage = null
    isStreamOfflineError = false
    terminalErrorReason = null
    terminalErrorVideoTitle = null
    errorRecoveryPolicy.reset()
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

internal fun VideoPlayerState.canTryOtherEngineAfterError(): Boolean {
    val target = activeEngineType.other()
    if (target == EngineType.VLC && !VideoEngineFactory.isEngineAvailable(EngineType.VLC)) {
        return false
    }
    if (target == EngineType.EXO &&
        currentVideo?.isNetworkStream() == true &&
        !isHttpsStreamUrl(currentVideo?.contentUri)
    ) {
        return false
    }
    return true
}

internal fun VideoPlayerState.retryAfterTerminalError() {
    retryJob?.cancel()
    retryJob = null
    val video = currentVideo ?: return
    val resumePos = lastKnownGoodPositionMs.coerceAtLeast(0L)
    failedVideoIds = failedVideoIds - video.id
    errorRecoveryPolicy.reset()
    attemptedEnginesForCurrentVideo = setOf(activeEngineType)
    terminalErrorReason = null
    terminalErrorVideoTitle = null
    isEnded = false
    isBuffering = true
    LocalPlaybackLog.record(
        context = context,
        engine = activeEngineType.name,
        event = "retry",
        positionMs = resumePos,
        durationMs = durationMs,
        extension = LocalPlaybackLog.extractSafeExtension(video.contentUri.let(Uri::parse))
    )
    pendingReloadPosMs = resumePos
    pendingReloadPlayWhenReady = true
    mediaReloadNonce++
}

internal fun VideoPlayerState.tryOtherEngineAfterTerminalError() {
    retryJob?.cancel()
    retryJob = null
    if (!canTryOtherEngineAfterError()) return
    val video = currentVideo
    if (video != null) {
        failedVideoIds = failedVideoIds - video.id
    }
    val target = activeEngineType.other()
    val resumePos = lastKnownGoodPositionMs.coerceAtLeast(0L)
    terminalErrorReason = null
    terminalErrorVideoTitle = null
    isEnded = false
    isBuffering = true
    switchEngine(
        targetType = target,
        preservePosition = true,
        showSwitchedToast = true,
        isManualSwitch = true,
        explicitPositionMs = resumePos
    )
}

internal fun VideoPlayerState.skipAfterTerminalError() {
    val nextIdx = findNextNonFailedIndex(
        currentIndex = currentIndex,
        queue = queue,
        failedIds = failedVideoIds,
        repeatMode = repeatMode
    ) ?: return
    navigateToIndex(nextIdx)
}

internal fun VideoPlayerState.handleAbRepeatClick() {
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

internal fun VideoPlayerState.handleExternalSubtitlePicked(pickedUri: Uri) {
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
    if (activeSheet == ActivePlayerSheet.SUBTITLES) {
        dismissSheetAndTouch()
    }
    showTransientFeedback(
        VideoGestureFeedback.StatusBadge(context.getString(R.string.video_subtitles_loaded))
    )
}

internal fun VideoPlayerState.handleDisableSubtitles() {
    subtitleDisabled = true
    engine.selectSubtitleTrack(disabled = true, trackKey = null)
    persistTrackPrefsNow()
    showTransientFeedback(
        VideoGestureFeedback.StatusBadge(context.getString(R.string.video_subtitles_disabled_status))
    )
}

internal fun VideoPlayerState.handleSelectSubtitleTrack(track: VideoSubtitleTrackOption) {
    subtitleDisabled = false
    selectedSubtitleKey = track.key
    engine.selectSubtitleTrack(disabled = false, trackKey = track.key)
    persistTrackPrefsNow()
    showTransientFeedback(VideoGestureFeedback.StatusBadge(track.label))
}

internal fun VideoPlayerState.handleAdjustSubtitleDelay(newDelay: Long) {
    val clamped = newDelay.coerceIn(-10_000L, 10_000L)
    subtitleDelayMs = clamped
    persistTrackPrefsNow()
    engine.setSubtitleDelayMs(delayMs = clamped, reloadIfExternalActive = true)
}

internal fun VideoPlayerState.handleSelectAudioTrack(track: VideoAudioTrackOption) {
    selectedAudioKey = track.key
    engine.selectAudioTrack(track.key)
    persistTrackPrefsNow()
    showTransientFeedback(VideoGestureFeedback.StatusBadge(track.label))
}

internal fun VideoPlayerState.handleAdjustAudioDelay(newDelay: Long) {
    val clamped = newDelay.coerceIn(-3_000L, 3_000L)
    audioDelayMs = clamped
    engine.setAudioDelayMs(delayMs = clamped, flushPipeline = true)
    persistTrackPrefsNow()
}

internal fun VideoPlayerState.handlePopupPlay() {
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

internal fun VideoPlayerState.handleBackgroundPlay() {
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
                allowInsecureStreams = videoPreferences.allowInsecureStreams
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

internal fun VideoPlayerState.applyWindowBrightness(fraction: Float) {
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

internal fun VideoPlayerState.applySystemVolume(fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    currentVolumeFraction = clamped
    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val targetVol = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
}

internal fun VideoPlayerState.readCurrentBrightnessFraction(): Float {
    val currentAttr = activity?.window?.attributes?.screenBrightness
        ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    return if (currentAttr in 0.01f..1.0f) currentAttr else currentBrightness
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

    val state = remember(initialVideoId) {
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

    if (state.queue.isEmpty() && initialQueue.isNotEmpty()) {
        state.queue = initialQueue
        state.currentIndex = initialQueue.indexOfFirst { it.id == initialVideoId }.let { if (it >= 0) it else 0 }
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

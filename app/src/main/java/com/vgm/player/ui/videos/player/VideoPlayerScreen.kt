package com.vgm.player.ui.videos.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.vgm.player.R
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.LONG_PRESS_REWIND_STEP_INTERVAL_MS
import com.vgm.player.domain.model.LongPressSeekDirection
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoAudioTrackOption
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.domain.model.VideoTrackPrefs
import com.vgm.player.domain.model.calculateRewindStepPositionMs
import com.vgm.player.domain.model.computePositionToPersistMs
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.domain.model.nextAbRepeatState
import com.vgm.player.domain.model.resolveAbRepeatJumpTargetMs
import com.vgm.player.domain.model.resolveLongPressSpeed
import com.vgm.player.domain.model.resolveResumePositionMs
import com.vgm.player.domain.model.selectNextVideoIndex
import com.vgm.player.domain.model.selectPreviousVideoIndex
import com.vgm.player.player.BackgroundVideoHandoff
import com.vgm.player.player.ServiceAudioDspController
import com.vgm.player.player.SleepTimerManager
import com.vgm.player.player.VideoBackgroundSessionBridge
import com.vgm.player.ui.equalizer.EqualizerScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val CONTROLS_AUTO_HIDE_MS = 3_000L
private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
private const val BUTTON_SKIP_DELTA_MS = 10_000L

private enum class ActivePlayerSheet {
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

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    initialVideoId: Long,
    initialQueue: List<Video>,
    availableVideoIds: Set<Long>,
    favoriteVideoIds: Set<Long>,
    videoPreferences: VideoPreferences,
    appSettings: AppSettings,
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
    onSetNightModeEnabled: (Boolean) -> Unit,
    onSetNightModeStrength: (Float) -> Unit,
    onSetSavedBrightness: (Float) -> Unit,
    onSetSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onMarkVideoSeen: (Long) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideo: (Video) -> Unit,
    onRequestDeleteVideo: (Video) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val persistScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val snackbarHostState = remember { SnackbarHostState() }

    // PiP mode observation
    val isInPipMode by VideoPipController.isInPipMode.collectAsStateWithLifecycle()

    // Queue state (preserving the folder/list the video was opened from)
    var queue by remember(initialQueue) {
        mutableStateOf(initialQueue)
    }
    var currentIndex by remember(initialVideoId, initialQueue) {
        val found = initialQueue.indexOfFirst { it.id == initialVideoId }
        mutableIntStateOf(if (found >= 0) found else 0)
    }
    val currentVideo: Video? = queue.getOrNull(currentIndex)
    val isFavorite = currentVideo?.id?.let { it in favoriteVideoIds } ?: false

    // Core & V3 Playback state
    var activeDecoderMode by remember { mutableStateOf(videoPreferences.decoderMode) }
    var aspectRatioMode by remember { mutableStateOf(videoPreferences.aspectRatioMode) }
    var orientationMode by remember { mutableStateOf(videoPreferences.orientationMode) }
    var repeatMode by remember { mutableStateOf(videoPreferences.repeatMode) }
    val autoPlayNext by rememberUpdatedState(videoPreferences.autoPlayNext)
    val doubleTapSeekSeconds by rememberUpdatedState(videoPreferences.doubleTapSeekSeconds)
    val configuredLongPressSpeed by rememberUpdatedState(videoPreferences.longPressSpeed)
    val longPressRampUp by rememberUpdatedState(videoPreferences.longPressRampUp)
    val rememberBrightness by rememberUpdatedState(videoPreferences.rememberBrightness)
    val backgroundPlayEnabled by rememberUpdatedState(videoPreferences.backgroundPlayEnabled)

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var activeLongPressDirection by remember { mutableStateOf<LongPressSeekDirection?>(null) }
    var preLongPressSpeed by remember { mutableFloatStateOf(1.0f) }
    var preLongPressWasPlaying by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(currentVideo?.durationMs ?: 0L) }
    var videoWidth by remember { mutableIntStateOf(currentVideo?.width ?: 0) }
    var videoHeight by remember { mutableIntStateOf(currentVideo?.height ?: 0) }

    // V3 Extras state
    var abRepeatState by remember { mutableStateOf(AbRepeatState()) }
    var isMirrored by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var showEqualizerOverlay by remember { mutableStateOf(false) }
    var sleepTimerState by remember { mutableStateOf(SleepTimerState()) }

    // Per-video subtitle & audio track state
    var subtitleTracks by remember { mutableStateOf<List<VideoSubtitleTrackOption>>(emptyList()) }
    var audioTracks by remember { mutableStateOf<List<VideoAudioTrackOption>>(emptyList()) }
    var subtitleDisabled by remember { mutableStateOf(false) }
    var selectedSubtitleKey by remember { mutableStateOf<String?>(null) }
    var externalSubtitleUri by remember { mutableStateOf<String?>(null) }
    var subtitleDelayMs by remember { mutableLongStateOf(0L) }
    var selectedAudioKey by remember { mutableStateOf<String?>(null) }
    var audioDelayMs by remember { mutableLongStateOf(0L) }
    var mediaReloadNonce by remember { mutableIntStateOf(0) }

    var currentBrightness by remember {
        mutableFloatStateOf(
            if (videoPreferences.rememberBrightness && videoPreferences.savedBrightness in 0.01f..1f) {
                videoPreferences.savedBrightness
            } else {
                0.5f
            }
        )
    }
    var currentVolumeFraction by remember {
        val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curV = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((curV.toFloat() / maxV.toFloat()).coerceIn(0f, 1f))
    }

    // UI overlay & sheet state
    var isLocked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showUnlockButton by remember { mutableStateOf(false) }
    var isSeekBarDragging by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var gestureFeedback by remember { mutableStateOf<VideoGestureFeedback?>(null) }
    var feedbackNonce by remember { mutableIntStateOf(0) }
    var isActivelyDraggingGesture by remember { mutableStateOf(false) }
    var isHandingOffToBackground by remember { mutableStateOf(false) }

    // For seamless HW <-> SW / external-subtitle / background-return reload at exact position
    var pendingReloadPosMs by remember { mutableStateOf<Long?>(null) }
    var pendingReloadPlayWhenReady by remember { mutableStateOf(true) }
    var failedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val latestCurrentVideo by rememberUpdatedState(currentVideo)
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestQueue by rememberUpdatedState(queue)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestSleepTimerState by rememberUpdatedState(sleepTimerState)
    val latestOnSaveWatchProgress by rememberUpdatedState(onSaveWatchProgress)
    val latestOnBack by rememberUpdatedState(onBack)

    // Dedicated ExoPlayer + AudioDelayProcessor recreated only when HW <-> SW decoder switches
    val engineHandle: VideoPlayerEngineHandle = remember(activeDecoderMode) {
        VideoPlayerEngineFactory.createWithExtras(context, activeDecoderMode, audioDelayMs)
    }
    val exoPlayer: ExoPlayer = engineHandle.player
    val audioDelayProcessor: AudioDelayProcessor = engineHandle.audioDelayProcessor

    // Hardware Equalizer & BassBoost bound to video ExoPlayer's audioSessionId
    val videoDspController = remember { ServiceAudioDspController() }
    var videoAudioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }

    DisposableEffect(Unit) {
        onDispose {
            videoDspController.release()
        }
    }

    LaunchedEffect(
        videoAudioSessionId,
        appSettings.equalizerEnabled,
        appSettings.equalizerBandsMb,
        appSettings.bassBoostStrength
    ) {
        if (videoAudioSessionId > 0) {
            videoDspController.bindToAudioSession(videoAudioSessionId)
            videoDspController.updateSettings(
                enabled = appSettings.equalizerEnabled,
                bandLevelsMb = appSettings.equalizerBandsMb.toIntArray(),
                bassBoostStrength = appSettings.bassBoostStrength
            )
        }
    }

    val showTransientFeedback: (VideoGestureFeedback) -> Unit = { fb ->
        gestureFeedback = fb
        feedbackNonce++
    }

    // Video Sleep Timer reusing SleepTimerManager
    val sleepTimerManager = remember(coroutineScope, exoPlayer) {
        SleepTimerManager(
            scope = coroutineScope,
            onStateUpdate = { transform -> sleepTimerState = transform(sleepTimerState) },
            onTimerExpired = {
                exoPlayer.pause()
                showTransientFeedback(
                    VideoGestureFeedback.StatusBadge(context.getString(R.string.video_timer_expired))
                )
            }
        )
    }

    DisposableEffect(sleepTimerManager) {
        onDispose {
            sleepTimerManager.cancel()
        }
    }

    val persistTrackPrefsNow: () -> Unit = {
        val vid = latestCurrentVideo?.id
        if (vid != null) {
            val prefs = VideoTrackPrefs(
                videoId = vid,
                subtitleDisabled = subtitleDisabled,
                subtitleTrackKey = selectedSubtitleKey,
                externalSubtitleUri = externalSubtitleUri,
                subtitleDelayMs = subtitleDelayMs,
                audioTrackKey = selectedAudioKey,
                audioDelayMs = audioDelayMs
            )
            persistScope.launch {
                withContext(NonCancellable) {
                    runCatching { onSaveTrackPrefs(prefs) }
                }
            }
        }
    }

    val saveCurrentProgressNow: (Long?, Long?) -> Unit = { explicitVideoId, explicitPos ->
        val vid = explicitVideoId ?: latestCurrentVideo?.id
        if (vid != null) {
            val rawPos = explicitPos ?: runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
            val rawDur = runCatching {
                val pDur = exoPlayer.duration
                if (pDur > 0L) pDur else latestCurrentVideo?.durationMs ?: 0L
            }.getOrDefault(latestCurrentVideo?.durationMs ?: 0L)
            val toPersist = computePositionToPersistMs(rawPos, rawDur)
            persistScope.launch {
                withContext(NonCancellable) {
                    runCatching { latestOnSaveWatchProgress(vid, toPersist) }
                }
            }
        }
    }

    // SAF File Picker for external subtitles (.srt, .vtt, .ass, .ssa)
    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            externalSubtitleUri = pickedUri.toString()
            subtitleDisabled = false
            selectedSubtitleKey = "external"
            pendingReloadPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            pendingReloadPlayWhenReady = exoPlayer.playWhenReady
            mediaReloadNonce++
            persistTrackPrefsNow()
            showTransientFeedback(
                VideoGestureFeedback.StatusBadge(context.getString(R.string.video_subtitles_loaded))
            )
        }
    }

    // Pause music player & consume any active background-video session on enter
    LaunchedEffect(Unit) {
        onPauseMusicPlayer()
        val snapshot = VideoBackgroundSessionBridge.consumeActiveSessionSnapshot()
        if (snapshot != null && snapshot.queue.isNotEmpty()) {
            queue = snapshot.queue
            currentIndex = snapshot.currentIndex.coerceIn(0, snapshot.queue.lastIndex)
            pendingReloadPosMs = snapshot.positionMs
            pendingReloadPlayWhenReady = snapshot.isPlaying
            mediaReloadNonce++
        }
    }

    // Handle back button: close equalizer overlay or side/bottom sheets first, protect locked mode, else exit
    BackHandler {
        when {
            showEqualizerOverlay -> showEqualizerOverlay = false
            activeSheet != ActivePlayerSheet.NONE -> {
                activeSheet = ActivePlayerSheet.NONE
                interactionNonce++
            }
            isLocked -> showUnlockButton = true
            else -> {
                saveCurrentProgressNow(null, null)
                onBack()
            }
        }
    }

    // Immersive fullscreen system bars + restore orientation & brightness on exit
    DisposableEffect(activity) {
        val window = activity?.window
        val initialOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val initialBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            if (videoPreferences.rememberBrightness && videoPreferences.savedBrightness in 0.01f..1f) {
                val attrs = window.attributes
                attrs.screenBrightness = videoPreferences.savedBrightness
                window.attributes = attrs
            }
        }

        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = initialBrightness
                window.attributes = attrs
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = initialOrientation
        }
    }

    // Re-hide status & navigation bars cleanly whenever controls hide or sheets/overlays close
    LaunchedEffect(activity, controlsVisible, activeSheet, showEqualizerOverlay, isInPipMode) {
        val window = activity?.window ?: return@LaunchedEffect
        if (!isInPipMode && !showEqualizerOverlay && activeSheet == ActivePlayerSheet.NONE) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Keep screen on ONLY while video is actively playing
    DisposableEffect(activity, isPlaying) {
        val window = activity?.window
        if (window != null) {
            if (isPlaying) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Orientation mode control
    LaunchedEffect(activity, orientationMode, videoWidth, videoHeight, currentVideo?.id) {
        val act = activity ?: return@LaunchedEffect
        val w = if (videoWidth > 0) videoWidth else currentVideo?.width ?: 0
        val h = if (videoHeight > 0) videoHeight else currentVideo?.height ?: 0
        act.requestedOrientation = when (orientationMode) {
            VideoOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            VideoOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            VideoOrientationMode.AUTO -> {
                if (w > 0 && h > 0 && w > h) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Register PiP RemoteAction callbacks & update auto-enter state
    val navigateToIndex: (Int) -> Unit = { targetIndex ->
        if (targetIndex in queue.indices && targetIndex != currentIndex) {
            saveCurrentProgressNow(null, null)
            abRepeatState = AbRepeatState()
            currentIndex = targetIndex
        }
    }

    DisposableEffect(context, activity, exoPlayer) {
        VideoPipController.registerPlayerCallbacks(
            context = context,
            onTogglePlayPause = {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                } else {
                    onPauseMusicPlayer()
                    exoPlayer.play()
                }
            },
            onPrevious = {
                val prevIdx = selectPreviousVideoIndex(latestCurrentIndex, latestQueue.size, latestRepeatMode)
                if (prevIdx != null) {
                    navigateToIndex(prevIdx)
                } else {
                    exoPlayer.seekTo(0L)
                }
            },
            onNext = {
                val nextIdx = selectNextVideoIndex(
                    currentIndex = latestCurrentIndex,
                    queueSize = latestQueue.size,
                    repeatMode = latestRepeatMode,
                    autoPlayNext = autoPlayNext,
                    isManualNext = true
                )
                if (nextIdx != null) {
                    navigateToIndex(nextIdx)
                }
            }
        )
        onDispose {
            VideoPipController.unregisterPlayerCallbacks(context, activity)
        }
    }

    LaunchedEffect(activity, isPlaying, videoWidth, videoHeight, isHandingOffToBackground) {
        VideoPipController.updatePlaybackState(
            activity = activity,
            isPlaying = isPlaying,
            width = videoWidth,
            height = videoHeight,
            autoEnterOnHome = !isHandingOffToBackground
        )
    }

    // Lifecycle observer: restore from background service on ON_RESUME; pause on ON_STOP when not handing off
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isHandingOffToBackground = false
                    val snapshot = VideoBackgroundSessionBridge.consumeActiveSessionSnapshot()
                    if (snapshot != null && snapshot.queue.isNotEmpty()) {
                        queue = snapshot.queue
                        currentIndex = snapshot.currentIndex.coerceIn(0, snapshot.queue.lastIndex)
                        pendingReloadPosMs = snapshot.positionMs
                        pendingReloadPlayWhenReady = snapshot.isPlaying
                        mediaReloadNonce++
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    if (!isHandingOffToBackground) {
                        saveCurrentProgressNow(null, null)
                        exoPlayer.pause()
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Attach ExoPlayer listener & release cleanly
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.playbackState != Player.STATE_ENDED) {
                    saveCurrentProgressNow(null, null)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                videoAudioSessionId = audioSessionId
            }

            override fun onTracksChanged(tracks: Tracks) {
                audioTracks = VideoTrackController.extractAudioTracks(tracks)
                subtitleTracks = VideoTrackController.extractSubtitleTracks(tracks)
                VideoTrackController.applyAudioTrackSelection(exoPlayer, selectedAudioKey)
                VideoTrackController.applySubtitleTrackSelection(exoPlayer, subtitleDisabled, selectedSubtitleKey)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0L) durationMs = d
                    if (exoPlayer.audioSessionId > 0) {
                        videoAudioSessionId = exoPlayer.audioSessionId
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    val finishedVideo = latestCurrentVideo
                    if (finishedVideo != null) {
                        saveCurrentProgressNow(finishedVideo.id, 0L)
                    }
                    // End-of-video sleep timer stops playback after current video finishes
                    if (latestSleepTimerState.mode == SleepTimerMode.END_OF_TRACK) {
                        sleepTimerManager.cancel()
                        controlsVisible = true
                        showTransientFeedback(
                            VideoGestureFeedback.StatusBadge(context.getString(R.string.video_timer_expired))
                        )
                        return
                    }
                    val nextIdx = selectNextVideoIndex(
                        currentIndex = latestCurrentIndex,
                        queueSize = latestQueue.size,
                        repeatMode = latestRepeatMode,
                        autoPlayNext = autoPlayNext,
                        isManualNext = false
                    )
                    when {
                        nextIdx == null -> controlsVisible = true
                        nextIdx == latestCurrentIndex -> {
                            exoPlayer.seekTo(0L)
                            exoPlayer.playWhenReady = true
                            exoPlayer.play()
                        }
                        else -> {
                            abRepeatState = AbRepeatState()
                            currentIndex = nextIdx
                        }
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                val brokenVideo = latestCurrentVideo ?: return
                val updatedFailed = failedVideoIds + brokenVideo.id
                failedVideoIds = updatedFailed

                val candidateNext = findNextNonFailedIndex(
                    currentIndex = latestCurrentIndex,
                    queue = latestQueue,
                    failedIds = updatedFailed,
                    repeatMode = latestRepeatMode
                )

                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    if (candidateNext != null) {
                        snackbarHostState.showSnackbar(
                            message = context.getString(R.string.video_player_error_skip, brokenVideo.title),
                            duration = SnackbarDuration.Short
                        )
                    } else {
                        snackbarHostState.showSnackbar(
                            message = context.getString(R.string.video_player_error_stop, brokenVideo.title),
                            duration = SnackbarDuration.Short
                        )
                    }
                }

                if (candidateNext != null) {
                    abRepeatState = AbRepeatState()
                    currentIndex = candidateNext
                } else {
                    controlsVisible = true
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            saveCurrentProgressNow(null, null)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Load media + per-video track/subtitle prefs + companion subtitle auto-discovery
    LaunchedEffect(exoPlayer, currentVideo?.id, mediaReloadNonce) {
        val video = currentVideo ?: return@LaunchedEffect
        onMarkVideoSeen(video.id)
        onPauseMusicPlayer()
        durationMs = video.durationMs
        videoWidth = video.width
        videoHeight = video.height

        val reloadPos = pendingReloadPosMs
        val isReload = reloadPos != null
        val startPositionMs: Long
        val shouldPlay: Boolean

        if (isReload) {
            startPositionMs = reloadPos!!.coerceAtLeast(0L)
            shouldPlay = pendingReloadPlayWhenReady
            pendingReloadPosMs = null
        } else {
            abRepeatState = AbRepeatState()
            // Restore remembered per-video track/subtitle preferences
            val savedPrefs = runCatching { onLoadTrackPrefs(video.id) }.getOrNull()
            subtitleDisabled = savedPrefs?.subtitleDisabled ?: false
            selectedSubtitleKey = savedPrefs?.subtitleTrackKey
            subtitleDelayMs = savedPrefs?.subtitleDelayMs ?: 0L
            selectedAudioKey = savedPrefs?.audioTrackKey
            audioDelayMs = savedPrefs?.audioDelayMs ?: 0L
            audioDelayProcessor.delayMs = audioDelayMs

            var resolvedExtSub = savedPrefs?.externalSubtitleUri
            if (resolvedExtSub == null && !subtitleDisabled) {
                val companion = VideoTrackController.findCompanionSubtitleUri(context, video)
                if (companion != null) {
                    resolvedExtSub = companion
                    selectedSubtitleKey = "external"
                    showTransientFeedback(
                        VideoGestureFeedback.StatusBadge(context.getString(R.string.video_subtitles_autoloaded))
                    )
                }
            }
            externalSubtitleUri = resolvedExtSub

            val savedFromDb = runCatching { onLoadWatchProgress(video.id) }.getOrDefault(video.watchedPositionMs)
            val resolved = resolveResumePositionMs(
                savedPositionMs = savedFromDb,
                durationMs = video.durationMs
            )
            startPositionMs = resolved
            shouldPlay = true
            if (resolved > 0L) {
                showTransientFeedback(
                    VideoGestureFeedback.StatusBadge(
                        context.getString(R.string.video_player_resumed_from, formatVideoTimestamp(resolved))
                    )
                )
            }
        }

        val mediaItemBuilder = MediaItem.Builder()
            .setMediaId(video.id.toString())
            .setUri(Uri.parse(video.contentUri))

        val extUri = externalSubtitleUri
        if (!extUri.isNullOrBlank()) {
            val subConfig = VideoTrackController.buildExternalSubtitleConfiguration(
                context = context,
                videoId = video.id,
                subtitleUriString = extUri,
                delayMs = subtitleDelayMs
            )
            if (subConfig != null) {
                mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
            }
        }

        positionMs = startPositionMs
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(mediaItemBuilder.build(), startPositionMs)
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
        exoPlayer.volume = if (isMuted) 0f else 1f
        exoPlayer.playWhenReady = shouldPlay
        exoPlayer.prepare()
    }

    // Apply playback speed changes with pitch kept at 1.0f
    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
    }

    // Apply ExoPlayer-only mute (never touches system AudioManager volume)
    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    // Position polling + AB Repeat loop enforcement (150ms when AB loop active, 250ms otherwise)
    LaunchedEffect(exoPlayer, isPlaying, abRepeatState) {
        while (isActive) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (!isSeekBarDragging) {
                positionMs = pos
            }
            if (dur > 0L) {
                durationMs = dur
            }
            val jumpTarget = resolveAbRepeatJumpTargetMs(abRepeatState, pos)
            if (jumpTarget != null && isPlaying) {
                exoPlayer.seekTo(jumpTarget)
                positionMs = jumpTarget
            }
            if (!isPlaying) break
            delay(if (abRepeatState.isLooping) 120L else 250L)
        }
    }

    // Persist watch progress to Room video_progress every 5 seconds while playing
    LaunchedEffect(exoPlayer, isPlaying, currentVideo?.id) {
        val vid = currentVideo?.id ?: return@LaunchedEffect
        if (!isPlaying) return@LaunchedEffect
        while (isActive) {
            delay(PROGRESS_SAVE_INTERVAL_MS)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: currentVideo.durationMs
            val toPersist = computePositionToPersistMs(pos, dur)
            runCatching { onSaveWatchProgress(vid, toPersist) }
        }
    }

    // React if active video is deleted
    LaunchedEffect(availableVideoIds) {
        if (availableVideoIds.isEmpty()) return@LaunchedEffect
        val active = currentVideo ?: return@LaunchedEffect
        if (active.id !in availableVideoIds) {
            val remaining = queue.filter { it.id in availableVideoIds }
            if (remaining.isEmpty()) {
                latestOnBack()
            } else {
                val nextIdx = currentIndex.coerceIn(0, remaining.lastIndex)
                queue = remaining
                currentIndex = nextIdx
            }
        }
    }

    // Auto-hide unlocked controls after 3 seconds while playing
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        isLocked,
        isSeekBarDragging,
        activeSheet,
        showEqualizerOverlay,
        interactionNonce
    ) {
        if (
            controlsVisible &&
            isPlaying &&
            !isLocked &&
            !isSeekBarDragging &&
            activeSheet == ActivePlayerSheet.NONE &&
            !showEqualizerOverlay
        ) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    // Auto-hide single unlock button in locked mode after 3 seconds
    LaunchedEffect(isLocked, showUnlockButton) {
        if (isLocked && showUnlockButton) {
            delay(CONTROLS_AUTO_HIDE_MS)
            showUnlockButton = false
        }
    }

    // Auto-dismiss transient gesture feedback HUD after 1.1s
    LaunchedEffect(feedbackNonce, isActivelyDraggingGesture) {
        if (!isActivelyDraggingGesture && gestureFeedback != null) {
            delay(1_100L)
            gestureFeedback = null
        }
    }

    // Long-press fast-forward (right half) and stepped rewind (left half) engine
    LaunchedEffect(activeLongPressDirection, exoPlayer) {
        val direction = activeLongPressDirection ?: return@LaunchedEffect
        val startedAtMs = SystemClock.elapsedRealtime()
        when (direction) {
            LongPressSeekDirection.FAST_FORWARD -> {
                var appliedSpeed = resolveLongPressSpeed(
                    configuredMaxSpeed = configuredLongPressSpeed,
                    rampUpEnabled = longPressRampUp,
                    heldDurationMs = 0L
                )
                onPauseMusicPlayer()
                exoPlayer.playbackParameters = PlaybackParameters(appliedSpeed, 1.0f)
                exoPlayer.playWhenReady = true
                exoPlayer.play()
                gestureFeedback = VideoGestureFeedback.LongPressFastForward(appliedSpeed)
                while (isActive) {
                    delay(150L)
                    val heldMs = SystemClock.elapsedRealtime() - startedAtMs
                    val targetSpeed = resolveLongPressSpeed(
                        configuredMaxSpeed = configuredLongPressSpeed,
                        rampUpEnabled = longPressRampUp,
                        heldDurationMs = heldMs
                    )
                    if (targetSpeed != appliedSpeed) {
                        appliedSpeed = targetSpeed
                        exoPlayer.playbackParameters = PlaybackParameters(appliedSpeed, 1.0f)
                        gestureFeedback = VideoGestureFeedback.LongPressFastForward(appliedSpeed)
                    }
                }
            }

            LongPressSeekDirection.REWIND -> {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                var rewindPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                while (isActive) {
                    val heldMs = SystemClock.elapsedRealtime() - startedAtMs
                    val targetSpeed = resolveLongPressSpeed(
                        configuredMaxSpeed = configuredLongPressSpeed,
                        rampUpEnabled = longPressRampUp,
                        heldDurationMs = heldMs
                    )
                    gestureFeedback = VideoGestureFeedback.LongPressRewind(targetSpeed)
                    val nextPos = calculateRewindStepPositionMs(
                        currentPositionMs = rewindPosMs,
                        speedMultiplier = targetSpeed,
                        stepIntervalMs = LONG_PRESS_REWIND_STEP_INTERVAL_MS
                    )
                    if (nextPos != rewindPosMs) {
                        rewindPosMs = nextPos
                        exoPlayer.seekTo(nextPos)
                        positionMs = nextPos
                    }
                    delay(LONG_PRESS_REWIND_STEP_INTERVAL_MS)
                }
            }
        }
    }

    val handleLongPressStart: (LongPressSeekDirection) -> Unit = { direction ->
        if (!isLocked && activeLongPressDirection == null) {
            preLongPressSpeed = playbackSpeed
            preLongPressWasPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady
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

    val handleLongPressEnd: () -> Unit = {
        if (activeLongPressDirection != null) {
            activeLongPressDirection = null
            isActivelyDraggingGesture = false
            gestureFeedback = null
            exoPlayer.playbackParameters = PlaybackParameters(preLongPressSpeed, 1.0f)
            if (preLongPressWasPlaying) {
                onPauseMusicPlayer()
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            } else {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
            }
        }
    }

    val handleCycleOrientation: () -> Unit = {
        val nextMode = orientationMode.next()
        orientationMode = nextMode
        onSetOrientationMode(nextMode)
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(context.getString(orientationModeLabelRes(nextMode)))
        )
    }

    // Reusable actions
    val handleAbRepeatClick: () -> Unit = {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
        val next = nextAbRepeatState(abRepeatState, pos, dur)
        abRepeatState = next
        val msg = when {
            next.isLooping -> {
                exoPlayer.seekTo(next.pointAMs ?: 0L)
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

    val handleToggleMirror: () -> Unit = {
        isMirrored = !isMirrored
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(
                context.getString(if (isMirrored) R.string.video_mirror_on else R.string.video_mirror_off)
            )
        )
    }

    val handleToggleMute: () -> Unit = {
        isMuted = !isMuted
        showTransientFeedback(
            VideoGestureFeedback.StatusBadge(
                context.getString(if (isMuted) R.string.video_muted_status else R.string.video_unmuted_status)
            )
        )
    }

    val handlePopupPlay: () -> Unit = {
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

    val handleBackgroundPlay: () -> Unit = {
        if (!backgroundPlayEnabled) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.video_bg_play_disabled))
            }
        } else if (queue.isNotEmpty()) {
            activeSheet = ActivePlayerSheet.NONE
            isHandingOffToBackground = true
            onPauseMusicPlayer()
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val wasPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady
            saveCurrentProgressNow(null, pos)
            exoPlayer.pause()
            VideoBackgroundSessionBridge.startBackgroundPlayback(
                context = context,
                handoff = BackgroundVideoHandoff(
                    queue = queue,
                    currentIndex = currentIndex,
                    positionMs = pos,
                    playbackSpeed = playbackSpeed,
                    isMuted = isMuted,
                    repeatMode = repeatMode,
                    playWhenReady = wasPlaying
                )
            )
            showTransientFeedback(
                VideoGestureFeedback.StatusBadge(context.getString(R.string.video_bg_play_started))
            )
            activity?.moveTaskToBack(true)
        }
    }

    val applyWindowBrightness: (Float) -> Unit = { fraction ->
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

    val applySystemVolume: (Float) -> Unit = { fraction ->
        val clamped = fraction.coerceIn(0f, 1f)
        currentVolumeFraction = clamped
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetVol = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
    }

    val canGoPrevious = remember(currentIndex, queue.size, repeatMode) {
        selectPreviousVideoIndex(currentIndex, queue.size, repeatMode) != null
    }
    val canGoNext = remember(currentIndex, queue.size, repeatMode, autoPlayNext) {
        selectNextVideoIndex(
            currentIndex = currentIndex,
            queueSize = queue.size,
            repeatMode = repeatMode,
            autoPlayNext = autoPlayNext,
            isManualNext = true
        ) != null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen")
    ) {
        // 1. Media3 PlayerView surface with Aspect Ratio, Mirror flip (video surface only), and Global Subtitle Styling
        VideoSurfaceContainer(
            exoPlayer = exoPlayer,
            aspectRatioMode = aspectRatioMode,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isMirrored = isMirrored,
            subtitleStyle = videoPreferences.subtitleStyle
        )

        // 2. Night Mode warm dim overlay (above video surface, below controls)
        if (videoPreferences.nightModeEnabled) {
            val dimAlpha = (videoPreferences.nightModeStrength * 0.72f).coerceIn(0.08f, 0.68f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF2B1400).copy(alpha = dimAlpha))
                    .testTag("video_night_mode_overlay")
            )
        }

        // Hide all gesture layers, overlays, and sheets while inside Picture-in-Picture window
        if (!isInPipMode) {
            // 3. Full-screen gesture layer
            VideoGestureSurface(
                isLocked = isLocked,
                currentPositionMs = positionMs,
                durationMs = durationMs,
                onSingleTap = {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) interactionNonce++
                },
                onLockedTap = {
                    showUnlockButton = !showUnlockButton
                },
                onDoubleTapRewind = {
                    val deltaMs = doubleTapSeekSeconds * 1_000L
                    val target = (exoPlayer.currentPosition - deltaMs).coerceAtLeast(0L)
                    exoPlayer.seekTo(target)
                    positionMs = target
                    showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(doubleTapSeekSeconds))
                },
                onDoubleTapForward = {
                    val deltaMs = doubleTapSeekSeconds * 1_000L
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                    val target = if (dur > 0L) {
                        (exoPlayer.currentPosition + deltaMs).coerceAtMost(dur)
                    } else {
                        exoPlayer.currentPosition + deltaMs
                    }
                    exoPlayer.seekTo(target)
                    positionMs = target
                    showTransientFeedback(VideoGestureFeedback.DoubleTapForward(doubleTapSeekSeconds))
                },
                onDoubleTapCenter = {
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                        showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = false))
                    } else {
                        onPauseMusicPlayer()
                        exoPlayer.play()
                        showTransientFeedback(VideoGestureFeedback.PlayPauseToggle(isPlaying = true))
                    }
                },
                onLongPressStart = handleLongPressStart,
                onLongPressEnd = handleLongPressEnd,
                onDragStartBrightness = {
                    isActivelyDraggingGesture = true
                    val currentAttr = activity?.window?.attributes?.screenBrightness
                        ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    if (currentAttr in 0.01f..1.0f) currentAttr else currentBrightness
                },
                onAdjustBrightness = { fraction ->
                    applyWindowBrightness(fraction)
                    gestureFeedback = VideoGestureFeedback.Brightness((fraction.coerceIn(0.01f, 1f) * 100f).roundToInt().coerceIn(1, 100))
                    feedbackNonce++
                },
                onDragStartVolume = {
                    isActivelyDraggingGesture = true
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                },
                onAdjustVolume = { fraction ->
                    applySystemVolume(fraction)
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val targetVol = (fraction.coerceIn(0f, 1f) * maxVol).roundToInt().coerceIn(0, maxVol)
                    val pct = ((targetVol.toFloat() / maxVol.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                    gestureFeedback = VideoGestureFeedback.Volume(pct)
                    feedbackNonce++
                },
                onHorizontalSeekPreview = { targetMs, deltaMs ->
                    isActivelyDraggingGesture = true
                    gestureFeedback = VideoGestureFeedback.Seek(
                        targetMs = targetMs,
                        durationMs = durationMs,
                        deltaMs = deltaMs
                    )
                    feedbackNonce++
                },
                onHorizontalSeekCommit = { targetMs ->
                    exoPlayer.seekTo(targetMs)
                    positionMs = targetMs
                },
                onPinchAspectRatio = { newMode ->
                    if (aspectRatioMode != newMode) {
                        aspectRatioMode = newMode
                        onSetAspectRatioMode(newMode)
                    }
                    showTransientFeedback(
                        VideoGestureFeedback.StatusBadge(context.getString(aspectRatioLabelRes(newMode)))
                    )
                },
                onGestureEnded = {
                    isActivelyDraggingGesture = false
                    feedbackNonce++
                }
            )

            // 4. Custom Compose Controls Overlay
            VideoPlayerControlsOverlay(
                fileName = currentVideo?.displayName?.ifBlank { currentVideo.title } ?: "",
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                positionMs = positionMs,
                durationMs = durationMs,
                hasPrevious = canGoPrevious,
                hasNext = canGoNext,
                isLocked = isLocked,
                controlsVisible = controlsVisible,
                showUnlockButton = showUnlockButton,
                playbackSpeed = playbackSpeed,
                aspectRatioMode = aspectRatioMode,
                orientationMode = orientationMode,
                decoderMode = activeDecoderMode,
                repeatMode = repeatMode,
                abRepeatState = abRepeatState,
                hasActiveSubtitles = !subtitleDisabled && (subtitleTracks.isNotEmpty() || !externalSubtitleUri.isNullOrBlank()),
                sleepTimerState = sleepTimerState,
                onBack = {
                    saveCurrentProgressNow(null, null)
                    onBack()
                },
                onTogglePlayPause = {
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    } else {
                        onPauseMusicPlayer()
                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            exoPlayer.seekTo(0L)
                        }
                        exoPlayer.play()
                    }
                },
                onPrevious = {
                    val prevIdx = selectPreviousVideoIndex(currentIndex, queue.size, repeatMode)
                    if (prevIdx != null) {
                        navigateToIndex(prevIdx)
                    } else {
                        exoPlayer.seekTo(0L)
                        positionMs = 0L
                    }
                },
                onNext = {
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
                },
                onRewind10s = {
                    val target = (exoPlayer.currentPosition - BUTTON_SKIP_DELTA_MS).coerceAtLeast(0L)
                    exoPlayer.seekTo(target)
                    positionMs = target
                    showTransientFeedback(VideoGestureFeedback.DoubleTapRewind(10))
                },
                onForward10s = {
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                    val target = if (dur > 0L) {
                        (exoPlayer.currentPosition + BUTTON_SKIP_DELTA_MS).coerceAtMost(dur)
                    } else {
                        exoPlayer.currentPosition + BUTTON_SKIP_DELTA_MS
                    }
                    exoPlayer.seekTo(target)
                    positionMs = target
                    showTransientFeedback(VideoGestureFeedback.DoubleTapForward(10))
                },
                onSeekBarDragActive = { active -> isSeekBarDragging = active },
                onSeekToCommit = { targetMs ->
                    exoPlayer.seekTo(targetMs)
                    positionMs = targetMs
                },
                onLock = {
                    handleLongPressEnd()
                    isLocked = true
                    controlsVisible = false
                    showUnlockButton = true
                },
                onUnlock = {
                    isLocked = false
                    showUnlockButton = false
                    controlsVisible = true
                    interactionNonce++
                },
                onCycleOrientation = handleCycleOrientation,
                onOpenSpeedSheet = { activeSheet = ActivePlayerSheet.SPEED },
                onOpenAspectRatioSheet = { activeSheet = ActivePlayerSheet.ASPECT_RATIO },
                onOpenRepeatModeSheet = { activeSheet = ActivePlayerSheet.REPEAT_MODE },
                onOpenDecoderSheet = { activeSheet = ActivePlayerSheet.DECODER },
                onOpenSubtitlesSheet = { activeSheet = ActivePlayerSheet.SUBTITLES },
                onOpenTimerSheet = { activeSheet = ActivePlayerSheet.TIMER },
                onOpenToolsDrawer = {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    currentVolumeFraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                    activeSheet = ActivePlayerSheet.TOOLS_DRAWER
                },
                onUserInteraction = { interactionNonce++ }
            )

            // 5. Center Gesture / Status HUD Overlay
            VideoGestureOverlayHud(feedback = gestureFeedback)

            // 6. Local SnackbarHost
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }

            // 7. Right-docked Tools Side Panel (closes on outside tap or Back)
            AnimatedVisibility(
                visible = activeSheet == ActivePlayerSheet.TOOLS_DRAWER,
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(150)),
                modifier = Modifier.fillMaxSize()
            ) {
                VideoToolsDrawerSheet(
                    isFavorite = isFavorite,
                    abRepeatState = abRepeatState,
                    equalizerEnabled = appSettings.equalizerEnabled,
                    nightModeEnabled = videoPreferences.nightModeEnabled,
                    isMirrored = isMirrored,
                    orientationMode = orientationMode,
                    isMuted = isMuted,
                    playbackSpeed = playbackSpeed,
                    sleepTimerState = sleepTimerState,
                    repeatMode = repeatMode,
                    decoderMode = activeDecoderMode,
                    brightnessFraction = currentBrightness,
                    volumeFraction = currentVolumeFraction,
                    backgroundPlayEnabled = backgroundPlayEnabled,
                    onOpenAudioTrack = { activeSheet = ActivePlayerSheet.AUDIO_TRACK },
                    onOpenSubtitles = { activeSheet = ActivePlayerSheet.SUBTITLES },
                    onBackgroundPlay = handleBackgroundPlay,
                    onPopupPlay = handlePopupPlay,
                    onToggleFavorite = {
                        currentVideo?.let { vid ->
                            val willBeFav = !isFavorite
                            onToggleFavoriteVideo(vid.id)
                            showTransientFeedback(
                                VideoGestureFeedback.StatusBadge(
                                    context.getString(
                                        if (willBeFav) R.string.video_tools_favorite_added
                                        else R.string.video_tools_favorite_removed
                                    )
                                )
                            )
                        }
                    },
                    onDelete = { currentVideo?.let(onRequestDeleteVideo) },
                    onAbRepeatClick = handleAbRepeatClick,
                    onOpenEqualizer = {
                        activeSheet = ActivePlayerSheet.NONE
                        showEqualizerOverlay = true
                    },
                    onOpenTimer = { activeSheet = ActivePlayerSheet.TIMER },
                    onOpenNightMode = { activeSheet = ActivePlayerSheet.NIGHT_MODE },
                    onToggleMirror = handleToggleMirror,
                    onCycleOrientation = handleCycleOrientation,
                    onToggleMute = handleToggleMute,
                    onOpenSpeed = { activeSheet = ActivePlayerSheet.SPEED },
                    onSelectRepeatMode = { mode ->
                        repeatMode = mode
                        onSetRepeatMode(mode)
                        showTransientFeedback(
                            VideoGestureFeedback.StatusBadge(context.getString(repeatModeLabelRes(mode)))
                        )
                    },
                    onBrightnessChange = applyWindowBrightness,
                    onVolumeChange = applySystemVolume,
                    onSelectDecoder = { newMode ->
                        if (newMode != activeDecoderMode) {
                            pendingReloadPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            pendingReloadPlayWhenReady = exoPlayer.playWhenReady
                            activeDecoderMode = newMode
                            onSetDecoderMode(newMode)
                            showTransientFeedback(
                                VideoGestureFeedback.StatusBadge(
                                    "${context.getString(R.string.video_player_decoder_label)}: ${context.getString(decoderShortLabelRes(newMode))}"
                                )
                            )
                        }
                    },
                    onInfo = { currentVideo?.let(onShowVideoInfo) },
                    onShare = { currentVideo?.let(onShareVideo) },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            // 8. Full-screen Equalizer overlay bound directly to video ExoPlayer audio session
            if (showEqualizerOverlay) {
                EqualizerScreen(
                    settings = appSettings,
                    onBack = {
                        showEqualizerOverlay = false
                        interactionNonce++
                    },
                    onSetEnabled = onSetEqualizerEnabled,
                    onSelectPreset = onSelectEqualizerPreset,
                    onSetBandLevel = onSetEqualizerBandLevel,
                    onSetBassBoost = onSetBassBoostStrength
                )
            }
        }
    }

    // Bottom sheets (suppressed in PiP)
    if (!isInPipMode) {
        when (activeSheet) {
            ActivePlayerSheet.TOOLS_DRAWER -> Unit

            ActivePlayerSheet.SPEED -> {
                VideoSpeedBottomSheet(
                    currentSpeed = playbackSpeed,
                    onSpeedChange = { speed -> playbackSpeed = speed.coerceIn(0.25f, 8.0f) },
                    onResetTo1x = { playbackSpeed = 1.0f },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.ASPECT_RATIO -> {
                VideoAspectRatioBottomSheet(
                    currentMode = aspectRatioMode,
                    onSelectMode = { mode ->
                        aspectRatioMode = mode
                        onSetAspectRatioMode(mode)
                        showTransientFeedback(
                            VideoGestureFeedback.StatusBadge(context.getString(aspectRatioLabelRes(mode)))
                        )
                    },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.REPEAT_MODE -> {
                VideoRepeatModeBottomSheet(
                    currentMode = repeatMode,
                    onSelectMode = { mode ->
                        repeatMode = mode
                        onSetRepeatMode(mode)
                        showTransientFeedback(
                            VideoGestureFeedback.StatusBadge(context.getString(repeatModeLabelRes(mode)))
                        )
                    },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.DECODER -> {
                VideoDecoderBottomSheet(
                    currentMode = activeDecoderMode,
                    onSelectMode = { newMode ->
                        if (newMode != activeDecoderMode) {
                            pendingReloadPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            pendingReloadPlayWhenReady = exoPlayer.playWhenReady
                            activeDecoderMode = newMode
                            onSetDecoderMode(newMode)
                            showTransientFeedback(
                                VideoGestureFeedback.StatusBadge(
                                    "${context.getString(R.string.video_player_decoder_label)}: ${context.getString(decoderShortLabelRes(newMode))}"
                                )
                            )
                        }
                    },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.NIGHT_MODE -> {
                VideoNightModeSheet(
                    enabled = videoPreferences.nightModeEnabled,
                    strength = videoPreferences.nightModeStrength,
                    onSetEnabled = onSetNightModeEnabled,
                    onSetStrength = onSetNightModeStrength,
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.SUBTITLES -> {
                VideoSubtitleSheet(
                    tracks = subtitleTracks,
                    subtitleDisabled = subtitleDisabled,
                    selectedTrackKey = selectedSubtitleKey,
                    subtitleDelayMs = subtitleDelayMs,
                    style = videoPreferences.subtitleStyle,
                    onDisableSubtitles = {
                        subtitleDisabled = true
                        VideoTrackController.applySubtitleTrackSelection(exoPlayer, true, null)
                        persistTrackPrefsNow()
                    },
                    onSelectTrack = { track ->
                        subtitleDisabled = false
                        selectedSubtitleKey = track.key
                        VideoTrackController.applySubtitleTrackSelection(exoPlayer, false, track.key)
                        persistTrackPrefsNow()
                    },
                    onPickSubtitleFile = {
                        subtitlePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onAdjustDelay = { newDelay ->
                        val clamped = newDelay.coerceIn(-10_000L, 10_000L)
                        subtitleDelayMs = clamped
                        persistTrackPrefsNow()
                        if (!externalSubtitleUri.isNullOrBlank()) {
                            pendingReloadPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            pendingReloadPlayWhenReady = exoPlayer.playWhenReady
                            mediaReloadNonce++
                        }
                    },
                    onUpdateStyle = onSetSubtitleStyle,
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.AUDIO_TRACK -> {
                VideoAudioTrackSheet(
                    tracks = audioTracks,
                    selectedTrackKey = selectedAudioKey,
                    audioDelayMs = audioDelayMs,
                    onSelectTrack = { track ->
                        selectedAudioKey = track.key
                        VideoTrackController.applyAudioTrackSelection(exoPlayer, track.key)
                        persistTrackPrefsNow()
                    },
                    onAdjustDelay = { newDelay ->
                        val clamped = newDelay.coerceIn(-3_000L, 3_000L)
                        audioDelayMs = clamped
                        audioDelayProcessor.delayMs = clamped
                        // Flush audio pipeline at exact current position so lip-sync delay applies immediately
                        exoPlayer.seekTo(exoPlayer.currentPosition.coerceAtLeast(0L))
                        persistTrackPrefsNow()
                    },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.TIMER -> {
                VideoSleepTimerSheet(
                    timerState = sleepTimerState,
                    onStartMinutes = { mins -> sleepTimerManager.startMinutes(mins) },
                    onSetEndOfVideo = { sleepTimerManager.setEndOfTrack() },
                    onCancel = { sleepTimerManager.cancel() },
                    onDismiss = {
                        activeSheet = ActivePlayerSheet.NONE
                        interactionNonce++
                    }
                )
            }

            ActivePlayerSheet.NONE -> Unit
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoSurfaceContainer(
    exoPlayer: ExoPlayer,
    aspectRatioMode: VideoAspectRatioMode,
    videoWidth: Int,
    videoHeight: Int,
    isMirrored: Boolean,
    subtitleStyle: SubtitleStyleSettings
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val containerModifier = when (aspectRatioMode) {
            VideoAspectRatioMode.FIT,
            VideoAspectRatioMode.FILL,
            VideoAspectRatioMode.ZOOM -> Modifier.fillMaxSize()

            VideoAspectRatioMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
            VideoAspectRatioMode.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
            VideoAspectRatioMode.ORIGINAL -> {
                if (videoWidth > 0 && videoHeight > 0) {
                    val nativeWidthDp = with(density) { videoWidth.toDp() }.coerceAtMost(maxWidth)
                    val nativeHeightDp = with(density) { videoHeight.toDp() }.coerceAtMost(maxHeight)
                    Modifier.size(width = nativeWidthDp, height = nativeHeightDp)
                } else {
                    Modifier.fillMaxSize()
                }
            }
        }

        val resizeMode = when (aspectRatioMode) {
            VideoAspectRatioMode.FIT,
            VideoAspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT

            VideoAspectRatioMode.FILL,
            VideoAspectRatioMode.RATIO_16_9,
            VideoAspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL

            VideoAspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }

        val bottomPaddingPx = with(density) { subtitleStyle.bottomPaddingDp.dp.roundToPx() }

        Box(
            modifier = containerModifier,
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        this.resizeMode = resizeMode
                        player = exoPlayer
                    }
                },
                update = { playerView ->
                    if (playerView.player !== exoPlayer) {
                        playerView.player = exoPlayer
                    }
                    if (playerView.resizeMode != resizeMode) {
                        playerView.resizeMode = resizeMode
                    }
                    // Horizontal mirror applied only to videoSurfaceView so subtitles stay readable
                    val targetScaleX = if (isMirrored) -1f else 1f
                    playerView.videoSurfaceView?.let { surface ->
                        if (surface.scaleX != targetScaleX) {
                            surface.scaleX = targetScaleX
                        }
                    }
                    // Apply global SubtitleStyleSettings to Media3 SubtitleView
                    playerView.subtitleView?.let { sv ->
                        sv.setStyle(
                            CaptionStyleCompat(
                                subtitleStyle.textColor.argb,
                                subtitleStyle.background.argb,
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK,
                                null
                            )
                        )
                        sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleStyle.textSizeSp)
                        sv.setPadding(0, 0, 0, bottomPaddingPx)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun findNextNonFailedIndex(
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

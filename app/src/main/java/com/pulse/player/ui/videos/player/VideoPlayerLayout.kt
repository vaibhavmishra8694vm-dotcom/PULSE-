package com.pulse.player.ui.videos.player

import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pulse.player.R
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.ui.equalizer.EqualizerScreen
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseTheme
import com.pulse.player.ui.videos.player.engine.VideoEngine
import kotlin.math.roundToInt

@Composable
internal fun VideoPlayerLayout(
    state: VideoPlayerState,
    appSettings: AppSettings,
    isInPipMode: Boolean,
    onPickSubtitleFile: () -> Unit,
    onSetNightModeEnabled: (Boolean) -> Unit,
    onSetNightModeStrength: (Float) -> Unit,
    onSetSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideo: (Video) -> Unit,
    onRequestDeleteVideo: (Video) -> Unit,
    useTrashDeleteLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val videoPrefs = state.videoPreferences

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen")
    ) {
        // 1. Engine-agnostic video rendering surface with Aspect Ratio, Mirror flip, and Subtitle Styling
        VideoSurfaceContainer(
            engine = state.engine,
            aspectRatioMode = state.aspectRatioMode,
            videoWidth = state.videoWidth,
            videoHeight = state.videoHeight
        )

        // 2. Night Mode warm dim overlay (above video surface, below controls)
        if (videoPrefs.nightModeEnabled) {
            val dimAlpha = (videoPrefs.nightModeStrength * 0.72f).coerceIn(0.08f, 0.68f)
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
                isLocked = state.isLocked,
                isSeekEnabled = !state.isLiveOrUnseekable,
                currentPositionMsProvider = { state.effectiveCurrentPositionMs() },
                durationMsProvider = { state.durationMs },
                onSingleTap = {
                    state.controlsVisible = !state.controlsVisible
                    if (state.controlsVisible) state.interactionNonce++
                },
                onLockedTap = {
                    state.showUnlockButton = !state.showUnlockButton
                },
                onDoubleTapRewind = state::handleDoubleTapRewind,
                onDoubleTapForward = state::handleDoubleTapForward,
                onDoubleTapCenter = state::handleDoubleTapCenter,
                onLongPressStart = state::handleLongPressStart,
                onLongPressEnd = state::handleLongPressEnd,
                onDragStartBrightness = {
                    state.isActivelyDraggingGesture = true
                    state.readCurrentBrightnessFraction()
                },
                onAdjustBrightness = { fraction ->
                    state.applyWindowBrightness(fraction)
                    val pct = (fraction.coerceIn(0.01f, 1f) * 100f).roundToInt().coerceIn(1, 100)
                    state.showTransientFeedback(VideoGestureFeedback.Brightness(pct))
                },
                onDragStartVolume = {
                    state.isActivelyDraggingGesture = true
                    state.readSystemVolumeFraction()
                },
                onAdjustVolume = { fraction ->
                    state.applySystemVolume(fraction)
                    val maxVol = state.audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val targetVol = (fraction.coerceIn(0f, 1f) * maxVol).roundToInt().coerceIn(0, maxVol)
                    val pct = ((targetVol.toFloat() / maxVol.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                    state.showTransientFeedback(VideoGestureFeedback.Volume(pct))
                },
                onHorizontalSeekPreview = { targetMs, deltaMs ->
                    state.isActivelyDraggingGesture = true
                    state.showTransientFeedback(
                        VideoGestureFeedback.Seek(
                            targetMs = targetMs,
                            durationMs = state.durationMs,
                            deltaMs = deltaMs
                        )
                    )
                },
                onHorizontalSeekCommit = { targetMs ->
                    state.handleSeekCommit(targetMs)
                    if (state.gestureFeedback is VideoGestureFeedback.Seek) {
                        state.gestureFeedback = null
                    }
                },
                onPinchAspectRatio = state::handleSelectAspectRatio,
                onGestureEnded = {
                    state.isActivelyDraggingGesture = false
                    if (state.gestureFeedback is VideoGestureFeedback.Seek) {
                        state.gestureFeedback = null
                    } else {
                        state.feedbackNonce++
                    }
                }
            )

            // 4. Custom Compose Controls Overlay
            VideoPlayerControlsOverlay(
                fileName = state.currentVideo?.displayName?.ifBlank { state.currentVideo?.title.orEmpty() } ?: "",
                isPlaying = state.isPlaying,
                isEnded = state.isEnded,
                isBuffering = state.isBuffering,
                positionMsProvider = { state.positionMs },
                durationMsProvider = { state.durationMs },
                hasPrevious = state.canGoPrevious,
                hasNext = state.canGoNext,
                isLiveStream = state.isLiveOrUnseekable,
                isLocked = state.isLocked,
                controlsVisible = state.controlsVisible && state.activeSheet != ActivePlayerSheet.TOOLS_DRAWER,
                showUnlockButton = state.showUnlockButton,
                playbackSpeed = state.playbackSpeed,
                aspectRatioMode = state.aspectRatioMode,
                orientationMode = state.orientationMode,
                decoderMode = state.activeDecoderMode,
                repeatMode = state.repeatMode,
                abRepeatState = state.abRepeatState,
                hasActiveSubtitles = !state.subtitleDisabled &&
                    (state.subtitleTracks.isNotEmpty() || !state.externalSubtitleUri.isNullOrBlank()),
                sleepTimerState = state.sleepTimerState,
                onBack = {
                    state.saveCurrentProgressNow()
                    state.onBack()
                },
                onTogglePlayPause = state::handleTogglePlayPause,
                onPrevious = state::handlePrevious,
                onNext = state::handleNext,
                onRewind10s = state::handleRewind10s,
                onForward10s = state::handleForward10s,
                onSeekBarDragActive = { active -> state.isSeekBarDragging = active },
                onSeekToCommit = state::handleSeekCommit,
                onLock = {
                    state.handleLongPressEnd()
                    state.isSeekBarDragging = false
                    if (state.gestureFeedback is VideoGestureFeedback.Seek) {
                        state.gestureFeedback = null
                    }
                    state.isLocked = true
                    state.controlsVisible = false
                    state.showUnlockButton = true
                },
                onUnlock = {
                    state.isLocked = false
                    state.showUnlockButton = false
                    state.controlsVisible = true
                    state.interactionNonce++
                },
                onCycleOrientation = state::handleCycleOrientation,
                onOpenSpeedSheet = { state.activeSheet = ActivePlayerSheet.SPEED },
                onOpenAspectRatioSheet = { state.activeSheet = ActivePlayerSheet.ASPECT_RATIO },
                onOpenRepeatModeSheet = { state.activeSheet = ActivePlayerSheet.REPEAT_MODE },
                onOpenDecoderSheet = { state.activeSheet = ActivePlayerSheet.DECODER },
                onOpenSubtitlesSheet = { state.activeSheet = ActivePlayerSheet.SUBTITLES },
                onOpenTimerSheet = { state.activeSheet = ActivePlayerSheet.TIMER },
                onOpenToolsDrawer = {
                    state.currentVolumeFraction = state.readSystemVolumeFraction()
                    state.controlsVisible = false
                    state.activeSheet = ActivePlayerSheet.TOOLS_DRAWER
                },
                onUserInteraction = { state.interactionNonce++ },
                scrubPreviewSource = state.currentScrubPreviewSource,
                scrubPreviewLoader = state.scrubPreviewLoader
            )

            // 5. Center Gesture / Status HUD Overlay
            VideoGestureOverlayHud(
                feedback = state.gestureFeedback,
                scrubPreviewSource = state.currentScrubPreviewSource,
                scrubPreviewLoader = state.scrubPreviewLoader
            )

            // 5b. Network Stream Error / Offline Overlay with Retry
            if (state.streamErrorMessage != null || state.isStreamOfflineError) {
                NetworkStreamErrorOverlay(
                    isOffline = state.isStreamOfflineError,
                    detailMessage = state.streamErrorMessage,
                    onRetry = state::retryCurrentStream,
                    onBack = state.onBack
                )
            } else if (state.terminalErrorReason != null) {
                val hasNextVideo = findNextNonFailedIndex(
                    currentIndex = state.currentIndex,
                    queue = state.queue,
                    failedIds = state.failedVideoIds,
                    repeatMode = state.repeatMode
                ) != null
                PlaybackErrorOverlay(
                    reason = state.terminalErrorReason!!,
                    canTryOtherEngine = state.canTryOtherEngineAfterError(),
                    hasNextVideo = hasNextVideo,
                    onRetry = state::retryAfterTerminalError,
                    onTryOtherEngine = state::tryOtherEngineAfterTerminalError,
                    onSkip = state::skipAfterTerminalError
                )
            }

            val themeColors = PulseTheme.colors
            val reduceMotion = PulseTheme.reduceMotion

            // 6. Right-docked Tools Side Panel (closes on outside tap or Back)
            AnimatedVisibility(
                visible = state.activeSheet == ActivePlayerSheet.TOOLS_DRAWER,
                enter = slideInHorizontally(
                    animationSpec = PulseMotion.sheetSpring(reduceMotion),
                    initialOffsetX = { it / 2 }
                ) + fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
                exit = slideOutHorizontally(
                    animationSpec = PulseMotion.standardTween(reduceMotion),
                    targetOffsetX = { it / 2 }
                ) + fadeOut(animationSpec = PulseMotion.fastTween(reduceMotion)),
                modifier = Modifier.fillMaxSize()
            ) {
                VideoToolsDrawerSheet(
                    isFavorite = state.isFavorite,
                    abRepeatState = state.abRepeatState,
                    equalizerEnabled = appSettings.equalizerEnabled,
                    nightModeEnabled = videoPrefs.nightModeEnabled,
                    isMirrored = state.isMirrored,
                    orientationMode = state.orientationMode,
                    isMuted = state.isMuted,
                    playbackSpeed = state.playbackSpeed,
                    sleepTimerState = state.sleepTimerState,
                    repeatMode = state.repeatMode,
                    decoderMode = state.activeDecoderMode,
                    activeEngineType = state.activeEngineType,
                    supportsEqualizer = state.engine.supportsEqualizer,
                    brightnessFraction = state.currentBrightness,
                    volumeFraction = state.currentVolumeFraction,
                    backgroundPlayEnabled = state.backgroundPlayEnabled,
                    useTrashDeleteLabel = useTrashDeleteLabel,
                    isNetworkStream = state.isNetworkStream,
                    isLiveStream = state.isLiveOrUnseekable,
                    onOpenAudioTrack = { state.activeSheet = ActivePlayerSheet.AUDIO_TRACK },
                    onOpenSubtitles = { state.activeSheet = ActivePlayerSheet.SUBTITLES },
                    onBackgroundPlay = state::handleBackgroundPlay,
                    onPopupPlay = state::handlePopupPlay,
                    onToggleFavorite = {
                        state.currentVideo?.let { vid ->
                            val willBeFav = !state.isFavorite
                            state.onToggleFavoriteVideo(vid.id)
                            state.showTransientFeedback(
                                VideoGestureFeedback.StatusBadge(
                                    state.context.getString(
                                        if (willBeFav) R.string.video_tools_favorite_added
                                        else R.string.video_tools_favorite_removed
                                    )
                                )
                            )
                        }
                    },
                    onDelete = { state.currentVideo?.let(onRequestDeleteVideo) },
                    onAbRepeatClick = state::handleAbRepeatClick,
                    onOpenEqualizer = {
                        state.activeSheet = ActivePlayerSheet.NONE
                        state.showEqualizerOverlay = true
                    },
                    onOpenTimer = { state.activeSheet = ActivePlayerSheet.TIMER },
                    onOpenNightMode = { state.activeSheet = ActivePlayerSheet.NIGHT_MODE },
                    onToggleMirror = state::handleToggleMirror,
                    onCycleOrientation = state::handleCycleOrientation,
                    onToggleMute = state::handleToggleMute,
                    onOpenSpeed = { state.activeSheet = ActivePlayerSheet.SPEED },
                    onSelectRepeatMode = state::handleSelectRepeatMode,
                    onOpenRepeatMode = { state.activeSheet = ActivePlayerSheet.REPEAT_MODE },
                    onBrightnessChange = state::applyWindowBrightness,
                    onVolumeChange = state::applySystemVolume,
                    onSelectDecoder = state::handleSelectDecoder,
                    onSwitchEngine = state::handleSwitchToOtherEngine,
                    onInfo = { state.currentVideo?.let(onShowVideoInfo) },
                    onShare = { state.currentVideo?.let(onShareVideo) },
                    onDismiss = state::dismissSheetAndTouch
                )
            }

            // 7. In-player option sheets (Speed, Aspect Ratio, Repeat, Decoder, Subtitles, Audio, Night Mode, Timer)
            val activeModalSheet = state.activeSheet.takeIf {
                it != ActivePlayerSheet.NONE && it != ActivePlayerSheet.TOOLS_DRAWER
            }
            var lastModalSheet by remember { mutableStateOf<ActivePlayerSheet?>(null) }
            if (activeModalSheet != null) {
                lastModalSheet = activeModalSheet
            }
            AnimatedVisibility(
                visible = activeModalSheet != null,
                enter = slideInVertically(
                    animationSpec = PulseMotion.sheetSpring(reduceMotion),
                    initialOffsetY = { it / 3 }
                ) + fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
                exit = slideOutVertically(
                    animationSpec = PulseMotion.standardTween(reduceMotion),
                    targetOffsetY = { it / 3 }
                ) + fadeOut(animationSpec = PulseMotion.fastTween(reduceMotion)),
                modifier = Modifier.fillMaxSize()
            ) {
                VideoPlayerActiveSheets(
                    activeSheet = activeModalSheet ?: lastModalSheet ?: ActivePlayerSheet.NONE,
                    state = state,
                    onPickSubtitleFile = onPickSubtitleFile,
                    onSetNightModeEnabled = onSetNightModeEnabled,
                    onSetNightModeStrength = onSetNightModeStrength,
                    onSetSubtitleStyle = onSetSubtitleStyle
                )
            }

            // 8. Local SnackbarHost (rendered above drawer and modal sheets so feedback is never obscured)
            SnackbarHost(
                hostState = state.snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = PulseShapes.Medium,
                    containerColor = themeColors.snackbarBackground,
                    contentColor = themeColors.snackbarContent,
                    actionColor = themeColors.accent
                )
            }

            // 9. Full-screen Equalizer overlay bound directly to video engine audio session
            if (state.showEqualizerOverlay) {
                EqualizerScreen(
                    settings = appSettings,
                    onBack = {
                        state.showEqualizerOverlay = false
                        state.interactionNonce++
                    },
                    onSetEnabled = onSetEqualizerEnabled,
                    onSelectPreset = onSelectEqualizerPreset,
                    onSetBandLevel = onSetEqualizerBandLevel,
                    onSetBassBoost = onSetBassBoostStrength
                )
            }
        }
    }
}

@Composable
private fun VideoPlayerActiveSheets(
    activeSheet: ActivePlayerSheet,
    state: VideoPlayerState,
    onPickSubtitleFile: () -> Unit,
    onSetNightModeEnabled: (Boolean) -> Unit,
    onSetNightModeStrength: (Float) -> Unit,
    onSetSubtitleStyle: (SubtitleStyleSettings) -> Unit
) {
    when (activeSheet) {
        ActivePlayerSheet.TOOLS_DRAWER,
        ActivePlayerSheet.NONE -> Unit

        ActivePlayerSheet.SPEED -> {
            VideoSpeedBottomSheet(
                currentSpeed = state.playbackSpeed,
                onSpeedChange = { speed -> state.playbackSpeed = speed.coerceIn(0.25f, 8.0f) },
                onResetTo1x = { state.playbackSpeed = 1.0f },
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.ASPECT_RATIO -> {
            VideoAspectRatioBottomSheet(
                currentMode = state.aspectRatioMode,
                onSelectMode = state::handleSelectAspectRatio,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.REPEAT_MODE -> {
            VideoRepeatModeBottomSheet(
                currentMode = state.repeatMode,
                onSelectMode = state::handleSelectRepeatMode,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.DECODER -> {
            VideoDecoderBottomSheet(
                currentMode = state.activeDecoderMode,
                onSelectMode = state::handleSelectDecoder,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.NIGHT_MODE -> {
            VideoNightModeSheet(
                enabled = state.videoPreferences.nightModeEnabled,
                strength = state.videoPreferences.nightModeStrength,
                onSetEnabled = onSetNightModeEnabled,
                onSetStrength = onSetNightModeStrength,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.SUBTITLES -> {
            VideoSubtitleSheet(
                tracks = state.subtitleTracks,
                subtitleDisabled = state.subtitleDisabled,
                selectedTrackKey = state.selectedSubtitleKey,
                subtitleDelayMs = state.subtitleDelayMs,
                style = state.videoPreferences.subtitleStyle,
                onDisableSubtitles = state::handleDisableSubtitles,
                onSelectTrack = state::handleSelectSubtitleTrack,
                onPickSubtitleFile = onPickSubtitleFile,
                onAdjustDelay = state::handleAdjustSubtitleDelay,
                onUpdateStyle = onSetSubtitleStyle,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.AUDIO_TRACK -> {
            VideoAudioTrackSheet(
                tracks = state.audioTracks,
                selectedTrackKey = state.selectedAudioKey,
                audioDelayMs = state.audioDelayMs,
                onSelectTrack = state::handleSelectAudioTrack,
                onAdjustDelay = state::handleAdjustAudioDelay,
                onDismiss = state::dismissSheetAndTouch
            )
        }

        ActivePlayerSheet.TIMER -> {
            VideoSleepTimerSheet(
                timerState = state.sleepTimerState,
                onStartMinutes = { mins -> state.sleepTimerManager.startMinutes(mins) },
                onSetEndOfVideo = { state.sleepTimerManager.setEndOfTrack() },
                onCancel = { state.sleepTimerManager.cancel() },
                onDismiss = state::dismissSheetAndTouch
            )
        }
    }
}

@Composable
private fun VideoSurfaceContainer(
    engine: VideoEngine,
    aspectRatioMode: VideoAspectRatioMode,
    videoWidth: Int,
    videoHeight: Int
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

        Box(
            modifier = containerModifier,
            contentAlignment = Alignment.Center
        ) {
            key(engine) {
                AndroidView(
                    factory = { ctx -> engine.createVideoView(ctx) },
                    update = { view -> engine.updateVideoView(view) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun NetworkStreamErrorOverlay(
    isOffline: Boolean,
    detailMessage: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(horizontal = 28.dp)
            .testTag("video_player_stream_error_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Rounded.WifiOff else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (isOffline) Color(0xFFFFB74D) else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(
                    if (isOffline) R.string.videos_network_offline_title
                    else R.string.videos_network_stream_error_title
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            val body = detailMessage?.takeIf { it.isNotBlank() }
                ?: if (isOffline) stringResource(R.string.videos_network_offline_body) else null
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = CircleShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("video_player_error_back_button")
                ) {
                    Text(
                        text = stringResource(R.string.back_button_desc),
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("video_player_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.videos_network_retry),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackErrorOverlay(
    reason: PlaybackErrorReason,
    canTryOtherEngine: Boolean,
    hasNextVideo: Boolean,
    onRetry: () -> Unit,
    onTryOtherEngine: () -> Unit,
    onSkip: () -> Unit
) {
    val reasonMessageRes = when (reason) {
        PlaybackErrorReason.UNSUPPORTED_FORMAT -> R.string.video_error_reason_unsupported_format
        PlaybackErrorReason.DAMAGED_OR_INCOMPLETE -> R.string.video_error_reason_damaged_file
        PlaybackErrorReason.FILE_MISSING -> R.string.video_error_reason_file_missing
        PlaybackErrorReason.PERMISSION_LOST -> R.string.video_error_reason_permission_lost
        PlaybackErrorReason.NETWORK_ERROR -> R.string.video_error_reason_network
        PlaybackErrorReason.UNKNOWN -> R.string.video_error_reason_unknown
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = 28.dp)
            .testTag("video_player_terminal_error_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.video_error_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(reasonMessageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("video_player_try_again_button")
                ) {
                    Text(
                        text = stringResource(R.string.video_error_try_again),
                        fontWeight = FontWeight.Bold
                    )
                }
                if (canTryOtherEngine) {
                    OutlinedButton(
                        onClick = onTryOtherEngine,
                        shape = CircleShape,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("video_player_try_other_engine_button")
                    ) {
                        Text(
                            text = stringResource(R.string.video_error_try_other_engine),
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (hasNextVideo) {
                    OutlinedButton(
                        onClick = onSkip,
                        shape = CircleShape,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("video_player_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.video_error_skip),
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}


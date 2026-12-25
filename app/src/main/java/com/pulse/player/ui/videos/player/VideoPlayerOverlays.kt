package com.pulse.player.ui.videos.player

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.ui.videos.player.engine.VideoEngine

@Composable
internal fun VideoPlayerActiveSheets(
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
internal fun VideoSurfaceContainer(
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
internal fun NetworkStreamErrorOverlay(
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
internal fun PlaybackErrorOverlay(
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

package com.pulse.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.formatVideoSpeed
import com.pulse.player.domain.model.formatVideoTimestamp
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun VideoPlayerControlsOverlay(
    fileName: String,
    isPlaying: Boolean,
    isEnded: Boolean = false,
    isBuffering: Boolean,
    positionMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    isLiveStream: Boolean = false,
    isLocked: Boolean,
    controlsVisible: Boolean,
    showUnlockButton: Boolean,
    playbackSpeed: Float,
    aspectRatioMode: VideoAspectRatioMode,
    orientationMode: VideoOrientationMode,
    decoderMode: VideoDecoderMode,
    repeatMode: VideoRepeatMode,
    abRepeatState: AbRepeatState,
    hasActiveSubtitles: Boolean,
    sleepTimerState: SleepTimerState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRewind10s: () -> Unit,
    onForward10s: () -> Unit,
    onSeekBarDragActive: (Boolean) -> Unit,
    onSeekToCommit: (Long) -> Unit,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
    onCycleOrientation: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onOpenAspectRatioSheet: () -> Unit,
    onOpenRepeatModeSheet: () -> Unit,
    onOpenDecoderSheet: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenTimerSheet: () -> Unit,
    onOpenToolsDrawer: () -> Unit,
    onUserInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    scrubPreviewSource: ScrubPreviewSource? = null,
    scrubPreviewLoader: VideoScrubPreviewLoader? = null
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    val view = LocalView.current
    val primaryColor = colors.accent

    Box(modifier = modifier.fillMaxSize()) {
        if (isBuffering) {
            CircularProgressIndicator(
                color = primaryColor,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .testTag("video_player_buffering_indicator")
            )
        }

        if (isLocked) {
            AnimatedVisibility(
                visible = showUnlockButton,
                enter = fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
                exit = fadeOut(animationSpec = PulseMotion.standardTween(reduceMotion)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onUnlock,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("video_player_unlock_button")
                    ) {
                        ShadowedVideoIcon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.video_player_unlock_desc),
                            tint = primaryColor,
                            modifier = Modifier.size(PulseIconSize.Standard)
                        )
                    }
                    Text(
                        text = stringResource(R.string.video_player_locked_hint),
                        style = MaterialTheme.typography.labelMedium.copy(shadow = VideoControlTextShadow),
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }
            return
        }

        // Unlocked controls overlay — fades cleanly in 200ms; draws nothing when hidden
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
            exit = fadeOut(animationSpec = PulseMotion.standardTween(reduceMotion)),
            modifier = Modifier.fillMaxSize()
        ) {
            val topBarInteraction = remember { MutableInteractionSource() }
            val bottomBarInteraction = remember { MutableInteractionSource() }

            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(top = PulseSpacing.Xs, bottom = PulseSpacing.Lg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = topBarInteraction,
                                indication = null,
                                onClick = onUserInteraction
                            )
                            .padding(horizontal = PulseSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("video_player_back_button")
                        ) {
                            ShadowedVideoIcon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_button_desc),
                                tint = Color.White,
                                modifier = Modifier.size(PulseIconSize.Standard)
                            )
                        }

                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium.copy(shadow = VideoControlTextShadow),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = PulseSpacing.Xs)
                                .testTag("video_player_title")
                        )

                        if (sleepTimerState.isActive) {
                            val chipLabel = when (sleepTimerState.mode) {
                                SleepTimerMode.DURATION -> formatVideoTimestamp(sleepTimerState.remainingMs)
                                SleepTimerMode.END_OF_TRACK -> stringResource(R.string.video_timer_end_chip)
                                SleepTimerMode.OFF -> ""
                            }
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                                    .clip(CircleShape)
                                    .clickable {
                                        onUserInteraction()
                                        onOpenTimerSheet()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("video_player_timer_chip"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = stringResource(R.string.video_tools_timer),
                                    tint = primaryColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = chipLabel,
                                    style = PulseTextStyles.TabularBadge.copy(shadow = VideoControlTextShadow),
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryColor
                                )
                            }
                        }

                        val orientationIcon = when (orientationMode) {
                            VideoOrientationMode.AUTO -> Icons.Rounded.ScreenRotation
                            VideoOrientationMode.LANDSCAPE -> Icons.Rounded.StayCurrentLandscape
                            VideoOrientationMode.PORTRAIT -> Icons.Rounded.StayCurrentPortrait
                        }
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onCycleOrientation()
                            },
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("video_player_orientation_button")
                        ) {
                            ShadowedVideoIcon(
                                imageVector = orientationIcon,
                                contentDescription = stringResource(R.string.video_player_orientation_desc),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onOpenToolsDrawer()
                            },
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("video_player_more_button")
                        ) {
                            ShadowedVideoIcon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.videos_menu_desc),
                                tint = Color.White,
                                modifier = Modifier.size(PulseIconSize.Standard)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Black.copy(alpha = 0.78f)
                                )
                            )
                        )
                        .clickable(
                            interactionSource = bottomBarInteraction,
                            indication = null,
                            onClick = onUserInteraction
                        )
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(
                            start = PulseSpacing.Lg,
                            end = PulseSpacing.Lg,
                            top = PulseSpacing.Sm,
                            bottom = PulseSpacing.Md
                        )
                ) {
                    VideoPlayerSeekSection(
                        isLiveStream = isLiveStream,
                        positionMsProvider = positionMsProvider,
                        durationMsProvider = durationMsProvider,
                        abRepeatState = abRepeatState,
                        primaryColor = primaryColor,
                        onSeekBarDragActive = onSeekBarDragActive,
                        onSeekToCommit = onSeekToCommit,
                        onUserInteraction = onUserInteraction,
                        scrubPreviewSource = scrubPreviewSource,
                        scrubPreviewLoader = scrubPreviewLoader
                    )

                    Spacer(modifier = Modifier.height(PulseSpacing.Xs))

                    val previousButtonEnabled = hasPrevious || !isLiveStream
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onPrevious()
                            },
                            enabled = previousButtonEnabled,
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("video_player_previous_button")
                        ) {
                            ShadowedVideoIcon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.video_player_previous_desc),
                                tint = if (previousButtonEnabled) Color.White else Color.White.copy(alpha = 0.36f),
                                modifier = Modifier.size(PulseIconSize.Large)
                            )
                        }

                        if (!isLiveStream) {
                            Spacer(modifier = Modifier.width(PulseSpacing.Sm))

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onRewind10s()
                                },
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("video_player_rewind_10s_button")
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.video_player_rewind_10s_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(PulseIconSize.Large)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(PulseSpacing.Lg))

                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .pulsePressClickable(
                                    pressedScale = 0.94f,
                                    role = Role.Button,
                                    onClick = {
                                        onUserInteraction()
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onTogglePlayPause()
                                    }
                                )
                                .testTag("video_player_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            ShadowedVideoIcon(
                                imageVector = when {
                                    isPlaying -> Icons.Rounded.Pause
                                    isEnded -> Icons.Rounded.Replay
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(
                                    when {
                                        isPlaying -> R.string.video_player_pause_desc
                                        isEnded -> R.string.video_player_replay_desc
                                        else -> R.string.video_player_play_desc
                                    }
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(PulseSpacing.Lg))

                        if (!isLiveStream) {
                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onForward10s()
                                },
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("video_player_forward_10s_button")
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.video_player_forward_10s_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(PulseIconSize.Large)
                                )
                            }

                            Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onNext()
                            },
                            enabled = hasNext,
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("video_player_next_button")
                        ) {
                            ShadowedVideoIcon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.video_player_next_desc),
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.36f),
                                modifier = Modifier.size(PulseIconSize.Large)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(PulseSpacing.Xs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onLock,
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("video_player_lock_button")
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(R.string.video_player_lock_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenRepeatModeSheet()
                                },
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("video_player_repeat_button")
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = repeatModeIcon(repeatMode),
                                    contentDescription = stringResource(repeatModeLabelRes(repeatMode)),
                                    tint = if (repeatMode != VideoRepeatMode.ORDER) {
                                        primaryColor
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenSubtitlesSheet()
                                },
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("video_player_cc_button")
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.ClosedCaption,
                                    contentDescription = stringResource(R.string.video_subtitles_cc_desc),
                                    tint = if (hasActiveSubtitles) primaryColor else Color.White,
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            VideoPlayerTextControlButton(
                                label = stringResource(decoderShortLabelRes(decoderMode)),
                                isHighlighted = decoderMode == VideoDecoderMode.SW,
                                primaryColor = primaryColor,
                                onClick = {
                                    onUserInteraction()
                                    onOpenDecoderSheet()
                                },
                                modifier = Modifier.testTag("video_player_decoder_button")
                            )

                            VideoPlayerTextControlButton(
                                label = formatVideoSpeed(playbackSpeed),
                                isHighlighted = playbackSpeed != 1.0f,
                                primaryColor = primaryColor,
                                onClick = {
                                    onUserInteraction()
                                    onOpenSpeedSheet()
                                },
                                modifier = Modifier.testTag("video_player_speed_button")
                            )

                            VideoPlayerTextControlButton(
                                label = stringResource(aspectRatioLabelRes(aspectRatioMode)),
                                leadingIcon = Icons.Rounded.AspectRatio,
                                isHighlighted = aspectRatioMode != VideoAspectRatioMode.FIT,
                                primaryColor = primaryColor,
                                onClick = {
                                    onUserInteraction()
                                    onOpenAspectRatioSheet()
                                },
                                modifier = Modifier.testTag("video_player_aspect_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

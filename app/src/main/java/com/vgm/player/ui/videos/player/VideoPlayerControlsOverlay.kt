package com.vgm.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmMotion
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme
import kotlin.math.roundToLong

@Composable
fun VideoPlayerControlsOverlay(
    fileName: String,
    isPlaying: Boolean,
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
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    val reduceMotion = VgmTheme.reduceMotion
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
                enter = fadeIn(animationSpec = VgmMotion.standardTween(reduceMotion)),
                exit = fadeOut(animationSpec = VgmMotion.standardTween(reduceMotion)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .clickable(onClick = onUnlock)
                            .testTag("video_player_unlock_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.video_player_unlock_desc),
                            tint = primaryColor,
                            modifier = Modifier.size(VgmIconSize.Standard)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.60f))
                            .padding(horizontal = VgmSpacing.Md, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.video_player_locked_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }
            return
        }

        // Unlocked controls overlay — fades cleanly in 200ms; draws nothing when hidden
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = VgmMotion.standardTween(reduceMotion)),
            exit = fadeOut(animationSpec = VgmMotion.standardTween(reduceMotion)),
            modifier = Modifier.fillMaxSize()
        ) {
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
                        .padding(top = VgmSpacing.Xs, bottom = VgmSpacing.Lg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = VgmSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .testTag("video_player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_button_desc),
                                tint = Color.White,
                                modifier = Modifier.size(VgmIconSize.Standard)
                            )
                        }

                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = VgmSpacing.Xs)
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
                                    .padding(end = VgmSpacing.Xs)
                                    .clip(CircleShape)
                                    .background(primaryColor.copy(alpha = 0.24f))
                                    .clickable {
                                        onUserInteraction()
                                        onOpenTimerSheet()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("video_player_timer_chip"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = stringResource(R.string.video_tools_timer),
                                    tint = primaryColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = chipLabel,
                                    style = VgmTextStyles.TabularBadge,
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
                                .size(VgmIconSize.TouchTarget)
                                .testTag("video_player_orientation_button")
                        ) {
                            Icon(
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
                                .size(VgmIconSize.TouchTarget)
                                .testTag("video_player_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.videos_menu_desc),
                                tint = Color.White,
                                modifier = Modifier.size(VgmIconSize.Standard)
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
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
                ) {
                    VideoPlayerSeekSection(
                        isLiveStream = isLiveStream,
                        positionMsProvider = positionMsProvider,
                        durationMsProvider = durationMsProvider,
                        abRepeatState = abRepeatState,
                        primaryColor = primaryColor,
                        onSeekBarDragActive = onSeekBarDragActive,
                        onSeekToCommit = onSeekToCommit,
                        onUserInteraction = onUserInteraction
                    )

                    Spacer(modifier = Modifier.height(VgmSpacing.Xs))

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
                            enabled = hasPrevious,
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .testTag("video_player_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.video_player_previous_desc),
                                tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.36f),
                                modifier = Modifier.size(VgmIconSize.Large)
                            )
                        }

                        if (!isLiveStream) {
                            Spacer(modifier = Modifier.width(VgmSpacing.Sm))

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onRewind10s()
                                },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("video_player_rewind_10s_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.video_player_rewind_10s_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(VgmIconSize.Large)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(VgmSpacing.Lg))

                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(primaryColor)
                                .vgmPressClickable(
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
                            Icon(
                                imageVector = if (isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.video_player_pause_desc
                                    else R.string.video_player_play_desc
                                ),
                                tint = colors.onAccent,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(VgmSpacing.Lg))

                        if (!isLiveStream) {
                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onForward10s()
                                },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("video_player_forward_10s_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.video_player_forward_10s_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(VgmIconSize.Large)
                                )
                            }

                            Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onNext()
                            },
                            enabled = hasNext,
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .testTag("video_player_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.video_player_next_desc),
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.36f),
                                modifier = Modifier.size(VgmIconSize.Large)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(VgmSpacing.Xs))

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
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("video_player_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(R.string.video_player_lock_desc),
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(VgmIconSize.Small)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenRepeatModeSheet()
                                },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("video_player_repeat_button")
                            ) {
                                Icon(
                                    imageVector = repeatModeIcon(repeatMode),
                                    contentDescription = stringResource(repeatModeLabelRes(repeatMode)),
                                    tint = if (repeatMode != VideoRepeatMode.ORDER) {
                                        primaryColor
                                    } else {
                                        Color.White.copy(alpha = 0.85f)
                                    },
                                    modifier = Modifier.size(VgmIconSize.Small)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenSubtitlesSheet()
                                },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("video_player_cc_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ClosedCaption,
                                    contentDescription = stringResource(R.string.video_subtitles_cc_desc),
                                    tint = if (hasActiveSubtitles) primaryColor else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(VgmIconSize.Small)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlayerControlPillButton(
                                label = stringResource(decoderShortLabelRes(decoderMode)),
                                isHighlighted = decoderMode == VideoDecoderMode.SW,
                                primaryColor = primaryColor,
                                onClick = {
                                    onUserInteraction()
                                    onOpenDecoderSheet()
                                },
                                modifier = Modifier.testTag("video_player_decoder_button")
                            )

                            PlayerControlPillButton(
                                label = formatVideoSpeed(playbackSpeed),
                                isHighlighted = playbackSpeed != 1.0f,
                                primaryColor = primaryColor,
                                onClick = {
                                    onUserInteraction()
                                    onOpenSpeedSheet()
                                },
                                modifier = Modifier.testTag("video_player_speed_button")
                            )

                            PlayerControlPillButton(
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

@Composable
private fun PlayerControlPillButton(
    label: String,
    isHighlighted: Boolean,
    primaryColor: Color,
    onClick: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (isHighlighted) {
                        primaryColor.copy(alpha = 0.24f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    }
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isHighlighted) primaryColor else Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isHighlighted) primaryColor else Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VideoPlayerSeekSection(
    isLiveStream: Boolean,
    positionMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    abRepeatState: AbRepeatState,
    primaryColor: Color,
    onSeekBarDragActive: (Boolean) -> Unit,
    onSeekToCommit: (Long) -> Unit,
    onUserInteraction: () -> Unit
) {
    val reduceMotion = VgmTheme.reduceMotion
    val view = LocalView.current

    if (isLiveStream) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(VgmTheme.colors.destructive)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("video_player_live_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Text(
                    text = stringResource(R.string.videos_player_live_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(primaryColor.copy(alpha = 0.72f))
            )
        }
        return
    }

    var isDraggingSeekBar by remember { mutableStateOf(false) }
    var seekDragPositionMs by remember { mutableLongStateOf(0L) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val durationMs = durationMsProvider()
    val positionMs = positionMsProvider()
    val safeDuration = durationMs.coerceAtLeast(1L)
    val displayedPositionMs = if (isDraggingSeekBar) {
        seekDragPositionMs
    } else {
        positionMs.coerceIn(0L, safeDuration)
    }
    val fraction = (displayedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    val thumbRadius by animateDpAsState(
        targetValue = if (isDraggingSeekBar) 8.dp else 5.dp,
        animationSpec = VgmMotion.fastTween(reduceMotion),
        label = "video_seek_thumb"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDraggingSeekBar) 4.dp else 3.dp,
        animationSpec = VgmMotion.fastTween(reduceMotion),
        label = "video_seek_track"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isDraggingSeekBar,
            enter = fadeIn(animationSpec = VgmMotion.fastTween(reduceMotion)),
            exit = fadeOut(animationSpec = VgmMotion.fastTween(reduceMotion))
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("video_player_seek_bubble")
            ) {
                Text(
                    text = "${formatVideoTimestamp(seekDragPositionMs)} / ${formatVideoTimestamp(durationMs)}",
                    style = VgmTextStyles.TabularTimer,
                    color = Color.White
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatVideoTimestamp(displayedPositionMs),
                style = VgmTextStyles.TabularTimer,
                color = if (isDraggingSeekBar) primaryColor else Color.White,
                modifier = Modifier.testTag("video_player_current_time")
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(safeDuration) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                            val targetMs = (ratio * safeDuration).roundToLong().coerceIn(0L, safeDuration)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSeekToCommit(targetMs)
                            onUserInteraction()
                        }
                    }
                    .pointerInput(safeDuration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDraggingSeekBar = true
                                onSeekBarDragActive(true)
                                val ratio = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                seekDragPositionMs = (ratio * safeDuration).roundToLong().coerceIn(0L, safeDuration)
                                onUserInteraction()
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val ratio = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                seekDragPositionMs = (ratio * safeDuration).roundToLong().coerceIn(0L, safeDuration)
                                onUserInteraction()
                            },
                            onDragEnd = {
                                val commitPos = seekDragPositionMs
                                isDraggingSeekBar = false
                                onSeekBarDragActive(false)
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSeekToCommit(commitPos)
                                onUserInteraction()
                            },
                            onDragCancel = {
                                isDraggingSeekBar = false
                                onSeekBarDragActive(false)
                            }
                        )
                    }
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = displayedPositionMs.toFloat(),
                            range = 0f..safeDuration.toFloat()
                        )
                        setProgress { target ->
                            val clamped = target.roundToLong().coerceIn(0L, safeDuration)
                            onSeekToCommit(clamped)
                            true
                        }
                    }
                    .testTag("video_player_seek_slider"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .let { if (durationMs > 0L && abRepeatState.hasPointA) it.testTag("video_player_seek_markers") else it }
                ) {
                    val centerY = size.height / 2f
                    val strokePx = trackHeight.toPx()
                    val radiusPx = thumbRadius.toPx()
                    val startX = radiusPx
                    val endX = (size.width - radiusPx).coerceAtLeast(startX)
                    val span = (endX - startX).coerceAtLeast(1f)
                    val activeX = startX + span * fraction

                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = primaryColor,
                        start = Offset(startX, centerY),
                        end = Offset(activeX, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )

                    if (durationMs > 0L && abRepeatState.hasPointA) {
                        val pointA = abRepeatState.pointAMs
                        val pointB = abRepeatState.pointBMs
                        if (pointA != null) {
                            val ax = startX + span * (pointA.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            if (pointB != null && pointB > pointA) {
                                val bx = startX + span * (pointB.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(ax, centerY),
                                    end = Offset(bx, centerY),
                                    strokeWidth = 5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(bx, centerY - 8.dp.toPx()),
                                    end = Offset(bx, centerY + 8.dp.toPx()),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            drawLine(
                                color = primaryColor,
                                start = Offset(ax, centerY - 8.dp.toPx()),
                                end = Offset(ax, centerY + 8.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    drawCircle(
                        color = Color.White,
                        radius = radiusPx,
                        center = Offset(activeX, centerY)
                    )
                }
            }

            Text(
                text = formatVideoTimestamp(durationMs),
                style = VgmTextStyles.TabularTimer,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.testTag("video_player_total_time")
            )
        }
    }
}

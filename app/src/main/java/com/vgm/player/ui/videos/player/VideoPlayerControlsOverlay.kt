package com.vgm.player.ui.videos.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoBookmark
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.domain.model.formatVideoTimestamp

@Composable
fun VideoPlayerControlsOverlay(
    fileName: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    isLocked: Boolean,
    controlsVisible: Boolean,
    showUnlockButton: Boolean,
    playbackSpeed: Float,
    aspectRatioMode: VideoAspectRatioMode,
    orientationMode: VideoOrientationMode,
    decoderMode: VideoDecoderMode,
    repeatMode: VideoRepeatMode,
    nightModeEnabled: Boolean,
    abRepeatState: AbRepeatState,
    isPipActive: Boolean,
    equalizerEnabled: Boolean,
    isMirrored: Boolean,
    isMuted: Boolean,
    backgroundPlayEnabled: Boolean,
    hasActiveSubtitles: Boolean,
    bookmarks: List<VideoBookmark>,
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
    onOpenNightModeSheet: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onPopupPlayClick: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleMute: () -> Unit,
    onBackgroundPlayClick: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenBookmarksSheet: () -> Unit,
    onOpenTimerSheet: () -> Unit,
    onOpenToolsDrawer: () -> Unit,
    onUserInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isDraggingSeekBar by remember { mutableStateOf(false) }
    var seekDragPositionMs by remember { mutableLongStateOf(0L) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(modifier = modifier.fillMaxSize()) {
        // Center buffering spinner (visible even when controls are hidden)
        if (isBuffering) {
            CircularProgressIndicator(
                color = primaryColor,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .testTag("video_player_buffering_indicator")
            )
        }

        // Locked state: show ONLY a single small unlock button when tapped
        if (isLocked) {
            AnimatedVisibility(
                visible = showUnlockButton,
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(180)),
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
                            .background(Color.Black.copy(alpha = 0.72f))
                            .clickable(onClick = onUnlock)
                            .testTag("video_player_unlock_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.video_player_unlock_desc),
                            tint = primaryColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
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

        // Unlocked controls overlay
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(160)),
            exit = fadeOut(animationSpec = tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top scrim + title bar + horizontally scrollable Quick Action Row
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(top = 6.dp, bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_button_desc),
                                tint = Color.White
                            )
                        }

                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                                .testTag("video_player_title")
                        )

                        // Active Sleep Timer countdown chip
                        if (sleepTimerState.isActive) {
                            val chipLabel = when (sleepTimerState.mode) {
                                SleepTimerMode.DURATION -> formatVideoTimestamp(sleepTimerState.remainingMs)
                                SleepTimerMode.END_OF_TRACK -> stringResource(R.string.video_timer_end_chip)
                                SleepTimerMode.OFF -> ""
                            }
                            Row(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor.copy(alpha = 0.25f))
                                    .clickable {
                                        onUserInteraction()
                                        onOpenTimerSheet()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("video_player_timer_chip"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = stringResource(R.string.video_tools_timer),
                                    tint = primaryColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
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
                                .size(48.dp)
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
                                .size(48.dp)
                                .testTag("video_player_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.videos_menu_desc),
                                tint = Color.White
                            )
                        }
                    }

                    // Quick action row (top-left under title, horizontally scrollable)
                    VideoQuickActionRow(
                        nightModeEnabled = nightModeEnabled,
                        abRepeatState = abRepeatState,
                        isPipActive = isPipActive,
                        equalizerEnabled = equalizerEnabled,
                        isMirrored = isMirrored,
                        orientationMode = orientationMode,
                        isMuted = isMuted,
                        backgroundPlayEnabled = backgroundPlayEnabled,
                        playbackSpeed = playbackSpeed,
                        onNightModeClick = {
                            onUserInteraction()
                            onOpenNightModeSheet()
                        },
                        onAbRepeatClick = {
                            onUserInteraction()
                            onAbRepeatClick()
                        },
                        onPopupPlayClick = {
                            onUserInteraction()
                            onPopupPlayClick()
                        },
                        onEqualizerClick = {
                            onUserInteraction()
                            onOpenEqualizer()
                        },
                        onMirrorClick = {
                            onUserInteraction()
                            onToggleMirror()
                        },
                        onLandscapeClick = {
                            onUserInteraction()
                            onCycleOrientation()
                        },
                        onMuteClick = {
                            onUserInteraction()
                            onToggleMute()
                        },
                        onBackgroundPlayClick = {
                            onUserInteraction()
                            onBackgroundPlayClick()
                        },
                        onSpeedClick = {
                            onUserInteraction()
                            onOpenSpeedSheet()
                        },
                        onMoreClick = {
                            onUserInteraction()
                            onOpenToolsDrawer()
                        }
                    )
                }

                // Bottom scrim + seek bar (with A/B & bookmark markers) + transport + bottom bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.86f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    val displayedPositionMs = if (isDraggingSeekBar) {
                        seekDragPositionMs
                    } else {
                        positionMs.coerceIn(0L, safeDuration)
                    }

                    // Floating time bubble while dragging the seek bar
                    AnimatedVisibility(
                        visible = isDraggingSeekBar,
                        enter = fadeIn(animationSpec = tween(100)),
                        exit = fadeOut(animationSpec = tween(120)),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.85f))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("video_player_seek_bubble")
                        ) {
                            Text(
                                text = "${formatVideoTimestamp(seekDragPositionMs)} / ${formatVideoTimestamp(durationMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Seek bar + A/B markers & Bookmark markers + time labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatVideoTimestamp(displayedPositionMs),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.testTag("video_player_current_time")
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Slider(
                                value = displayedPositionMs.toFloat().coerceIn(0f, safeDuration.toFloat()),
                                onValueChange = { newVal ->
                                    if (!isDraggingSeekBar) {
                                        isDraggingSeekBar = true
                                        onSeekBarDragActive(true)
                                    }
                                    seekDragPositionMs = newVal.toLong().coerceIn(0L, safeDuration)
                                    onUserInteraction()
                                },
                                onValueChangeFinished = {
                                    val commitPos = seekDragPositionMs
                                    isDraggingSeekBar = false
                                    onSeekBarDragActive(false)
                                    onSeekToCommit(commitPos)
                                    onUserInteraction()
                                },
                                valueRange = 0f..safeDuration.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = primaryColor,
                                    activeTrackColor = primaryColor,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_player_seek_slider")
                            )

                            // Overlay A/B markers and Bookmark markers along the seek bar track
                            if (durationMs > 0L && (abRepeatState.hasPointA || bookmarks.isNotEmpty())) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .padding(horizontal = 10.dp)
                                        .testTag("video_player_seek_markers")
                                ) {
                                    val w = size.width
                                    val centerY = size.height / 2f

                                    // Bookmark amber dots
                                    bookmarks.forEach { bm ->
                                        val frac = (bm.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                        val x = w * frac
                                        drawCircle(
                                            color = Color(0xFFFFCA28),
                                            radius = 4.dp.toPx(),
                                            center = Offset(x, centerY - 9.dp.toPx())
                                        )
                                    }

                                    // AB Repeat segment and vertical markers
                                    val pointA = abRepeatState.pointAMs
                                    val pointB = abRepeatState.pointBMs
                                    if (pointA != null) {
                                        val ax = w * (pointA.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                        if (pointB != null && pointB > pointA) {
                                            val bx = w * (pointB.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                            drawLine(
                                                color = Color(0xFF00E676),
                                                start = Offset(ax, centerY),
                                                end = Offset(bx, centerY),
                                                strokeWidth = 5.dp.toPx(),
                                                cap = StrokeCap.Round
                                            )
                                            drawLine(
                                                color = Color(0xFF00E676),
                                                start = Offset(bx, centerY - 10.dp.toPx()),
                                                end = Offset(bx, centerY + 10.dp.toPx()),
                                                strokeWidth = 2.5.dp.toPx(),
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        drawLine(
                                            color = Color(0xFF00E676),
                                            start = Offset(ax, centerY - 10.dp.toPx()),
                                            end = Offset(ax, centerY + 10.dp.toPx()),
                                            strokeWidth = 2.5.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = formatVideoTimestamp(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.testTag("video_player_total_time")
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Center transport controls: Previous, -10s, Play/Pause, +10s, Next
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onPrevious()
                            },
                            enabled = hasPrevious,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.video_player_previous_desc),
                                tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.38f),
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onRewind10s()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_rewind_10s_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.video_player_rewind_10s_desc),
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(primaryColor)
                                .clickable {
                                    onUserInteraction()
                                    onTogglePlayPause()
                                }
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
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onForward10s()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_forward_10s_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.video_player_forward_10s_desc),
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onNext()
                            },
                            enabled = hasNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.video_player_next_desc),
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.38f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Bottom utility row: Lock, Repeat, CC, Bookmark | Decoder, Speed, Aspect Ratio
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
                                    .size(48.dp)
                                    .testTag("video_player_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(R.string.video_player_lock_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenRepeatModeSheet()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_player_repeat_button")
                            ) {
                                Icon(
                                    imageVector = repeatModeIcon(repeatMode),
                                    contentDescription = stringResource(repeatModeLabelRes(repeatMode)),
                                    tint = if (repeatMode != VideoRepeatMode.ORDER) {
                                        primaryColor
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenSubtitlesSheet()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_player_cc_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ClosedCaption,
                                    contentDescription = stringResource(R.string.video_subtitles_cc_desc),
                                    tint = if (hasActiveSubtitles) primaryColor else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    onOpenBookmarksSheet()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_player_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = if (bookmarks.isNotEmpty()) {
                                        Icons.Rounded.Bookmark
                                    } else {
                                        Icons.Rounded.BookmarkBorder
                                    },
                                    contentDescription = stringResource(R.string.video_bookmarks_desc),
                                    tint = if (bookmarks.isNotEmpty()) primaryColor else Color.White,
                                    modifier = Modifier.size(22.dp)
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
                                onClick = {
                                    onUserInteraction()
                                    onOpenDecoderSheet()
                                },
                                modifier = Modifier.testTag("video_player_decoder_button")
                            )

                            PlayerControlPillButton(
                                label = formatVideoSpeed(playbackSpeed),
                                isHighlighted = playbackSpeed != 1.0f,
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
    onClick: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (isHighlighted) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    }
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.White,
                maxLines = 1
            )
        }
    }
}

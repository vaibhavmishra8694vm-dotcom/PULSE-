package com.pulse.player.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulse.player.R
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.domain.model.Song
import com.pulse.player.player.AudioOutputCategory
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
internal fun NowPlayingTrackInfoRow(
    song: Song,
    isLiked: Boolean,
    accentColor: Color,
    onToggleLike: () -> Unit,
    onExcludeTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val view = LocalView.current

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = song.title,
                style = PulseTextStyles.NowPlayingTitle,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_title")
            )

            Spacer(modifier = Modifier.height(PulseSpacing.Xs))

            Text(
                text = song.artist,
                style = PulseTextStyles.NowPlayingArtist,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_artist")
            )
        }

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onToggleLike()
            },
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_like_button")
        ) {
            Icon(
                imageVector = if (isLiked) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.AddCircleOutline
                },
                contentDescription = stringResource(
                    if (isLiked) R.string.unlike_song_desc else R.string.like_song_desc
                ),
                tint = if (isLiked) accentColor else colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Standard)
            )
        }

        IconButton(
            onClick = onExcludeTrack,
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_exclude_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.exclude_song_desc),
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun NowPlayingControlDeck(
    song: Song,
    playerState: PlayerState,
    accentColor: Color,
    onAccentColor: Color,
    activeCategory: AudioOutputCategory,
    playButtonSize: Dp,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onShare: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = PulseSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
    ) {
        NowPlayingSeekBar(
            song = song,
            durationMsInput = playerState.durationMs,
            fallbackPositionMs = playerState.positionMs,
            playbackPositionMsFlow = playbackPositionMsFlow,
            accentColor = accentColor,
            onSeekTo = onSeekTo,
            modifier = Modifier.fillMaxWidth()
        )

        NowPlayingControls(
            isPlaying = playerState.isPlaying,
            isBuffering = playerState.isBuffering,
            shuffleEnabled = playerState.shuffleEnabled,
            sleepTimer = playerState.sleepTimer,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            playButtonSize = playButtonSize,
            onToggleShuffle = onToggleShuffle,
            onOpenSleepTimer = onOpenSleepTimer,
            onPrevious = onPrevious,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNext,
            modifier = Modifier.fillMaxWidth()
        )

        NowPlayingUtilityRow(
            activeCategory = activeCategory,
            hasCustomDevice = playerState.activeAudioDeviceId != null,
            accentColor = accentColor,
            onOpenAudioOutput = onOpenAudioOutput,
            onShare = onShare,
            onOpenQueue = onOpenQueue,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun NowPlayingSeekBar(
    song: Song,
    durationMsInput: Long,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    val view = LocalView.current

    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val durationMs = remember(song.id, durationMsInput, song.durationMs) {
        maxOf(durationMsInput, song.durationMs, 1L)
    }
    var isDragging by remember(song.id) { mutableStateOf(false) }
    var dragPositionMs by remember(song.id) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(song.id) { mutableStateOf<Long?>(null) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(livePositionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(livePositionMs - target) <= 1_000L) {
            pendingSeekTargetMs = null
        }
    }

    LaunchedEffect(pendingSeekTargetMs) {
        if (pendingSeekTargetMs != null) {
            delay(750L)
            pendingSeekTargetMs = null
        }
    }

    val displayedPositionMs = when {
        isDragging -> dragPositionMs.roundToLong().coerceIn(0L, durationMs)
        pendingSeekTargetMs != null -> pendingSeekTargetMs!!.coerceIn(0L, durationMs)
        else -> livePositionMs.coerceIn(0L, durationMs)
    }
    val fraction = (displayedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 5.dp,
        animationSpec = PulseMotion.fastTween(reduceMotion),
        label = "seek_thumb_radius"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 3.dp,
        animationSpec = PulseMotion.fastTween(reduceMotion),
        label = "seek_track_height"
    )
    val inactiveTrackColor = colors.textPrimary.copy(alpha = 0.18f)
    val thumbColor = if (colors.isDark) Color.White else accentColor

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(song.id, durationMs) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        val targetMs = (ratio * durationMs).roundToLong().coerceIn(0L, durationMs)
                        pendingSeekTargetMs = targetMs
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSeekTo(targetMs)
                    }
                }
                .pointerInput(song.id, durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val ratio = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                            dragPositionMs = ratio * durationMs
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                            dragPositionMs = ratio * durationMs
                        },
                        onDragEnd = {
                            val targetMs = dragPositionMs.roundToLong().coerceIn(0L, durationMs)
                            pendingSeekTargetMs = targetMs
                            isDragging = false
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSeekTo(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
                .semantics {
                    contentDescription = "${Song.formatDuration(displayedPositionMs)} / ${Song.formatDuration(durationMs)}"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = displayedPositionMs.toFloat(),
                        range = 0f..durationMs.toFloat()
                    )
                    setProgress { target ->
                        val clamped = target.roundToLong().coerceIn(0L, durationMs)
                        pendingSeekTargetMs = clamped
                        onSeekTo(clamped)
                        true
                    }
                }
                .testTag("now_playing_seek_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val centerY = size.height / 2f
                val strokePx = trackHeight.toPx()
                val radiusPx = thumbRadius.toPx()
                val startX = radiusPx
                val endX = (size.width - radiusPx).coerceAtLeast(startX)
                val activeX = startX + (endX - startX) * fraction

                drawLine(
                    color = inactiveTrackColor,
                    start = Offset(startX, centerY),
                    end = Offset(endX, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(startX, centerY),
                    end = Offset(activeX, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = thumbColor,
                    radius = radiusPx,
                    center = Offset(activeX, centerY)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Song.formatDuration(displayedPositionMs),
                style = PulseTextStyles.TabularTimer,
                color = if (isDragging) accentColor else colors.textSecondary,
                modifier = Modifier.testTag("now_playing_current_time")
            )
            Text(
                text = Song.formatDuration(durationMs),
                style = PulseTextStyles.TabularTimer,
                color = colors.textSecondary,
                modifier = Modifier.testTag("now_playing_total_time")
            )
        }
    }
}

@Composable
internal fun NowPlayingControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    shuffleEnabled: Boolean,
    sleepTimer: SleepTimerState,
    accentColor: Color,
    onAccentColor: Color,
    playButtonSize: Dp,
    onToggleShuffle: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val view = LocalView.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onToggleShuffle()
            },
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_shuffle_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(
                    if (shuffleEnabled) {
                        R.string.now_playing_shuffle_on_desc
                    } else {
                        R.string.now_playing_shuffle_off_desc
                    }
                ),
                tint = if (shuffleEnabled) accentColor else colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onPrevious()
            },
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_previous_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.now_playing_previous_desc),
                tint = colors.textPrimary,
                modifier = Modifier.size(34.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(playButtonSize)
                .clip(CircleShape)
                .background(accentColor)
                .pulsePressClickable(
                    pressedScale = 0.94f,
                    role = Role.Button,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onTogglePlayPause()
                    }
                )
                .testTag("now_playing_play_pause_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = onAccentColor
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.mini_player_pause_desc else R.string.mini_player_play_desc
                    ),
                    tint = onAccentColor,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onNext()
            },
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_next_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.mini_player_next_desc),
                tint = colors.textPrimary,
                modifier = Modifier.size(34.dp)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(PulseIconSize.TouchTarget)
        ) {
            IconButton(
                onClick = onOpenSleepTimer,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_sleep_timer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = stringResource(
                        if (sleepTimer.isActive) {
                            R.string.sleep_timer_active_desc
                        } else {
                            R.string.sleep_timer_desc
                        }
                    ),
                    tint = if (sleepTimer.isActive) accentColor else colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            val badgeLabel = sleepTimer.formatBadge()
            if (sleepTimer.isActive && !badgeLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .testTag("now_playing_sleep_timer_badge")
                ) {
                    Text(
                        text = badgeLabel,
                        style = PulseTextStyles.TabularBadge.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = onAccentColor,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun NowPlayingUtilityRow(
    activeCategory: AudioOutputCategory,
    hasCustomDevice: Boolean,
    accentColor: Color,
    onOpenAudioOutput: () -> Unit,
    onShare: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val deviceIcon = when (activeCategory) {
        AudioOutputCategory.BLUETOOTH -> Icons.Rounded.BluetoothAudio
        AudioOutputCategory.WIRED -> Icons.Rounded.Headphones
        else -> Icons.Rounded.SpeakerGroup
    }

    Row(
        modifier = modifier.testTag("now_playing_utility_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onOpenAudioOutput,
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_audio_output_button")
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = stringResource(R.string.audio_output_desc),
                tint = if (hasCustomDevice) accentColor else colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Small)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
        ) {
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .size(PulseIconSize.TouchTarget)
                    .testTag("now_playing_share_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.menu_share),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(PulseIconSize.Small)
                )
            }

            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier
                    .size(PulseIconSize.TouchTarget)
                    .testTag("now_playing_queue_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = stringResource(R.string.now_playing_queue_desc),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

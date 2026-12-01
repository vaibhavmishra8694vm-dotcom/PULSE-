package com.vgm.player.ui.player

import androidx.compose.foundation.basicMarquee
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.Song
import com.vgm.player.player.AudioOutputCategory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgm.player.ui.components.GlassIconButton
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
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_title")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_artist")
            )
        }

        GlassIconButton(
            onClick = onToggleLike,
            isActive = isLiked,
            activeColor = accentColor,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_like_button")
        ) {
            Icon(
                imageVector = if (isLiked) {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.Filled.AddCircleOutline
                },
                contentDescription = stringResource(
                    if (isLiked) R.string.unlike_song_desc else R.string.like_song_desc
                ),
                tint = if (isLiked) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(23.dp)
            )
        }

        GlassIconButton(
            onClick = onExcludeTrack,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_exclude_button")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.exclude_song_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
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
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
private fun NowPlayingSeekBar(
    song: Song,
    durationMsInput: Long,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val durationMs = remember(song.id, durationMsInput, song.durationMs) {
        maxOf(durationMsInput, song.durationMs, 1L)
    }
    var isDragging by remember(song.id) { mutableStateOf(false) }
    var dragPositionMs by remember(song.id) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(song.id) { mutableStateOf<Long?>(null) }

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

    Column(modifier = modifier) {
        Slider(
            value = displayedPositionMs.toFloat(),
            onValueChange = { newValue ->
                isDragging = true
                dragPositionMs = newValue
            },
            onValueChangeFinished = {
                val targetMs = dragPositionMs.roundToLong().coerceIn(0L, durationMs)
                pendingSeekTargetMs = targetMs
                isDragging = false
                onSeekTo(targetMs)
            },
            valueRange = 0f..durationMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_seek_slider")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Song.formatDuration(displayedPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (isDragging) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("now_playing_current_time")
            )
            Text(
                text = Song.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("now_playing_total_time")
            )
        }
    }
}

@Composable
private fun NowPlayingControls(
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
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onToggleShuffle,
            isActive = shuffleEnabled,
            activeColor = accentColor,
            size = 44.dp,
            modifier = Modifier.testTag("now_playing_shuffle_button")
        ) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = stringResource(
                    if (shuffleEnabled) {
                        R.string.now_playing_shuffle_on_desc
                    } else {
                        R.string.now_playing_shuffle_off_desc
                    }
                ),
                tint = if (shuffleEnabled) {
                    accentColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_previous_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.now_playing_previous_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(36.dp)
            )
        }

        Surface(
            modifier = Modifier.size(playButtonSize),
            shape = CircleShape,
            color = accentColor
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_play_pause_button")
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = onAccentColor
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.mini_player_pause_desc else R.string.mini_player_play_desc
                        ),
                        tint = onAccentColor,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_next_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.mini_player_next_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(36.dp)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            GlassIconButton(
                onClick = onOpenSleepTimer,
                isActive = sleepTimer.isActive,
                activeColor = accentColor,
                size = 44.dp,
                modifier = Modifier.testTag("now_playing_sleep_timer_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bedtime,
                    contentDescription = stringResource(
                        if (sleepTimer.isActive) {
                            R.string.sleep_timer_active_desc
                        } else {
                            R.string.sleep_timer_desc
                        }
                    ),
                    tint = if (sleepTimer.isActive) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
                        style = MaterialTheme.typography.labelSmall.copy(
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
private fun NowPlayingUtilityRow(
    activeCategory: AudioOutputCategory,
    hasCustomDevice: Boolean,
    accentColor: Color,
    onOpenAudioOutput: () -> Unit,
    onShare: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deviceIcon = when (activeCategory) {
        AudioOutputCategory.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputCategory.WIRED -> Icons.Default.Headphones
        else -> Icons.Default.SpeakerGroup
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onOpenAudioOutput,
            isActive = hasCustomDevice,
            activeColor = accentColor,
            size = 40.dp,
            modifier = Modifier.testTag("now_playing_audio_output_button")
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = stringResource(R.string.audio_output_desc),
                tint = if (hasCustomDevice) {
                    accentColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GlassIconButton(
                onClick = onShare,
                size = 40.dp,
                modifier = Modifier.testTag("now_playing_share_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.menu_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }

            GlassIconButton(
                onClick = onOpenQueue,
                size = 40.dp,
                modifier = Modifier.testTag("now_playing_queue_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(R.string.now_playing_queue_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

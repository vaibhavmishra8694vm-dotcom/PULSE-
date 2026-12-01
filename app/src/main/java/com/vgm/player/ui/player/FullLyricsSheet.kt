package com.vgm.player.ui.player

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgm.player.R
import com.vgm.player.data.lyrics.LrcParser
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.ui.components.VgmQuietEmptyState
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTheme
import kotlinx.coroutines.flow.StateFlow

@Composable
fun FullLyricsSheet(
    song: Song,
    playerState: PlayerState,
    lyrics: SongLyrics,
    paletteColors: NowPlayingColors,
    onClose: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    BackHandler(onBack = onClose)
    val colors = VgmTheme.colors
    val view = LocalView.current

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            paletteColors.backgroundTop,
            paletteColors.backgroundMiddle,
            paletteColors.backgroundBottom
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("full_lyrics_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(VgmIconSize.TouchTarget)
                        .align(Alignment.CenterStart)
                        .testTag("full_lyrics_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.lyrics_collapse_desc),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(VgmIconSize.Large)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when (lyrics) {
                        is SongLyrics.Synced ->
                            "${song.artist} • ${stringResource(R.string.lyrics_synced_badge, lyrics.sourceLabel)}"
                        is SongLyrics.Plain ->
                            "${song.artist} • ${stringResource(R.string.lyrics_plain_badge, lyrics.sourceLabel)}"
                        else -> song.artist
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(VgmSpacing.Sm))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when (lyrics) {
                    SongLyrics.Loading -> {
                        CircularProgressIndicator(
                            color = paletteColors.accent,
                            strokeWidth = 2.5.dp
                        )
                    }

                    SongLyrics.None -> {
                        VgmQuietEmptyState(
                            icon = Icons.Rounded.MusicNote,
                            message = stringResource(R.string.lyrics_unavailable),
                            supportingText = stringResource(R.string.lyrics_unavailable_hint),
                            modifier = Modifier.testTag("full_lyrics_empty")
                        )
                    }

                    is SongLyrics.Plain -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Lg)
                                .testTag("full_lyrics_plain_text")
                        ) {
                            Text(
                                text = lyrics.text,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = colors.textPrimary
                            )
                        }
                    }

                    is SongLyrics.Synced -> {
                        SyncedLyricsList(
                            lyrics = lyrics,
                            fallbackPositionMs = playerState.positionMs,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            onSeekTo = onSeekTo
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = VgmSpacing.Md)
            ) {
                FullLyricsProgressBar(
                    durationMs = playerState.durationMs,
                    fallbackPositionMs = playerState.positionMs,
                    playbackPositionMsFlow = playbackPositionMsFlow,
                    accentColor = paletteColors.accent
                )
                Spacer(modifier = Modifier.height(VgmSpacing.Md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onPrevious()
                        },
                        modifier = Modifier
                            .size(VgmIconSize.TouchTarget)
                            .testTag("full_lyrics_previous_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.now_playing_previous_desc),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(paletteColors.accent)
                            .vgmPressClickable(
                                pressedScale = 0.94f,
                                role = Role.Button,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onTogglePlayPause()
                                }
                            )
                            .testTag("full_lyrics_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = stringResource(
                                if (playerState.isPlaying) {
                                    R.string.mini_player_pause_desc
                                } else {
                                    R.string.mini_player_play_desc
                                }
                            ),
                            tint = paletteColors.onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onNext()
                        },
                        modifier = Modifier
                            .size(VgmIconSize.TouchTarget)
                            .testTag("full_lyrics_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.mini_player_next_desc),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsList(
    lyrics: SongLyrics.Synced,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?,
    onSeekTo: (Long) -> Unit
) {
    val colors = VgmTheme.colors
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val activeIndex = LrcParser.findActiveLineIndex(
        lines = lyrics.lines,
        positionMs = livePositionMs
    )
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem(
                index = (activeIndex - 2).coerceAtLeast(0)
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("full_lyrics_synced_list"),
        contentPadding = PaddingValues(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
    ) {
        itemsIndexed(
            items = lyrics.lines,
            key = { idx, line -> "${idx}_${line.timestampMs}" },
            contentType = { _, _ -> "synced_lyric_line" }
        ) { idx, line ->
            val isActive = idx == activeIndex
            val isPast = activeIndex >= 0 && idx < activeIndex
            val textColor = when {
                isActive -> colors.textPrimary
                isPast -> colors.textTertiary
                else -> colors.textSecondary
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VgmShapes.Medium)
                    .clickable { onSeekTo(line.timestampMs) }
                    .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm)
                    .testTag("full_lyrics_line_$idx"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = if (isActive) 24.sp else 20.sp,
                        lineHeight = if (isActive) 32.sp else 28.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = textColor
                )
            }
        }
    }
}

@Composable
private fun FullLyricsProgressBar(
    durationMs: Long,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?,
    accentColor: Color
) {
    val colors = VgmTheme.colors
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val progress = if (durationMs > 0L) {
        (livePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    LinearProgressIndicator(
        progress = { progress },
        color = accentColor,
        trackColor = colors.textPrimary.copy(alpha = 0.16f),
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
    )
}

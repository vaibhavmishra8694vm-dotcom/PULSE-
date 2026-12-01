package com.vgm.player.ui.player

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgm.player.R
import com.vgm.player.data.lyrics.LrcParser
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.ui.components.AmbientGlassBackground
import com.vgm.player.ui.components.GlassIconButton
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("full_lyrics_sheet")
    ) {
        val hasDynamicTint = !song.albumArtUri.isNullOrBlank()
        AmbientGlassBackground(
            dynamicGlowColor = if (hasDynamicTint) paletteColors.accent else null,
            glowIntensity = if (hasDynamicTint) 1.0f else 0f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    GlassIconButton(
                        onClick = onClose,
                        size = 40.dp,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("full_lyrics_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.lyrics_collapse_desc),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(26.dp)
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
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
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
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Lyrics Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (lyrics) {
                        SongLyrics.Loading -> {
                            CircularProgressIndicator(color = paletteColors.accent)
                        }

                        SongLyrics.None -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp)
                                    .testTag("full_lyrics_empty"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(68.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = paletteColors.accent,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.lyrics_unavailable),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.lyrics_unavailable_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is SongLyrics.Plain -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 18.dp)
                                    .testTag("full_lyrics_plain_text")
                            ) {
                                Text(
                                    text = lyrics.text,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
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
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    FullLyricsProgressBar(
                        durationMs = playerState.durationMs,
                        fallbackPositionMs = playerState.positionMs,
                        playbackPositionMsFlow = playbackPositionMsFlow,
                        accentColor = paletteColors.accent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("full_lyrics_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = stringResource(R.string.now_playing_previous_desc),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = paletteColors.accent,
                            modifier = Modifier.size(56.dp)
                        ) {
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("full_lyrics_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) {
                                        Icons.Default.Pause
                                    } else {
                                        Icons.Default.PlayArrow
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
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("full_lyrics_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = stringResource(R.string.mini_player_next_desc),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }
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
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = lyrics.lines,
            key = { idx, line -> "${idx}_${line.timestampMs}" },
            contentType = { _, _ -> "synced_lyric_line" }
        ) { idx, line ->
            val isActive = idx == activeIndex
            val isPast = activeIndex >= 0 && idx < activeIndex
            val textColor = when {
                isActive -> MaterialTheme.colorScheme.onSurface
                isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSeekTo(line.timestampMs) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("full_lyrics_line_$idx"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = if (isActive) 24.sp else 20.sp,
                        lineHeight = if (isActive) 32.sp else 28.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold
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
    accentColor: androidx.compose.ui.graphics.Color
) {
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val progress = if (durationMs > 0L) {
        (livePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    LinearProgressIndicator(
        progress = { progress },
        color = accentColor,
        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
    )
}

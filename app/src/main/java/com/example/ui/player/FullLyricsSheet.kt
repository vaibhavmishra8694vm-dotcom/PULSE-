package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.lyrics.LrcParser
import com.example.domain.model.PlayerState
import com.example.domain.model.Song
import com.example.domain.model.SongLyrics
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmVioletSecondary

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
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("full_lyrics_sheet")
    ) {
        AmbientGlassBackground(
            dynamicGlowColor = paletteColors.accent,
            secondaryGlowColor = VgmVioletSecondary,
            glowIntensity = 1.25f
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
                // Floating pill header
                GlassSurface(
                    shape = CircleShape,
                    containerColor = VgmGlassElevated,
                    containerAlpha = 0.62f,
                    enableBackdropBlur = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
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
                }

                Spacer(modifier = Modifier.height(8.dp))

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
                            GlassSurface(
                                shape = RoundedCornerShape(28.dp),
                                containerColor = VgmGlassElevated,
                                containerAlpha = 0.56f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("full_lyrics_empty")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    GlassSurface(
                                        modifier = Modifier.size(72.dp),
                                        shape = CircleShape,
                                        containerColor = paletteColors.accent,
                                        containerAlpha = 0.16f,
                                        accentBorderColor = paletteColors.accent
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = paletteColors.accent,
                                                modifier = Modifier.size(34.dp)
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
                            val activeIndex = LrcParser.findActiveLineIndex(
                                lines = lyrics.lines,
                                positionMs = playerState.positionMs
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
                                    key = { idx, line -> "${idx}_${line.timestampMs}" }
                                ) { idx, line ->
                                    val isActive = idx == activeIndex
                                    val isPast = activeIndex >= 0 && idx < activeIndex
                                    val textColor = when {
                                        isActive -> Color.White
                                        isPast -> Color.White.copy(alpha = 0.42f)
                                        else -> Color.White.copy(alpha = 0.68f)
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
                    }
                }

                // Bottom frosted glass mini transport capsule
                GlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    containerColor = VgmGlassBase,
                    containerAlpha = 0.66f,
                    tintColor = paletteColors.accent,
                    enableBackdropBlur = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { playerState.progress },
                            color = paletteColors.accent,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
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
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = paletteColors.accent,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(56.dp)
                                    .shadow(
                                        elevation = 12.dp,
                                        shape = CircleShape,
                                        ambientColor = paletteColors.accent.copy(alpha = 0.45f)
                                    )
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
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

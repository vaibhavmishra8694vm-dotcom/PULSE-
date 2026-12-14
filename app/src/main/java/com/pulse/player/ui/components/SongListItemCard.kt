package com.pulse.player.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pulse.player.R
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.library.isOnlineTrack
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun SongListItemCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onSongInfo: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    var menuExpanded by remember { mutableStateOf(false) }

    val imageRequest = remember(song.albumArtUri) {
        ImageRequest.Builder(context)
            .data(song.albumArtUri)
            .crossfade(false)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .size(168)
            .build()
    }

    val artistColor = if (colors.isDark) {
        colors.textPrimary.copy(alpha = 0.60f)
    } else {
        colors.textSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .pulseQuietRowClickable(onClick = onClick)
            .padding(
                start = PulseSpacing.ScreenHorizontal,
                top = PulseSpacing.Sm,
                bottom = PulseSpacing.Sm,
                end = PulseSpacing.Xs
            )
            .testTag("song_item_${song.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(PulseShapes.Small)
                .background(colors.surfaceElevated)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.album_art_desc, song.title),
                placeholder = placeholderPainter,
                error = placeholderPainter,
                fallback = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("song_album_art_${song.id}")
            )
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = song.title,
                style = PulseTextStyles.SongTitle.copy(
                    fontWeight = if (isCurrentSong) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (isCurrentSong) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("song_title_${song.id}")
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isCurrentSong) {
                    AnimatedEqualizerIndicator(
                        isPlaying = isPlaying,
                        color = colors.accent,
                        description = stringResource(R.string.now_playing_indicator_desc),
                        modifier = Modifier
                            .size(12.dp)
                            .testTag("song_playing_icon_${song.id}")
                    )
                }

                Text(
                    text = song.artist,
                    style = PulseTextStyles.SongSubtitle,
                    color = artistColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("song_artist_${song.id}")
                )
            }
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Sm))

        Text(
            text = song.formattedDuration,
            style = PulseTextStyles.TabularDuration,
            color = colors.textTertiary,
            modifier = Modifier
                .padding(horizontal = PulseSpacing.Xs)
                .testTag("song_duration_${song.id}")
        )

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(PulseIconSize.TouchTarget)
                    .testTag("song_menu_button_${song.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.song_options_desc, song.title),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(PulseIconSize.Small)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = PulseShapes.Dialog,
                containerColor = colors.surfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_play_next), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                    modifier = Modifier.testTag("menu_play_next_${song.id}")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_add_to_queue), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                    modifier = Modifier.testTag("menu_add_to_queue_${song.id}")
                )
                if (onAddToPlaylist != null && !song.isOnlineTrack) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_add_to_playlist), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                        modifier = Modifier.testTag("menu_add_to_playlist_${song.id}")
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_song_info), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSongInfo()
                    },
                    modifier = Modifier.testTag("menu_song_info_${song.id}")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_share), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onShare()
                    },
                    modifier = Modifier.testTag("menu_share_${song.id}")
                )
                if (onDelete != null && !song.isOnlineTrack) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_delete),
                                color = colors.destructive
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = colors.destructive,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("menu_delete_${song.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedEqualizerIndicator(
    isPlaying: Boolean,
    color: Color,
    description: String,
    modifier: Modifier = Modifier
) {
    val reduceMotion = PulseTheme.reduceMotion
    val barFractions = if (isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "eq_bars")
        val bar1 by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_1"
        )
        val bar2 by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 440, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_2"
        )
        val bar3 by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.98f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 310, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_3"
        )
        Triple(bar1, bar2, bar3)
    } else {
        Triple(0.35f, 0.72f, 0.48f)
    }

    Canvas(
        modifier = modifier.semantics {
            contentDescription = description
        }
    ) {
        val spacing = size.width * 0.14f
        val barWidth = (size.width - spacing * 2f) / 3f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val heights = listOf(barFractions.first, barFractions.second, barFractions.third)

        heights.forEachIndexed { index, fraction ->
            val barHeight = (size.height * fraction).coerceAtLeast(barWidth)
            val left = index * (barWidth + spacing)
            val top = size.height - barHeight
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = radius
            )
        }
    }
}

package com.vgm.player.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.Song
import com.vgm.player.ui.components.SongListItemCard
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

@Composable
fun ArtistDetailScreen(
    artist: Artist?,
    currentSongId: Long?,
    isPlaying: Boolean,
    bottomOverlayPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    var hadArtist by remember { mutableStateOf(artist != null) }
    LaunchedEffect(artist) {
        if (artist != null) {
            hadArtist = true
        } else if (hadArtist) {
            onBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("artist_detail_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(VgmIconSize.TouchTarget)
                        .testTag("artist_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(VgmIconSize.Standard)
                    )
                }
                Spacer(modifier = Modifier.width(VgmSpacing.Xs))
                Text(
                    text = artist?.name ?: stringResource(R.string.unknown_artist),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = VgmSpacing.Md)
                )
            }
        }

        if (artist == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_library_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
            return
        }

        val context = LocalContext.current
        val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
        val avatarRequest = remember(artist.avatarUri) {
            ImageRequest.Builder(context)
                .data(artist.avatarUri)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .crossfade(true)
                .size(320)
                .build()
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("artist_detail_songs_list"),
                contentPadding = PaddingValues(
                    top = VgmSpacing.Sm,
                    bottom = bottomOverlayPadding + VgmSpacing.Lg
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "artist_header", contentType = "artist_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = VgmSpacing.Xl, vertical = VgmSpacing.Lg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(132.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                        ) {
                            AsyncImage(
                                model = avatarRequest,
                                contentDescription = stringResource(R.string.album_art_desc, artist.name),
                                placeholder = placeholderPainter,
                                error = placeholderPainter,
                                fallback = placeholderPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Spacer(modifier = Modifier.height(VgmSpacing.Lg))

                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(VgmSpacing.Xs))

                        val songsPart = if (artist.songCount == 1) {
                            stringResource(R.string.song_count_single)
                        } else {
                            stringResource(R.string.song_count_header, artist.songCount)
                        }
                        val albumsPart = if (artist.albumCount == 1) {
                            stringResource(R.string.album_count_single)
                        } else {
                            stringResource(R.string.album_count_header, artist.albumCount)
                        }

                        Text(
                            text = "${stringResource(R.string.artist_meta_format, songsPart, albumsPart)} · ${artist.formattedTotalDuration}",
                            style = VgmTextStyles.TabularDuration,
                            color = colors.textTertiary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(VgmSpacing.Lg))

                        Button(
                            onClick = { onPlayAll(artist.songs) },
                            enabled = artist.songs.isNotEmpty(),
                            shape = VgmShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = VgmSpacing.Xl, vertical = VgmSpacing.Md),
                            modifier = Modifier
                                .height(VgmIconSize.TouchTarget)
                                .testTag("artist_play_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(VgmIconSize.Small)
                            )
                            Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                            Text(
                                text = stringResource(R.string.play_all),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                items(
                    items = artist.songs,
                    key = { song -> song.id },
                    contentType = { "song_row" }
                ) { song ->
                    val isCurrent = currentSongId == song.id
                    SongListItemCard(
                        song = song,
                        isCurrentSong = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        onClick = { onSongClick(song, artist.songs) },
                        onPlayNext = { onPlayNext(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onSongInfo = { onSongInfo(song) },
                        onShare = { onShare(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                        onDelete = { onDeleteSong(song) }
                    )
                }
            }
        }
    }
}

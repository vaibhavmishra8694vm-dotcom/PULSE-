package com.pulse.player.ui.library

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.components.SongListItemCard
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun AlbumDetailScreen(
    album: Album?,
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
    val colors = PulseTheme.colors
    var hadAlbum by remember { mutableStateOf(album != null) }
    LaunchedEffect(album) {
        if (album != null) {
            hadAlbum = true
        } else if (hadAlbum) {
            onBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("album_detail_screen")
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
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("album_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(PulseIconSize.Standard)
                    )
                }
                Spacer(modifier = Modifier.width(PulseSpacing.Xs))
                Text(
                    text = album?.name ?: stringResource(R.string.unknown_album),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = PulseSpacing.Md)
                )
            }
        }

        if (album == null) {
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
        val coverRequest = remember(album.albumArtUri) {
            ImageRequest.Builder(context)
                .data(album.albumArtUri)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .crossfade(true)
                .size(512)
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
                    .testTag("album_detail_songs_list"),
                contentPadding = PaddingValues(
                    top = PulseSpacing.Sm,
                    bottom = bottomOverlayPadding + PulseSpacing.Lg
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "album_header", contentType = "album_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Lg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(188.dp)
                                .clip(PulseShapes.Medium)
                                .background(colors.surface)
                        ) {
                            AsyncImage(
                                model = coverRequest,
                                contentDescription = stringResource(R.string.album_art_desc, album.name),
                                placeholder = placeholderPainter,
                                error = placeholderPainter,
                                fallback = placeholderPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Spacer(modifier = Modifier.height(PulseSpacing.Lg))

                        Text(
                            text = album.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(PulseSpacing.Xs))

                        Text(
                            text = album.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(PulseSpacing.Xs))

                        val countLabel = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)
                        Text(
                            text = "$countLabel · ${album.formattedTotalDuration}",
                            style = PulseTextStyles.TabularDuration,
                            color = colors.textTertiary
                        )

                        Spacer(modifier = Modifier.height(PulseSpacing.Lg))

                        Button(
                            onClick = { onPlayAll(album.songs) },
                            enabled = album.songs.isNotEmpty(),
                            shape = PulseShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Md),
                            modifier = Modifier
                                .height(PulseIconSize.TouchTarget)
                                .testTag("album_play_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                            Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                            Text(
                                text = stringResource(R.string.play_all),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                items(
                    items = album.songs,
                    key = { song -> song.id },
                    contentType = { "song_row" }
                ) { song ->
                    val isCurrent = currentSongId == song.id
                    SongListItemCard(
                        song = song,
                        isCurrentSong = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        onClick = { onSongClick(song, album.songs) },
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

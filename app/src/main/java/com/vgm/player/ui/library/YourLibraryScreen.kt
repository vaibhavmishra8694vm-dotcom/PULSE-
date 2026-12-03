package com.vgm.player.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Album
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.Song
import com.vgm.player.ui.components.SongListItemCard
import com.vgm.player.ui.components.VgmFilterPill
import com.vgm.player.ui.components.VgmQuietEmptyState
import com.vgm.player.ui.components.VgmSectionHeader
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.playlist.DeletePlaylistDialog
import com.vgm.player.ui.playlist.PlaylistCollageCover
import com.vgm.player.ui.playlist.PlaylistNameDialog
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

private enum class YourLibraryFilter(val tag: String) {
    ALL("all"),
    PLAYLISTS("playlists"),
    ALBUMS("albums"),
    ARTISTS("artists"),
    FAVORITES("favorites")
}

@Composable
fun YourLibraryScreen(
    albums: List<Album>,
    artists: List<Artist>,
    favoriteSongs: List<Song>,
    playlists: List<Playlist> = emptyList(),
    currentSongId: Long?,
    isPlaying: Boolean,
    bottomOverlayPadding: Dp,
    onOpenDrawer: () -> Unit,
    onPlaylistClick: (Playlist) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Playlist) -> Unit = {},
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onPlayFavoritesAll: (List<Song>) -> Unit,
    onFavoriteSongClick: (Song, List<Song>) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    var selectedFilter by rememberSaveable { mutableStateOf(YourLibraryFilter.ALL) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("your_library_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = VgmSpacing.Sm,
                        end = VgmSpacing.ScreenHorizontal,
                        top = VgmSpacing.Sm,
                        bottom = VgmSpacing.Xs
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(VgmIconSize.TouchTarget)
                        .clip(CircleShape)
                        .vgmPressClickable(onClick = onOpenDrawer)
                        .testTag("your_library_drawer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "V",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(VgmSpacing.Xs))

                Text(
                    text = stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YourLibraryFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        YourLibraryFilter.ALL -> stringResource(R.string.filter_all)
                        YourLibraryFilter.PLAYLISTS -> stringResource(R.string.tab_playlists)
                        YourLibraryFilter.ALBUMS -> stringResource(R.string.tab_albums)
                        YourLibraryFilter.ARTISTS -> stringResource(R.string.tab_artists)
                        YourLibraryFilter.FAVORITES -> stringResource(R.string.filter_favorites_label)
                    }
                    VgmFilterPill(
                        label = label,
                        selected = filter == selectedFilter,
                        onClick = { selectedFilter = filter },
                        testTag = "your_library_filter_${filter.tag}"
                    )
                }
            }

            val showEmptyAlbumsState = selectedFilter == YourLibraryFilter.ALBUMS && albums.isEmpty()
            val showEmptyArtistsState = selectedFilter == YourLibraryFilter.ARTISTS && artists.isEmpty()

            if (showEmptyAlbumsState || showEmptyArtistsState) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomOverlayPadding),
                    contentAlignment = Alignment.Center
                ) {
                    VgmQuietEmptyState(
                        icon = Icons.Outlined.LibraryMusic,
                        message = stringResource(R.string.library_empty_title),
                        supportingText = stringResource(R.string.library_empty_body)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("your_library_list"),
                    contentPadding = PaddingValues(
                        top = VgmSpacing.Xs,
                        bottom = bottomOverlayPadding + VgmSpacing.Lg
                    )
                ) {
                    if (selectedFilter == YourLibraryFilter.ALL || selectedFilter == YourLibraryFilter.FAVORITES) {
                        item(key = "liked_songs_entry", contentType = "liked_songs_row") {
                            LikedSongsCollectionRow(
                                likedCount = favoriteSongs.size,
                                onClick = {
                                    if (selectedFilter != YourLibraryFilter.FAVORITES) {
                                        selectedFilter = YourLibraryFilter.FAVORITES
                                    } else if (favoriteSongs.isNotEmpty()) {
                                        onPlayFavoritesAll(favoriteSongs)
                                    }
                                },
                                onShuffleClick = {
                                    if (favoriteSongs.isNotEmpty()) {
                                        onPlayFavoritesAll(favoriteSongs.shuffled())
                                    }
                                }
                            )
                        }
                    }

                    if (selectedFilter == YourLibraryFilter.ALL || selectedFilter == YourLibraryFilter.PLAYLISTS) {
                        item(key = "your_library_playlists_header", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.library_playlists_section),
                                actionLabel = stringResource(R.string.playlist_create_button),
                                onActionClick = { showCreateDialog = true },
                                modifier = Modifier
                                    .padding(top = VgmSpacing.Md)
                                    .testTag("create_playlist_button")
                            )
                        }

                        if (playlists.isEmpty()) {
                            item(key = "your_library_playlists_empty", contentType = "empty_hint") {
                                Text(
                                    text = stringResource(R.string.playlist_empty_section_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier
                                        .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
                                        .testTag("your_library_playlists_empty_hint")
                                )
                            }
                        } else {
                            items(
                                items = playlists,
                                key = { playlist -> "lib_playlist_${playlist.id}" },
                                contentType = { "playlist_row" }
                            ) { playlist ->
                                LibraryPlaylistRow(
                                    playlist = playlist,
                                    onClick = { onPlaylistClick(playlist) },
                                    onRenameClick = { playlistToRename = playlist },
                                    onDeleteClick = { playlistToDelete = playlist }
                                )
                            }
                        }
                    }

                    if (selectedFilter == YourLibraryFilter.FAVORITES) {
                        if (favoriteSongs.isEmpty()) {
                            item(key = "favorites_empty_msg", contentType = "empty_hint") {
                                Text(
                                    text = stringResource(R.string.empty_favorites_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(
                                        horizontal = VgmSpacing.ScreenHorizontal,
                                        vertical = VgmSpacing.Lg
                                    )
                                )
                            }
                        } else {
                            items(
                                items = favoriteSongs,
                                key = { song -> "lib_fav_${song.id}" },
                                contentType = { "song_row" }
                            ) { song ->
                                val isCurrent = currentSongId == song.id
                                SongListItemCard(
                                    song = song,
                                    isCurrentSong = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    onClick = { onFavoriteSongClick(song, favoriteSongs) },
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

                    if ((selectedFilter == YourLibraryFilter.ALL || selectedFilter == YourLibraryFilter.ALBUMS) &&
                        albums.isNotEmpty()
                    ) {
                        item(key = "your_library_albums_header", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.library_albums_section),
                                actionLabel = if (selectedFilter == YourLibraryFilter.ALL) {
                                    stringResource(R.string.see_all_action)
                                } else null,
                                onActionClick = if (selectedFilter == YourLibraryFilter.ALL) {
                                    { selectedFilter = YourLibraryFilter.ALBUMS }
                                } else null,
                                modifier = Modifier.padding(top = VgmSpacing.Md)
                            )
                        }
                        items(
                            items = albums,
                            key = { album -> "lib_album_${album.key}" },
                            contentType = { "album_row" }
                        ) { album ->
                            LibraryAlbumRow(album = album, onClick = { onAlbumClick(album) })
                        }
                    }

                    if ((selectedFilter == YourLibraryFilter.ALL || selectedFilter == YourLibraryFilter.ARTISTS) &&
                        artists.isNotEmpty()
                    ) {
                        item(key = "your_library_artists_header", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.library_artists_section),
                                actionLabel = if (selectedFilter == YourLibraryFilter.ALL) {
                                    stringResource(R.string.see_all_action)
                                } else null,
                                onActionClick = if (selectedFilter == YourLibraryFilter.ALL) {
                                    { selectedFilter = YourLibraryFilter.ARTISTS }
                                } else null,
                                modifier = Modifier.padding(top = VgmSpacing.Md)
                            )
                        }
                        items(
                            items = artists,
                            key = { artist -> "lib_artist_${artist.key}" },
                            contentType = { "artist_row" }
                        ) { artist ->
                            LibraryArtistRow(artist = artist, onClick = { onArtistClick(artist) })
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_create_title),
            confirmLabel = stringResource(R.string.create_button),
            onConfirm = { trimmed ->
                showCreateDialog = false
                onCreatePlaylist(trimmed)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    playlistToRename?.let { target ->
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_rename_title),
            confirmLabel = stringResource(R.string.rename_button),
            initialName = target.name,
            onConfirm = { trimmed ->
                playlistToRename = null
                onRenamePlaylist(target.id, trimmed)
            },
            onDismiss = { playlistToRename = null }
        )
    }

    playlistToDelete?.let { target ->
        DeletePlaylistDialog(
            playlist = target,
            onConfirmDelete = {
                playlistToDelete = null
                onDeletePlaylist(target)
            },
            onDismiss = { playlistToDelete = null }
        )
    }
}

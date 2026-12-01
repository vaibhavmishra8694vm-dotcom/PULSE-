package com.vgm.player.ui.library

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Album
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.Song
import com.vgm.player.ui.components.SongListItemCard
import com.vgm.player.ui.playlist.DeletePlaylistDialog
import com.vgm.player.ui.playlist.PlaylistCollageCover
import com.vgm.player.ui.playlist.PlaylistNameDialog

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
    var selectedFilter by rememberSaveable { mutableStateOf(YourLibraryFilter.ALL) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenDrawer)
                        .testTag("your_library_drawer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "V",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    LibraryCollectionChip(
                        label = label,
                        selected = filter == selectedFilter,
                        onClick = { selectedFilter = filter },
                        modifier = Modifier.testTag("your_library_filter_${filter.tag}")
                    )
                }
            }

            val showEmptyAlbumsState = selectedFilter == YourLibraryFilter.ALBUMS && albums.isEmpty()
            val showEmptyArtistsState = selectedFilter == YourLibraryFilter.ARTISTS && artists.isEmpty()

            if (showEmptyAlbumsState || showEmptyArtistsState) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                        .padding(bottom = bottomOverlayPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.library_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.library_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("your_library_list"),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = bottomOverlayPadding + 16.dp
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = 8.dp,
                                        top = 12.dp,
                                        bottom = 4.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.library_playlists_section),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )

                                TextButton(
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("create_playlist_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_create_button),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (playlists.isEmpty()) {
                            item(key = "your_library_playlists_empty", contentType = "empty_hint") {
                                Text(
                                    text = stringResource(R.string.playlist_empty_section_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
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
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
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
                            Text(
                                text = stringResource(R.string.library_albums_section),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 14.dp,
                                    bottom = 6.dp
                                )
                            )
                        }
                        items(
                            items = albums,
                            key = { album -> "lib_album_${album.key}" },
                            contentType = { "album_row" }
                        ) { album ->
                            LibraryAlbumRow(
                                album = album,
                                onClick = { onAlbumClick(album) }
                            )
                        }
                    }

                    if ((selectedFilter == YourLibraryFilter.ALL || selectedFilter == YourLibraryFilter.ARTISTS) &&
                        artists.isNotEmpty()
                    ) {
                        item(key = "your_library_artists_header", contentType = "section_header") {
                            Text(
                                text = stringResource(R.string.library_artists_section),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 14.dp,
                                    bottom = 6.dp
                                )
                            )
                        }
                        items(
                            items = artists,
                            key = { artist -> "lib_artist_${artist.key}" },
                            contentType = { "artist_row" }
                        ) { artist ->
                            LibraryArtistRow(
                                artist = artist,
                                onClick = { onArtistClick(artist) }
                            )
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

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val countLabel = when (playlist.songCount) {
        0 -> stringResource(R.string.song_count_zero)
        1 -> stringResource(R.string.song_count_single)
        else -> stringResource(R.string.song_count_header, playlist.songCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("your_library_playlist_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaylistCollageCover(
            artUris = playlist.collageArtUris,
            contentDescription = stringResource(R.string.album_art_desc, playlist.name),
            cornerRadius = 6.dp,
            imageSizePx = 168,
            modifier = Modifier.size(56.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("playlist_row_menu_${playlist.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.playlist_options_desc, playlist.name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_rename_playlist)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRenameClick()
                    },
                    modifier = Modifier.testTag("playlist_row_rename_${playlist.id}")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.menu_delete_playlist),
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeleteClick()
                    },
                    modifier = Modifier.testTag("playlist_row_delete_${playlist.id}")
                )
            }
        }
    }
}

@Composable
private fun LibraryCollectionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(durationMillis = 160),
        label = "lib_chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 160),
        label = "lib_chip_text"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(CircleShape)
                .background(backgroundColor)
                .padding(horizontal = 15.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LikedSongsCollectionRow(
    likedCount: Int,
    onClick: () -> Unit,
    onShuffleClick: () -> Unit
) {
    val subtitle = if (likedCount == 1) {
        stringResource(R.string.library_liked_songs_single)
    } else {
        stringResource(R.string.library_liked_songs_subtitle, likedCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            .testTag("your_library_liked_songs_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1DB954),
                            Color(0xFF14532D)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_liked_songs),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (likedCount > 0) {
            IconButton(
                onClick = onShuffleClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("your_library_liked_shuffle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.shuffle_all),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LibraryAlbumRow(
    album: Album,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(album.albumArtUri) {
        ImageRequest.Builder(context)
            .data(album.albumArtUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(168)
            .build()
    }
    val songCountLabel = if (album.songCount == 1) {
        stringResource(R.string.song_count_single)
    } else {
        stringResource(R.string.song_count_header, album.songCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("your_library_album_${album.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.album_art_desc, album.name),
                placeholder = placeholderPainter,
                error = placeholderPainter,
                fallback = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${album.artist} • $songCountLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun LibraryArtistRow(
    artist: Artist,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(artist.avatarUri) {
        ImageRequest.Builder(context)
            .data(artist.avatarUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(168)
            .build()
    }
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("your_library_artist_${artist.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.album_art_desc, artist.name),
                placeholder = placeholderPainter,
                error = placeholderPainter,
                fallback = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.artist_meta_format, songsPart, albumsPart),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

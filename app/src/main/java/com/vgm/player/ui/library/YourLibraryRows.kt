package com.vgm.player.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Album
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.Playlist
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.playlist.PlaylistCollageCover
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

@Composable
internal fun LibraryPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = VgmTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val countLabel = pluralStringResource(R.plurals.song_count, playlist.songCount, playlist.songCount)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(start = VgmSpacing.ScreenHorizontal, end = VgmSpacing.Xs, top = VgmSpacing.Sm, bottom = VgmSpacing.Sm)
            .testTag("your_library_playlist_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaylistCollageCover(
            artUris = playlist.collageArtUris,
            contentDescription = stringResource(R.string.album_art_desc, playlist.name),
            cornerRadius = 8.dp,
            imageSizePx = 168,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.width(VgmSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = VgmTextStyles.SongTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(VgmIconSize.TouchTarget)
                    .testTag("playlist_row_menu_${playlist.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.playlist_options_desc, playlist.name),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(VgmIconSize.Small)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = VgmShapes.Dialog,
                containerColor = colors.surfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_rename_playlist), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(VgmIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRenameClick()
                    },
                    modifier = Modifier.testTag("playlist_row_rename_${playlist.id}")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_delete_playlist), color = colors.destructive) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(VgmIconSize.Small)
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
internal fun LikedSongsCollectionRow(
    likedCount: Int,
    onClick: () -> Unit,
    onShuffleClick: () -> Unit
) {
    val colors = VgmTheme.colors
    val subtitle = pluralStringResource(R.plurals.liked_songs_count, likedCount, likedCount)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(start = VgmSpacing.ScreenHorizontal, end = VgmSpacing.Sm, top = VgmSpacing.Sm, bottom = VgmSpacing.Sm)
            .testTag("your_library_liked_songs_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(VgmShapes.Small)
                .background(colors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(VgmIconSize.Standard)
            )
        }
        Spacer(modifier = Modifier.width(VgmSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_liked_songs),
                style = VgmTextStyles.SongTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (likedCount > 0) {
            IconButton(
                onClick = onShuffleClick,
                modifier = Modifier
                    .size(VgmIconSize.TouchTarget)
                    .testTag("your_library_liked_shuffle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.shuffle_all),
                    tint = colors.accent,
                    modifier = Modifier.size(VgmIconSize.Small)
                )
            }
        }
    }
}

@Composable
internal fun LibraryAlbumRow(album: Album, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = VgmTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(album.albumArtUri) {
        ImageRequest.Builder(context)
            .data(album.albumArtUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(168)
            .build()
    }
    val songCountLabel = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
            .testTag("your_library_album_${album.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(VgmShapes.Small)
                .background(colors.surfaceElevated)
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
        Spacer(modifier = Modifier.width(VgmSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                style = VgmTextStyles.SongTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${album.artist} · $songCountLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(VgmIconSize.Small)
        )
    }
}

@Composable
internal fun LibraryArtistRow(artist: Artist, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = VgmTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(artist.avatarUri) {
        ImageRequest.Builder(context)
            .data(artist.avatarUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(168)
            .build()
    }
    val songsPart = pluralStringResource(R.plurals.song_count, artist.songCount, artist.songCount)
    val albumsPart = pluralStringResource(R.plurals.album_count, artist.albumCount, artist.albumCount)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
            .testTag("your_library_artist_${artist.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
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
        Spacer(modifier = Modifier.width(VgmSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = VgmTextStyles.SongTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.artist_meta_format, songsPart, albumsPart),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(VgmIconSize.Small)
        )
    }
}

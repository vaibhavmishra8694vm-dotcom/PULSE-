package com.vgm.player.ui.search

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Album
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.Song
import com.vgm.player.ui.components.SongListItemCard
import com.vgm.player.ui.components.VgmQuietEmptyState
import com.vgm.player.ui.components.VgmSectionHeader
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

@Composable
fun SearchScreen(
    searchQuery: String,
    debouncedQuery: String,
    recentSearches: List<String>,
    songs: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    currentSongId: Long?,
    isPlaying: Boolean,
    bottomOverlayPadding: Dp,
    onSearchQueryChange: (String) -> Unit,
    onCommitRecentSearch: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onOpenDrawer: () -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasActiveQuery = searchQuery.isNotBlank()
    val effectiveQuery = debouncedQuery.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("search_screen"),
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
                        .testTag("search_drawer_button"),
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
                    text = stringResource(R.string.search_screen_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
                    .testTag("dedicated_search_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_songs_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(VgmIconSize.Small)
                    )
                },
                trailingIcon = {
                    if (hasActiveQuery) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("dedicated_clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.clear_search_desc),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(VgmIconSize.Small)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onCommitRecentSearch(searchQuery)
                        keyboardController?.hide()
                    }
                ),
                singleLine = true,
                shape = VgmShapes.Pill,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceElevated,
                    unfocusedContainerColor = colors.surfaceElevated,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                textStyle = MaterialTheme.typography.bodyMedium
            )

            if (!hasActiveQuery) {
                if (recentSearches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomOverlayPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        VgmQuietEmptyState(
                            icon = Icons.Rounded.Search,
                            message = stringResource(R.string.search_empty_prompt_title),
                            supportingText = stringResource(R.string.search_empty_prompt_body)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("recent_searches_list"),
                        contentPadding = PaddingValues(
                            top = VgmSpacing.Sm,
                            bottom = bottomOverlayPadding + VgmSpacing.Lg
                        )
                    ) {
                        item(key = "recent_searches_header", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.search_recent_title),
                                actionLabel = stringResource(R.string.search_clear_recent),
                                onActionClick = onClearRecentSearches
                            )
                        }

                        items(
                            items = recentSearches,
                            key = { query -> "recent_$query" },
                            contentType = { "recent_query" }
                        ) { recentQuery ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .vgmQuietRowClickable {
                                        onSearchQueryChange(recentQuery)
                                        onCommitRecentSearch(recentQuery)
                                    }
                                    .padding(
                                        start = VgmSpacing.ScreenHorizontal,
                                        end = VgmSpacing.Xs,
                                        top = VgmSpacing.Xs,
                                        bottom = VgmSpacing.Xs
                                    )
                                    .testTag("recent_search_item_$recentQuery"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = recentQuery,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveRecentSearch(recentQuery) },
                                    modifier = Modifier.size(VgmIconSize.TouchTarget)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(
                                            R.string.search_remove_recent_desc,
                                            recentQuery
                                        ),
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(VgmIconSize.Compact)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (effectiveQuery && songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomOverlayPadding),
                    contentAlignment = Alignment.Center
                ) {
                    VgmQuietEmptyState(
                        icon = Icons.Rounded.Search,
                        message = stringResource(R.string.no_results_title),
                        supportingText = stringResource(R.string.no_results_body)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("search_results_list"),
                    contentPadding = PaddingValues(
                        top = VgmSpacing.Sm,
                        bottom = bottomOverlayPadding + VgmSpacing.Lg
                    )
                ) {
                    if (songs.isNotEmpty()) {
                        item(key = "search_header_songs", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.search_section_songs),
                                modifier = Modifier.padding(top = VgmSpacing.Sm)
                            )
                        }
                        items(
                            items = songs,
                            key = { song -> "search_song_${song.id}" },
                            contentType = { "search_song" }
                        ) { song ->
                            val isCurrent = currentSongId == song.id
                            SongListItemCard(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                onClick = {
                                    onCommitRecentSearch(searchQuery)
                                    onSongClick(song)
                                },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(song) },
                                onSongInfo = { onSongInfo(song) },
                                onShare = { onShare(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onDelete = { onDeleteSong(song) }
                            )
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "search_header_albums", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.search_section_albums),
                                modifier = Modifier.padding(top = VgmSpacing.Lg)
                            )
                        }
                        items(
                            items = albums,
                            key = { album -> "search_album_${album.key}" },
                            contentType = { "search_album" }
                        ) { album ->
                            SearchAlbumRow(
                                album = album,
                                onClick = {
                                    onCommitRecentSearch(searchQuery)
                                    onAlbumClick(album)
                                }
                            )
                        }
                    }

                    if (artists.isNotEmpty()) {
                        item(key = "search_header_artists", contentType = "section_header") {
                            VgmSectionHeader(
                                title = stringResource(R.string.search_section_artists),
                                modifier = Modifier.padding(top = VgmSpacing.Lg)
                            )
                        }
                        items(
                            items = artists,
                            key = { artist -> "search_artist_${artist.key}" },
                            contentType = { "search_artist" }
                        ) { artist ->
                            SearchArtistRow(
                                artist = artist,
                                onClick = {
                                    onCommitRecentSearch(searchQuery)
                                    onArtistClick(artist)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAlbumRow(
    album: Album,
    onClick: () -> Unit
) {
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
    val songCountLabel = if (album.songCount == 1) {
        stringResource(R.string.song_count_single)
    } else {
        stringResource(R.string.song_count_header, album.songCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
            .testTag("search_album_row_${album.key}"),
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
private fun SearchArtistRow(
    artist: Artist,
    onClick: () -> Unit
) {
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
            .vgmQuietRowClickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
            .testTag("search_artist_row_${artist.key}"),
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

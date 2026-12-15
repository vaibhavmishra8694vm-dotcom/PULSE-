package com.pulse.player.ui.search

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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pulse.player.R
import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.components.SongListItemCard
import com.pulse.player.ui.components.PulseQuietEmptyState
import com.pulse.player.ui.components.PulseSectionHeader
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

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
    onlinePlaylists: List<OnlinePlaylist> = emptyList(),
    isSearchingOnline: Boolean = false,
    onOnlinePlaylistClick: (OnlinePlaylist) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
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
                        start = PulseSpacing.Sm,
                        end = PulseSpacing.ScreenHorizontal,
                        top = PulseSpacing.Sm,
                        bottom = PulseSpacing.Xs
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .clip(CircleShape)
                        .pulsePressClickable(onClick = onOpenDrawer)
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

                Spacer(modifier = Modifier.width(PulseSpacing.Xs))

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
                    .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm)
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
                        modifier = Modifier.size(PulseIconSize.Small)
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
                                modifier = Modifier.size(PulseIconSize.Small)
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
                shape = PulseShapes.Pill,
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
                        PulseQuietEmptyState(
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
                            top = PulseSpacing.Sm,
                            bottom = bottomOverlayPadding + PulseSpacing.Lg
                        )
                    ) {
                        item(key = "recent_searches_header", contentType = "section_header") {
                            PulseSectionHeader(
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
                                    .pulseQuietRowClickable {
                                        onSearchQueryChange(recentQuery)
                                        onCommitRecentSearch(recentQuery)
                                    }
                                    .padding(
                                        start = PulseSpacing.ScreenHorizontal,
                                        end = PulseSpacing.Xs,
                                        top = PulseSpacing.Xs,
                                        bottom = PulseSpacing.Xs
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
                                    modifier = Modifier.size(PulseIconSize.TouchTarget)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(
                                            R.string.search_remove_recent_desc,
                                            recentQuery
                                        ),
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(PulseIconSize.Compact)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (effectiveQuery &&
                !isSearchingOnline &&
                songs.isEmpty() &&
                albums.isEmpty() &&
                artists.isEmpty() &&
                onlinePlaylists.isEmpty()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomOverlayPadding),
                    contentAlignment = Alignment.Center
                ) {
                    PulseQuietEmptyState(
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
                        top = PulseSpacing.Sm,
                        bottom = bottomOverlayPadding + PulseSpacing.Lg
                    )
                ) {
                    if (isSearchingOnline) {
                        item(key = "search_online_loading", contentType = "loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = PulseSpacing.ScreenHorizontal,
                                        vertical = PulseSpacing.Sm
                                    )
                                    .testTag("search_online_loading_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                                Text(
                                    text = stringResource(R.string.search_searching_online),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    if (songs.isNotEmpty()) {
                        item(key = "search_header_songs", contentType = "section_header") {
                            PulseSectionHeader(
                                title = stringResource(R.string.search_section_songs),
                                modifier = Modifier.padding(top = PulseSpacing.Sm)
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

                    if (onlinePlaylists.isNotEmpty()) {
                        item(key = "search_header_online_playlists", contentType = "section_header") {
                            PulseSectionHeader(
                                title = stringResource(R.string.search_section_online_playlists),
                                modifier = Modifier.padding(top = PulseSpacing.Lg)
                            )
                        }
                        items(
                            items = onlinePlaylists,
                            key = { pl -> "search_online_playlist_${pl.id}" },
                            contentType = { "search_online_playlist" }
                        ) { playlist ->
                            SearchOnlinePlaylistRow(
                                playlist = playlist,
                                onClick = {
                                    onCommitRecentSearch(searchQuery)
                                    onOnlinePlaylistClick(playlist)
                                }
                            )
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "search_header_albums", contentType = "section_header") {
                            PulseSectionHeader(
                                title = stringResource(R.string.search_section_albums),
                                modifier = Modifier.padding(top = PulseSpacing.Lg)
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
                            PulseSectionHeader(
                                title = stringResource(R.string.search_section_artists),
                                modifier = Modifier.padding(top = PulseSpacing.Lg)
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
    val colors = PulseTheme.colors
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
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm)
            .testTag("search_album_row_${album.key}"),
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
                contentDescription = stringResource(R.string.album_art_desc, album.name),
                placeholder = placeholderPainter,
                error = placeholderPainter,
                fallback = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                style = PulseTextStyles.SongTitle,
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
            modifier = Modifier.size(PulseIconSize.Small)
        )
    }
}

@Composable
private fun SearchArtistRow(
    artist: Artist,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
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
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm)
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

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = PulseTextStyles.SongTitle,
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
            modifier = Modifier.size(PulseIconSize.Small)
        )
    }
}

@Composable
private fun SearchOnlinePlaylistRow(
    playlist: OnlinePlaylist,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(playlist.artworkUrl) {
        ImageRequest.Builder(context)
            .data(playlist.artworkUrl)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(168)
            .build()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm)
            .testTag("search_online_playlist_row_${playlist.sourcePlaylistId}"),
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
                contentDescription = stringResource(R.string.album_art_desc, playlist.title),
                placeholder = placeholderPainter,
                error = placeholderPainter,
                fallback = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = PulseTextStyles.SongTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = playlist.subtitle.ifBlank { playlist.source.displayName },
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
            modifier = Modifier.size(PulseIconSize.Small)
        )
    }
}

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Artist
import com.vgm.player.ui.components.LibraryEmptyStateView
import com.vgm.player.ui.components.LibrarySkeletonPlaceholder
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistsTab(
    artists: List<Artist>,
    totalCachedSongsCount: Int,
    debouncedQuery: String,
    isRefreshing: Boolean,
    hasCompletedInitialLoad: Boolean = true,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onRefresh: () -> Unit,
    onClearSearch: () -> Unit,
    onArtistClick: (Artist) -> Unit,
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("artists_tab_pull_refresh")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!hasCompletedInitialLoad) {
                LibrarySkeletonPlaceholder(
                    rowCount = 8,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .padding(bottom = bottomOverlayPadding)
                )
            } else if (artists.isEmpty()) {
                LibraryEmptyStateView(
                    isSearchFiltered = debouncedQuery.isNotBlank() && totalCachedSongsCount > 0,
                    isRefreshing = isRefreshing,
                    emptyTitle = stringResource(R.string.empty_artists_title),
                    emptyBody = stringResource(R.string.empty_library_body),
                    emptyIcon = Icons.Outlined.Person,
                    onRescan = onRefresh,
                    onClearSearch = onClearSearch,
                    modifier = Modifier.padding(bottom = bottomOverlayPadding)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("artists_lazy_column"),
                    contentPadding = PaddingValues(
                        top = VgmSpacing.Sm,
                        bottom = bottomOverlayPadding + VgmSpacing.Lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(VgmSpacing.Xs)
                ) {
                    items(
                        items = artists,
                        key = { artist -> artist.key },
                        contentType = { "artist_row" }
                    ) { artist ->
                        ArtistListRowCard(
                            artist = artist,
                            onClick = { onArtistClick(artist) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistListRowCard(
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
            .size(180)
            .build()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
            .testTag("artist_card_${artist.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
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

        Spacer(modifier = Modifier.width(VgmSpacing.Lg))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = VgmTextStyles.SongTitle.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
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

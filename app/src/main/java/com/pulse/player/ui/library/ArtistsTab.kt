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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.Artist
import com.pulse.player.ui.components.LibraryEmptyStateView
import com.pulse.player.ui.components.LibrarySkeletonPlaceholder
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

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
                        top = PulseSpacing.Sm,
                        bottom = bottomOverlayPadding + PulseSpacing.Lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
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
    val colors = PulseTheme.colors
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
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm)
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

        Spacer(modifier = Modifier.width(PulseSpacing.Lg))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = PulseTextStyles.SongTitle.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            val songsPart = pluralStringResource(R.plurals.song_count, artist.songCount, artist.songCount)
            val albumsPart = pluralStringResource(R.plurals.album_count, artist.albumCount, artist.albumCount)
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

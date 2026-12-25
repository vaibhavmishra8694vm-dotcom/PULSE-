package com.pulse.player.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.pulse.player.domain.model.Album
import com.pulse.player.ui.components.LibraryEmptyStateView
import com.pulse.player.ui.components.LibrarySkeletonPlaceholder
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsTab(
    albums: List<Album>,
    totalCachedSongsCount: Int,
    debouncedQuery: String,
    isRefreshing: Boolean,
    hasCompletedInitialLoad: Boolean = true,
    gridState: LazyGridState,
    bottomOverlayPadding: Dp,
    onRefresh: () -> Unit,
    onClearSearch: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("albums_tab_pull_refresh")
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
            } else if (albums.isEmpty()) {
                LibraryEmptyStateView(
                    isSearchFiltered = debouncedQuery.isNotBlank() && totalCachedSongsCount > 0,
                    isRefreshing = isRefreshing,
                    emptyTitle = stringResource(R.string.empty_albums_title),
                    emptyBody = stringResource(R.string.empty_library_body),
                    emptyIcon = Icons.Outlined.Album,
                    onRescan = onRefresh,
                    onClearSearch = onClearSearch,
                    modifier = Modifier.padding(bottom = bottomOverlayPadding)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .testTag("albums_lazy_grid"),
                    contentPadding = PaddingValues(
                        start = PulseSpacing.ScreenHorizontal,
                        end = PulseSpacing.ScreenHorizontal,
                        top = PulseSpacing.Md,
                        bottom = bottomOverlayPadding + PulseSpacing.Lg
                    ),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xl)
                ) {
                    items(
                        items = albums,
                        key = { album -> album.key },
                        contentType = { "album_card" }
                    ) { album ->
                        AlbumGridCard(
                            album = album,
                            onClick = { onAlbumClick(album) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumGridCard(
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
            .size(384)
            .build()
    }

    val songCountLabel = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PulseShapes.Medium)
            .pulsePressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("album_card_${album.key}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(PulseShapes.Medium)
                .background(colors.surface)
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

        Spacer(modifier = Modifier.height(PulseSpacing.Sm))

        Text(
            text = album.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "${album.artist} · $songCountLabel",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

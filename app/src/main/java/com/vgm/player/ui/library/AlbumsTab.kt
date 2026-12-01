package com.vgm.player.ui.library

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Album
import com.vgm.player.ui.components.LibraryEmptyStateView
import com.vgm.player.ui.components.LibrarySkeletonPlaceholder
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTheme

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
                        start = VgmSpacing.ScreenHorizontal,
                        end = VgmSpacing.ScreenHorizontal,
                        top = VgmSpacing.Md,
                        bottom = bottomOverlayPadding + VgmSpacing.Lg
                    ),
                    horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(VgmSpacing.Xl)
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
    val colors = VgmTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(album.albumArtUri) {
        ImageRequest.Builder(context)
            .data(album.albumArtUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(384)
            .build()
    }

    val songCountLabel = if (album.songCount == 1) {
        stringResource(R.string.song_count_single)
    } else {
        stringResource(R.string.song_count_header, album.songCount)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(VgmShapes.Medium)
            .vgmPressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("album_card_${album.key}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(VgmShapes.Medium)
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

        Spacer(modifier = Modifier.height(VgmSpacing.Sm))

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

package com.pulse.player.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pulse.player.R
import com.pulse.player.ui.components.LibraryEmptyStateView
import com.pulse.player.ui.components.LibrarySkeletonPlaceholder
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

/**
 * Spotify-style curated Home feed:
 * - Top 2-column compact Recent Music quick-access grid (playlists, albums, mixes, recent tracks)
 * - Horizontal curated shelves (Recents + Show all, Popular & Trending, Hindi & Regional,
 *   Mood & Genre Mixes, Popular Artists, Your Playlists & Mixes, Device Albums & Artists)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeCuratedFeed(
    feedState: HomeCuratedFeedState,
    isRefreshing: Boolean,
    hasCompletedInitialLoad: Boolean,
    currentSongId: Long?,
    isPlaying: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onRefresh: () -> Unit,
    onQuickAccessClick: (HomeQuickAccessItem) -> Unit,
    onShelfCardClick: (HomeShelfCard) -> Unit,
    onShelfCardQuickPlay: (HomeShelfCard) -> Unit,
    onShelfActionClick: (HomeShelfAction) -> Unit,
    headerBanner: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val quickAccessRows = remember(feedState.quickAccessItems) {
        feedState.quickAccessItems.chunked(2)
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_curated_pull_refresh")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!hasCompletedInitialLoad && feedState.isEmpty) {
                LibrarySkeletonPlaceholder(
                    rowCount = 8,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .padding(bottom = bottomOverlayPadding)
                )
            } else if (feedState.isEmpty) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (headerBanner != null) {
                        Spacer(modifier = Modifier.height(PulseSpacing.Sm))
                        headerBanner()
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        LibraryEmptyStateView(
                            isSearchFiltered = false,
                            isRefreshing = isRefreshing,
                            emptyTitle = stringResource(R.string.empty_library_title),
                            emptyBody = stringResource(R.string.empty_library_body),
                            emptyIcon = Icons.Outlined.MusicOff,
                            onRescan = onRefresh,
                            onClearSearch = {},
                            modifier = Modifier.padding(bottom = bottomOverlayPadding)
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("home_curated_lazy_column"),
                    contentPadding = PaddingValues(
                        top = PulseSpacing.Sm,
                        bottom = bottomOverlayPadding + PulseSpacing.Xl
                    ),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)
                ) {
                    if (headerBanner != null) {
                        item(key = "home_status_banner", contentType = "home_status_banner") {
                            headerBanner()
                        }
                    }

                    if (quickAccessRows.isNotEmpty()) {
                        item(key = "home_quick_access_grid", contentType = "home_quick_access_grid") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PulseSpacing.ScreenHorizontal)
                                    .testTag("home_recent_quick_grid"),
                                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                            ) {
                                quickAccessRows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                                    ) {
                                        val first = rowItems[0]
                                        HomeQuickAccessCard(
                                            item = first,
                                            isActive = first.song != null && first.song.id == currentSongId && isPlaying,
                                            onClick = { onQuickAccessClick(first) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (rowItems.size > 1) {
                                            val second = rowItems[1]
                                            HomeQuickAccessCard(
                                                item = second,
                                                isActive = second.song != null && second.song.id == currentSongId && isPlaying,
                                                onClick = { onQuickAccessClick(second) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(
                        items = feedState.shelves,
                        key = { it.id },
                        contentType = { "home_shelf_section" }
                    ) { section ->
                        HomeShelfSectionBlock(
                            section = section,
                            currentSongId = currentSongId,
                            isPlaying = isPlaying,
                            onCardClick = onShelfCardClick,
                            onCardQuickPlay = onShelfCardQuickPlay,
                            onActionClick = onShelfActionClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickAccessCard(
    item: HomeQuickAccessItem,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(PulseShapes.Small)
            .background(colors.quickCardSurface)
            .pulsePressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("home_quick_access_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeCollectionArtwork(
            artworkUris = item.artworkUris,
            kind = item.kind,
            contentDescription = stringResource(R.string.album_art_desc, item.title),
            size = 56.dp,
            shape = PulseShapes.Small,
            pixelSize = 168
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                ),
                color = if (isActive) colors.accent else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeShelfSectionBlock(
    section: HomeShelfSection,
    currentSongId: Long?,
    isPlaying: Boolean,
    onCardClick: (HomeShelfCard) -> Unit,
    onCardQuickPlay: (HomeShelfCard) -> Unit,
    onActionClick: (HomeShelfAction) -> Unit
) {
    val colors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_section_${section.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PulseSpacing.ScreenHorizontal),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(section.titleRes),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 26.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            val action = section.actionTarget
            if (action != null) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = PulseIconSize.TouchTarget, minHeight = PulseIconSize.TouchTarget)
                        .clip(PulseShapes.Pill)
                        .pulsePressClickable(onClick = { onActionClick(action) })
                        .padding(horizontal = PulseSpacing.Sm),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = stringResource(R.string.home_show_all),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("home_show_all_${section.id}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.Sm))

        LazyRow(
            contentPadding = PaddingValues(horizontal = PulseSpacing.ScreenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
        ) {
            items(
                items = section.cards,
                key = { it.id },
                contentType = { if (it.isCircular) "artist_card" else "collection_card" }
            ) { card ->
                if (card.isCircular) {
                    HomeCircularArtistCard(
                        card = card,
                        onClick = { onCardClick(card) }
                    )
                } else {
                    val isActiveTrack = card.song != null && card.song.id == currentSongId && isPlaying
                    HomeSquareCollectionCard(
                        card = card,
                        isActive = isActiveTrack,
                        onClick = { onCardClick(card) },
                        onQuickPlay = { onCardQuickPlay(card) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSquareCollectionCard(
    card: HomeShelfCard,
    isActive: Boolean,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val colors = PulseTheme.colors
    val cardWidth = 148.dp
    val showQuickPlayButton = card.kind == HomeCollectionKind.CURATED_MIX ||
        card.kind == HomeCollectionKind.PLAYLIST ||
        card.kind == HomeCollectionKind.ALBUM ||
        card.kind == HomeCollectionKind.FAVORITES

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(PulseShapes.Medium)
            .pulsePressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("home_card_${card.id}")
    ) {
        Box(modifier = Modifier.size(cardWidth)) {
            HomeCollectionArtwork(
                artworkUris = card.artworkUris,
                kind = card.kind,
                contentDescription = stringResource(R.string.album_art_desc, card.title),
                size = cardWidth,
                shape = PulseShapes.Medium,
                pixelSize = 360
            )

            if (showQuickPlayButton) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .pulsePressClickable(onClick = onQuickPlay)
                        .testTag("home_card_play_${card.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.home_play_collection_desc, card.title),
                        tint = colors.onAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.Sm))

        Text(
            text = card.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 19.sp
            ),
            color = if (isActive) colors.accent else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (card.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                ),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeCircularArtistCard(
    card: HomeShelfCard,
    onClick: () -> Unit
) {
    val colors = PulseTheme.colors
    val cardWidth = 128.dp
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(PulseShapes.Medium)
            .pulsePressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("home_artist_card_${card.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HomeCollectionArtwork(
            artworkUris = card.artworkUris,
            kind = HomeCollectionKind.ARTIST,
            contentDescription = stringResource(R.string.album_art_desc, card.title),
            size = cardWidth,
            shape = CircleShape,
            pixelSize = 320
        )

        Spacer(modifier = Modifier.height(PulseSpacing.Sm))

        Text(
            text = card.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp
            ),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (card.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Renders crisp artwork for Home tiles and collection headers:
 * - Liked Songs uses a signature Spotify-style deep emerald/teal heart gradient tile.
 * - Multi-cover playlists/mixes (4 distinct covers) render a clean 2x2 mosaic collage.
 * - Single-cover items render a crisp cover image with safe placeholder fallback.
 */
@Composable
internal fun HomeCollectionArtwork(
    artworkUris: List<String>,
    kind: HomeCollectionKind,
    contentDescription: String,
    size: Dp,
    shape: Shape,
    pixelSize: Int = 320,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    if (kind == HomeCollectionKind.FAVORITES) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size((size * 0.42f).coerceIn(22.dp, 72.dp))
            )
        }
        return
    }

    val distinctUris = remember(artworkUris) {
        artworkUris.filter { it.isNotBlank() }.distinct()
    }

    if (distinctUris.size >= 4 && (kind == HomeCollectionKind.PLAYLIST || kind == HomeCollectionKind.CURATED_MIX)) {
        val halfPixels = (pixelSize / 2).coerceAtLeast(96)
        Column(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(colors.surfaceElevated)
        ) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                CoverTile(
                    uri = distinctUris[0],
                    contentDescription = contentDescription,
                    pixelSize = halfPixels,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CoverTile(
                    uri = distinctUris[1],
                    contentDescription = null,
                    pixelSize = halfPixels,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                CoverTile(
                    uri = distinctUris[2],
                    contentDescription = null,
                    pixelSize = halfPixels,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CoverTile(
                    uri = distinctUris[3],
                    contentDescription = null,
                    pixelSize = halfPixels,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
        return
    }

    CoverTile(
        uri = distinctUris.firstOrNull(),
        contentDescription = contentDescription,
        pixelSize = pixelSize,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(colors.surfaceElevated)
    )
}

@Composable
private fun CoverTile(
    uri: String?,
    contentDescription: String?,
    pixelSize: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(uri, pixelSize) {
        ImageRequest.Builder(context)
            .data(uri)
            .crossfade(false)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .size(pixelSize)
            .build()
    }
    AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        placeholder = placeholderPainter,
        error = placeholderPainter,
        fallback = placeholderPainter,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

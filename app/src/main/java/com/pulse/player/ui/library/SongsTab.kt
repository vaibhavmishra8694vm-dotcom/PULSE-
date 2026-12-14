package com.pulse.player.ui.library

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pulse.player.R
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import com.pulse.player.ui.components.AlphabetFastScroller
import com.pulse.player.ui.components.LibraryEmptyStateView
import com.pulse.player.ui.components.LibrarySkeletonPlaceholder
import com.pulse.player.ui.components.SongListItemCard
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongsTab(
    songs: List<Song>,
    totalCachedSongsCount: Int,
    likedCount: Int,
    debouncedQuery: String,
    sortOption: SortOption,
    isRefreshing: Boolean,
    hasCompletedInitialLoad: Boolean = true,
    showQuickAccessGrid: Boolean = false,
    quickAccessSongs: List<Song> = emptyList(),
    showAlphabetScroller: Boolean = true,
    isFavoritesView: Boolean = false,
    headerTitle: String = stringResource(R.string.filter_all_songs),
    currentSongId: Long?,
    isPlaying: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onRefresh: () -> Unit,
    onClearSearch: () -> Unit,
    onSwitchToAllSongs: () -> Unit = {},
    onSongClick: (Song) -> Unit,
    onQuickAccessClick: (Song) -> Unit = onSongClick,
    onShuffleAll: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    alphabetIndexMap: Map<Char, Int> = emptyMap(),
    headerBanner: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = PulseTheme.reduceMotion

    // Fade list in once on initial load only (never while scrolling)
    var hasRevealedContent by rememberSaveable { mutableStateOf(songs.isNotEmpty()) }
    LaunchedEffect(hasCompletedInitialLoad, songs.isNotEmpty()) {
        if (hasCompletedInitialLoad && songs.isNotEmpty()) {
            hasRevealedContent = true
        }
    }
    val listRevealAlpha by animateFloatAsState(
        targetValue = if (hasRevealedContent) 1f else 0f,
        animationSpec = PulseMotion.standardTween(reduceMotion),
        label = "songs_first_load_fade"
    )

    val showAlphabetIndex = hasCompletedInitialLoad &&
        showAlphabetScroller &&
        sortOption.isTitleSort &&
        songs.isNotEmpty()
    val shouldShowQuickAccess = hasCompletedInitialLoad &&
        showQuickAccessGrid &&
        debouncedQuery.isBlank() &&
        quickAccessSongs.isNotEmpty()

    val quickAccessRows = remember(quickAccessSongs, shouldShowQuickAccess) {
        if (shouldShowQuickAccess) quickAccessSongs.chunked(2) else emptyList()
    }
    val bannerOffsetItems = if (headerBanner != null) 1 else 0
    val headerOffsetItems = bannerOffsetItems + quickAccessRows.size + 1

    val totalDurationFormatted = remember(songs) {
        Song.formatDuration(songs.sumOf { it.durationMs })
    }

    val activeLetter by remember(songs, listState, headerOffsetItems) {
        derivedStateOf {
            val songIdx = (listState.firstVisibleItemIndex - headerOffsetItems).coerceAtLeast(0)
            val firstSong = songs.getOrNull(songIdx)
            val ch = firstSong?.title?.trim()?.firstOrNull()?.uppercaseChar()
            if (ch != null && ch in 'A'..'Z') ch else if (firstSong != null) '#' else null
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("songs_tab_pull_refresh")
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
            } else if (songs.isEmpty()) {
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
                        if (isFavoritesView) {
                            val isSearchingFavorites = debouncedQuery.isNotBlank() && likedCount > 0
                            LibraryEmptyStateView(
                                isSearchFiltered = isSearchingFavorites,
                                isRefreshing = isRefreshing,
                                emptyTitle = stringResource(R.string.empty_favorites_title),
                                emptyBody = stringResource(R.string.empty_favorites_body),
                                emptyIcon = Icons.Outlined.FavoriteBorder,
                                actionLabel = stringResource(R.string.filter_all_songs),
                                onRescan = onSwitchToAllSongs,
                                onClearSearch = onClearSearch,
                                modifier = Modifier.padding(bottom = bottomOverlayPadding)
                            )
                        } else {
                            LibraryEmptyStateView(
                                isSearchFiltered = debouncedQuery.isNotBlank() && totalCachedSongsCount > 0,
                                isRefreshing = isRefreshing,
                                emptyTitle = stringResource(R.string.empty_library_title),
                                emptyBody = stringResource(R.string.empty_library_body),
                                emptyIcon = Icons.Outlined.MusicOff,
                                onRescan = onRefresh,
                                onClearSearch = onClearSearch,
                                modifier = Modifier.padding(bottom = bottomOverlayPadding)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .graphicsLayer { alpha = listRevealAlpha }
                        .testTag("songs_lazy_column"),
                    contentPadding = PaddingValues(
                        top = PulseSpacing.Sm,
                        bottom = bottomOverlayPadding + PulseSpacing.Lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (headerBanner != null) {
                        item(key = "songs_status_banner", contentType = "songs_status_banner") {
                            headerBanner()
                        }
                    }

                    if (quickAccessRows.isNotEmpty()) {
                        items(
                            count = quickAccessRows.size,
                            key = { rowIdx ->
                                val rowPair = quickAccessRows[rowIdx]
                                "quick_access_${rowPair.joinToString("_") { it.id.toString() }}"
                            },
                            contentType = { "quick_access_row" }
                        ) { rowIdx ->
                            val rowPair = quickAccessRows[rowIdx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = PulseSpacing.ScreenHorizontal,
                                        end = if (showAlphabetIndex) 34.dp else PulseSpacing.ScreenHorizontal,
                                        bottom = PulseSpacing.Sm
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                            ) {
                                QuickAccessCard(
                                    song = rowPair[0],
                                    onClick = { onQuickAccessClick(rowPair[0]) },
                                    modifier = Modifier.weight(1f)
                                )
                                if (rowPair.size > 1) {
                                    QuickAccessCard(
                                        song = rowPair[1],
                                        onClick = { onQuickAccessClick(rowPair[1]) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    item(key = "songs_list_header", contentType = "songs_list_header") {
                        SongsListHeader(
                            title = if (debouncedQuery.isNotBlank()) {
                                stringResource(R.string.playback_source_search)
                            } else {
                                headerTitle
                            },
                            songCount = songs.size,
                            totalDurationFormatted = totalDurationFormatted,
                            onShuffleAll = onShuffleAll,
                            endExtraPadding = if (showAlphabetIndex) 26.dp else 0.dp
                        )
                    }

                    items(
                        items = songs,
                        key = { song -> song.id },
                        contentType = { "song_row" }
                    ) { song ->
                        val isCurrent = currentSongId == song.id
                        SongListItemCard(
                            song = song,
                            isCurrentSong = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            onClick = { onSongClick(song) },
                            onPlayNext = { onPlayNext(song) },
                            onAddToQueue = { onAddToQueue(song) },
                            onSongInfo = { onSongInfo(song) },
                            onShare = { onShare(song) },
                            onAddToPlaylist = if (song.isOnlineTrack) null else ({ onAddToPlaylist(song) }),
                            onDelete = if (song.isOnlineTrack) null else ({ onDeleteSong(song) }),
                            modifier = Modifier.padding(
                                end = if (showAlphabetIndex) 24.dp else 0.dp
                            )
                        )
                    }
                }

                if (showAlphabetIndex) {
                    AlphabetFastScroller(
                        songs = songs,
                        descending = sortOption == SortOption.TITLE_DESC,
                        activeLetter = activeLetter,
                        precomputedIndexMap = alphabetIndexMap,
                        onJumpToIndex = { index ->
                            coroutineScope.launch {
                                listState.scrollToItem(index + headerOffsetItems)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(
                                end = PulseSpacing.Xs,
                                top = PulseSpacing.Sm,
                                bottom = bottomOverlayPadding + PulseSpacing.Md
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun SongsListHeader(
    title: String,
    songCount: Int,
    totalDurationFormatted: String,
    onShuffleAll: () -> Unit,
    endExtraPadding: Dp = 0.dp
) {
    val colors = PulseTheme.colors
    val countLabel = pluralStringResource(R.plurals.song_count, songCount, songCount)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = PulseSpacing.ScreenHorizontal,
                end = PulseSpacing.ScreenHorizontal + endExtraPadding,
                top = PulseSpacing.Sm,
                bottom = PulseSpacing.Sm
            )
            .testTag("songs_list_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$countLabel · $totalDurationFormatted",
                style = PulseTextStyles.TabularDuration,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("song_count_header")
            )
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Box(
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .clip(CircleShape)
                .background(colors.accent)
                .pulsePressClickable(onClick = onShuffleAll)
                .testTag("shuffle_all_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.shuffle_all),
                tint = colors.onAccent,
                modifier = Modifier.size(PulseIconSize.Standard)
            )
        }
    }
}

@Composable
private fun QuickAccessCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val imageRequest = remember(song.albumArtUri) {
        ImageRequest.Builder(context)
            .data(song.albumArtUri)
            .crossfade(false)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .size(160)
            .build()
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(PulseShapes.Small)
            .background(colors.quickCardSurface)
            .pulsePressClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("quick_access_card_${song.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = stringResource(R.string.album_art_desc, song.title),
            placeholder = placeholderPainter,
            error = placeholderPainter,
            fallback = placeholderPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .background(colors.surfaceElevated)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                ),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun buildQuickAccessSongs(
    recentPlays: List<RecentPlayRecord>,
    mostPlayedSongs: List<MostPlayedSongStat>,
    allSongs: List<Song>,
    maxItems: Int = 8
): List<Song> {
    if (recentPlays.isEmpty() && mostPlayedSongs.isEmpty()) return emptyList()
    val libraryById = allSongs.associateBy { it.id }
    val result = ArrayList<Song>(maxItems)
    val seenIds = HashSet<Long>(maxItems)

    for (recent in recentPlays) {
        if (result.size >= maxItems) break
        if (!seenIds.add(recent.songId)) continue
        val resolved = libraryById[recent.songId] ?: Song(
            id = recent.songId,
            title = recent.title,
            artist = recent.artist,
            album = recent.album,
            durationMs = recent.durationMs,
            albumArtUri = recent.albumArtUri,
            contentUri = recent.contentUri
        )
        result.add(resolved)
    }

    for (stat in mostPlayedSongs) {
        if (result.size >= maxItems) break
        if (!seenIds.add(stat.songId)) continue
        val resolved = libraryById[stat.songId] ?: continue
        result.add(resolved)
    }

    return result
}

package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Song
import com.example.domain.model.SortOption
import com.example.ui.components.AlphabetFastScroller
import com.example.ui.components.LibraryEmptyStateView
import com.example.ui.components.SongListItemCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongsTab(
    songs: List<Song>,
    totalCachedSongsCount: Int,
    debouncedQuery: String,
    sortOption: SortOption,
    isRefreshing: Boolean,
    currentSongId: Long?,
    isPlaying: Boolean,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onClearSearch: () -> Unit,
    onSongClick: (Song) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val showAlphabetIndex = sortOption.isTitleSort && songs.isNotEmpty()

    val activeLetter by remember(songs, listState) {
        derivedStateOf {
            val firstSong = songs.getOrNull(listState.firstVisibleItemIndex)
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
            if (songs.isEmpty()) {
                LibraryEmptyStateView(
                    isSearchFiltered = debouncedQuery.isNotBlank() && totalCachedSongsCount > 0,
                    isRefreshing = isRefreshing,
                    emptyTitle = stringResource(R.string.empty_library_title),
                    emptyBody = stringResource(R.string.empty_library_body),
                    emptyIcon = Icons.Default.MusicOff,
                    onRescan = onRefresh,
                    onClearSearch = onClearSearch
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("songs_lazy_column"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = if (showAlphabetIndex) 36.dp else 16.dp,
                        top = 10.dp,
                        bottom = 92.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = songs,
                        key = { song -> song.id }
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
                            onShare = { onShare(song) }
                        )
                    }
                }

                if (showAlphabetIndex) {
                    AlphabetFastScroller(
                        songs = songs,
                        descending = sortOption == SortOption.TITLE_DESC,
                        activeLetter = activeLetter,
                        onJumpToIndex = { index ->
                            coroutineScope.launch {
                                listState.scrollToItem(index)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp, top = 8.dp, bottom = 8.dp)
                    )
                }

                ExtendedFloatingActionButton(
                    onClick = onShuffleAll,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.shuffle_all),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = if (showAlphabetIndex) 40.dp else 16.dp,
                            bottom = 16.dp
                        )
                        .testTag("shuffle_all_fab")
                )
            }
        }
    }
}

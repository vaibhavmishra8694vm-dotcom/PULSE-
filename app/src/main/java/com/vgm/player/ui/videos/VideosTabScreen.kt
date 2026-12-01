package com.vgm.player.ui.videos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.vgm.player.R
import com.vgm.player.domain.model.TrashedVideoItem
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoFolder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosTabScreen(
    uiState: VideosUiState,
    isTrashSupported: Boolean,
    useTrashDeleteLabel: Boolean,
    bottomOverlayPadding: Dp,
    onRequestVideoPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSelectPill: (VideoFilterPill) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenSortDialog: () -> Unit,
    onRefresh: () -> Unit,
    onRefreshWithFeedback: () -> Unit,
    onOpenSettings: () -> Unit,
    onFolderClick: (VideoFolder) -> Unit,
    onHideFolder: (VideoFolder) -> Unit,
    onVideoClick: (Video, List<Video>) -> Unit,
    onEnterSelectionMode: (Long?) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onSelectAll: (List<Video>) -> Unit,
    onExitSelectionMode: () -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onAddSelectedToFavorites: (List<Video>) -> Unit,
    onRemoveFromHistory: (Video) -> Unit,
    onClearWatchHistory: () -> Unit,
    onEnterTrashSelectionMode: (Long?) -> Unit,
    onToggleTrashSelection: (Long) -> Unit,
    onSelectAllTrashed: () -> Unit,
    onExitTrashSelectionMode: () -> Unit,
    onRestoreTrashedItems: (List<TrashedVideoItem>) -> Unit,
    onDeleteTrashedItemsForever: (List<TrashedVideoItem>) -> Unit,
    onPlayNetworkStream: (url: String, title: String) -> Unit,
    onRenameNetworkStream: (url: String, newTitle: String) -> Unit,
    onDeleteNetworkStream: (url: String) -> Unit,
    onClearNetworkStreams: () -> Unit,
    onShowMessage: (String) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit,
    modifier: Modifier = Modifier
) {
    val foldersListState = rememberLazyListState()
    val recentListState = rememberLazyListState()
    val allVideosListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val trashListState = rememberLazyListState()
    val networkListState = rememberLazyListState()
    val searchListState = rememberLazyListState()

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var pendingTrashSelectedDelete by remember { mutableStateOf<List<TrashedVideoItem>>(emptyList()) }

    val activeVideoScope = remember(
        uiState.isSearchActive,
        uiState.selectedPill,
        uiState.searchResults,
        uiState.recentPlayedVideos,
        uiState.recentVideos,
        uiState.favoriteVideos,
        uiState.visibleVideos
    ) {
        when {
            uiState.isSearchActive -> uiState.searchResults
            uiState.selectedPill == VideoFilterPill.RECENT -> {
                val played = uiState.recentPlayedVideos.map { it.video }
                val seenIds = played.mapTo(HashSet(played.size)) { it.id }
                played + uiState.recentVideos.filter { it.id !in seenIds }
            }
            uiState.selectedPill == VideoFilterPill.FAVORITES -> uiState.favoriteVideos
            else -> uiState.visibleVideos
        }
    }

    BackHandler(enabled = uiState.isSelectionMode) { onExitSelectionMode() }
    BackHandler(enabled = uiState.isTrashSelectionMode) { onExitTrashSelectionMode() }
    BackHandler(enabled = !uiState.isSelectionMode && !uiState.isTrashSelectionMode && uiState.isSearchActive) {
        onCloseSearch()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("videos_tab_screen")
    ) {
        VideosTopArea(
            uiState = uiState,
            activeVideoScope = activeVideoScope,
            useTrashDeleteLabel = useTrashDeleteLabel,
            onSelectPill = onSelectPill,
            onOpenSearch = onOpenSearch,
            onCloseSearch = onCloseSearch,
            onSearchQueryChange = onSearchQueryChange,
            onOpenSortDialog = onOpenSortDialog,
            onStartSelectFromMenu = {
                when (uiState.selectedPill) {
                    VideoFilterPill.TRASH -> {
                        if (isTrashSupported && uiState.trashedVideos.isNotEmpty()) {
                            onEnterTrashSelectionMode(null)
                        }
                    }
                    VideoFilterPill.FOLDERS,
                    VideoFilterPill.NETWORK -> {
                        onSelectPill(VideoFilterPill.ALL_VIDEOS)
                        onEnterSelectionMode(null)
                    }
                    else -> onEnterSelectionMode(null)
                }
            },
            onRequestClearHistory = { showClearHistoryDialog = true },
            onRefresh = onRefreshWithFeedback,
            onOpenSettings = onOpenSettings,
            onExitSelectionMode = onExitSelectionMode,
            onSelectAll = { onSelectAll(activeVideoScope) },
            onAddSelectedToFavorites = {
                val selected = activeVideoScope.filter { it.id in uiState.selectedVideoIds }
                if (selected.isNotEmpty()) onAddSelectedToFavorites(selected)
            },
            onShareSelected = {
                val selected = activeVideoScope.filter { it.id in uiState.selectedVideoIds }
                if (selected.isNotEmpty()) onShareVideos(selected)
            },
            onDeleteSelected = {
                val selected = activeVideoScope.filter { it.id in uiState.selectedVideoIds }
                if (selected.isNotEmpty()) onRequestDeleteVideos(selected)
            },
            onExitTrashSelectionMode = onExitTrashSelectionMode,
            onSelectAllTrashed = onSelectAllTrashed,
            onRestoreSelectedTrashed = {
                val selected = uiState.trashedVideos.filter { it.id in uiState.selectedTrashedVideoIds }
                if (selected.isNotEmpty()) onRestoreTrashedItems(selected)
            },
            onDeleteSelectedTrashedForever = {
                val selected = uiState.trashedVideos.filter { it.id in uiState.selectedTrashedVideoIds }
                if (selected.isNotEmpty()) pendingTrashSelectedDelete = selected
            }
        )

        when (uiState.permissionState) {
            VideoPermissionState.RATIONALE -> VideoPermissionRationaleView(
                bottomOverlayPadding = bottomOverlayPadding,
                onRequestPermission = onRequestVideoPermission
            )

            VideoPermissionState.DENIED -> VideoPermissionDeniedView(
                bottomOverlayPadding = bottomOverlayPadding,
                onOpenSettings = onOpenAppSettings,
                onRetryPermission = onRequestVideoPermission
            )

            VideoPermissionState.GRANTED -> {
                if (uiState.isPartialMediaAccess && uiState.selectedPill != VideoFilterPill.NETWORK) {
                    VideoPartialAccessBanner(
                        onSelectMore = onRequestVideoPermission,
                        onOpenSettings = onOpenAppSettings
                    )
                }
                if (!uiState.hasCompletedInitialLoad) {
                    VideoListSkeleton(bottomOverlayPadding = bottomOverlayPadding)
                } else {
                    val pullRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing ||
                            (uiState.selectedPill == VideoFilterPill.TRASH && uiState.isLoadingTrash),
                        onRefresh = onRefresh,
                        state = pullRefreshState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        when {
                            uiState.isSearchActive -> VideoListContent(
                                videos = uiState.searchResults,
                                favoriteVideoIds = uiState.favoriteVideoIds,
                                isSelectionMode = uiState.isSelectionMode,
                                selectedVideoIds = uiState.selectedVideoIds,
                                useTrashDeleteLabel = useTrashDeleteLabel,
                                listState = searchListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                emptyIcon = Icons.Rounded.Search,
                                emptyTitle = stringResource(R.string.videos_no_results_title),
                                emptyBody = stringResource(R.string.videos_no_results_body),
                                onVideoClick = { video -> onVideoClick(video, uiState.searchResults) },
                                onEnterSelectionMode = { onEnterSelectionMode(it) },
                                onToggleVideoSelection = onToggleVideoSelection,
                                onToggleFavorite = onToggleFavorite,
                                onShowVideoInfo = onShowVideoInfo,
                                onShareVideos = onShareVideos,
                                onRequestRenameVideo = onRequestRenameVideo,
                                onRequestDeleteVideos = onRequestDeleteVideos
                            )

                            uiState.selectedPill == VideoFilterPill.FOLDERS -> VideoFoldersContent(
                                folders = uiState.folders,
                                recentCount = uiState.recentVideos.size,
                                showNewBadge = uiState.videoPreferences.showNewBadgeOnFolders,
                                listState = foldersListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onOpenRecent = { onSelectPill(VideoFilterPill.RECENT) },
                                onFolderClick = onFolderClick,
                                onHideFolder = onHideFolder
                            )

                            uiState.selectedPill == VideoFilterPill.RECENT -> VideoRecentTabContent(
                                recentPlayed = uiState.recentPlayedVideos,
                                recentlyAdded = uiState.recentVideos,
                                favoriteVideoIds = uiState.favoriteVideoIds,
                                isSelectionMode = uiState.isSelectionMode,
                                selectedVideoIds = uiState.selectedVideoIds,
                                useTrashDeleteLabel = useTrashDeleteLabel,
                                listState = recentListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onVideoClick = onVideoClick,
                                onEnterSelectionMode = { onEnterSelectionMode(it) },
                                onToggleVideoSelection = onToggleVideoSelection,
                                onToggleFavorite = onToggleFavorite,
                                onRemoveFromHistory = onRemoveFromHistory,
                                onRequestClearHistory = { showClearHistoryDialog = true },
                                onShowVideoInfo = onShowVideoInfo,
                                onShareVideos = onShareVideos,
                                onRequestRenameVideo = onRequestRenameVideo,
                                onRequestDeleteVideos = onRequestDeleteVideos
                            )

                            uiState.selectedPill == VideoFilterPill.ALL_VIDEOS -> VideoListContent(
                                videos = uiState.visibleVideos,
                                favoriteVideoIds = uiState.favoriteVideoIds,
                                isSelectionMode = uiState.isSelectionMode,
                                selectedVideoIds = uiState.selectedVideoIds,
                                useTrashDeleteLabel = useTrashDeleteLabel,
                                listState = allVideosListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                emptyIcon = Icons.Rounded.VideoLibrary,
                                emptyTitle = stringResource(R.string.videos_empty_title),
                                emptyBody = stringResource(R.string.videos_empty_body),
                                onVideoClick = { video -> onVideoClick(video, uiState.visibleVideos) },
                                onEnterSelectionMode = { onEnterSelectionMode(it) },
                                onToggleVideoSelection = onToggleVideoSelection,
                                onToggleFavorite = onToggleFavorite,
                                onShowVideoInfo = onShowVideoInfo,
                                onShareVideos = onShareVideos,
                                onRequestRenameVideo = onRequestRenameVideo,
                                onRequestDeleteVideos = onRequestDeleteVideos
                            )

                            uiState.selectedPill == VideoFilterPill.FAVORITES -> VideoFavoritesTabContent(
                                favoriteVideos = uiState.favoriteVideos,
                                isSelectionMode = uiState.isSelectionMode,
                                selectedVideoIds = uiState.selectedVideoIds,
                                useTrashDeleteLabel = useTrashDeleteLabel,
                                listState = favoritesListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onPlayAll = { list -> list.firstOrNull()?.let { onVideoClick(it, list) } },
                                onShufflePlay = { list ->
                                    val shuffled = list.shuffled()
                                    shuffled.firstOrNull()?.let { onVideoClick(it, shuffled) }
                                },
                                onVideoClick = onVideoClick,
                                onEnterSelectionMode = { onEnterSelectionMode(it) },
                                onToggleVideoSelection = onToggleVideoSelection,
                                onToggleFavorite = onToggleFavorite,
                                onShowVideoInfo = onShowVideoInfo,
                                onShareVideos = onShareVideos,
                                onRequestRenameVideo = onRequestRenameVideo,
                                onRequestDeleteVideos = onRequestDeleteVideos
                            )

                            uiState.selectedPill == VideoFilterPill.TRASH -> VideoTrashTabContent(
                                isTrashSupported = isTrashSupported,
                                trashedVideos = uiState.trashedVideos,
                                hasLoadedTrash = uiState.hasLoadedTrash,
                                isLoadingTrash = uiState.isLoadingTrash,
                                isSelectionMode = uiState.isTrashSelectionMode,
                                selectedIds = uiState.selectedTrashedVideoIds,
                                listState = trashListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onEnterSelectionMode = { onEnterTrashSelectionMode(it) },
                                onToggleSelection = onToggleTrashSelection,
                                onRestoreItems = onRestoreTrashedItems,
                                onDeleteForeverItems = onDeleteTrashedItemsForever
                            )

                            uiState.selectedPill == VideoFilterPill.NETWORK -> VideoNetworkTabContent(
                                recentStreams = uiState.networkStreams,
                                allowInsecureHttpStreams = uiState.videoPreferences.allowInsecureHttpStreams,
                                listState = networkListState,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onPlayStream = onPlayNetworkStream,
                                onRenameStream = onRenameNetworkStream,
                                onDeleteStream = onDeleteNetworkStream,
                                onClearAllStreams = onClearNetworkStreams,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        ClearVideoHistoryConfirmDialog(
            onConfirm = onClearWatchHistory,
            onDismiss = { showClearHistoryDialog = false }
        )
    }

    if (pendingTrashSelectedDelete.isNotEmpty()) {
        TrashDeleteForeverDialog(
            items = pendingTrashSelectedDelete,
            onConfirm = {
                val targets = pendingTrashSelectedDelete
                pendingTrashSelectedDelete = emptyList()
                onDeleteTrashedItemsForever(targets)
            },
            onDismiss = { pendingTrashSelectedDelete = emptyList() }
        )
    }
}

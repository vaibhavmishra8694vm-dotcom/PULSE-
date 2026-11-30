package com.vgm.player.ui.videos

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    // Hoist per-pill LazyListState to preserve scroll position when switching pills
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
                val seenIds = played.map { it.id }.toSet()
                played + uiState.recentVideos.filter { it.id !in seenIds }
            }
            uiState.selectedPill == VideoFilterPill.FAVORITES -> uiState.favoriteVideos
            else -> uiState.visibleVideos
        }
    }

    BackHandler(enabled = uiState.isSelectionMode) {
        onExitSelectionMode()
    }

    BackHandler(enabled = uiState.isTrashSelectionMode) {
        onExitTrashSelectionMode()
    }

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
            VideoPermissionState.RATIONALE -> {
                VideoPermissionRationaleView(
                    bottomOverlayPadding = bottomOverlayPadding,
                    onRequestPermission = onRequestVideoPermission
                )
            }

            VideoPermissionState.DENIED -> {
                VideoPermissionDeniedView(
                    bottomOverlayPadding = bottomOverlayPadding,
                    onOpenSettings = onOpenAppSettings,
                    onRetryPermission = onRequestVideoPermission
                )
            }

            VideoPermissionState.GRANTED -> {
                if (!uiState.hasCompletedInitialLoad) {
                    VideoListSkeleton(bottomOverlayPadding = bottomOverlayPadding)
                } else {
                    val pullRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing || (uiState.selectedPill == VideoFilterPill.TRASH && uiState.isLoadingTrash),
                        onRefresh = onRefresh,
                        state = pullRefreshState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        when {
                            uiState.isSearchActive -> {
                                VideoListContent(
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
                            }

                            uiState.selectedPill == VideoFilterPill.FOLDERS -> {
                                VideoFoldersContent(
                                    folders = uiState.folders,
                                    recentCount = uiState.recentVideos.size,
                                    showNewBadge = uiState.videoPreferences.showNewBadgeOnFolders,
                                    listState = foldersListState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onOpenRecent = { onSelectPill(VideoFilterPill.RECENT) },
                                    onFolderClick = onFolderClick,
                                    onHideFolder = onHideFolder
                                )
                            }

                            uiState.selectedPill == VideoFilterPill.RECENT -> {
                                VideoRecentTabContent(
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
                            }

                            uiState.selectedPill == VideoFilterPill.ALL_VIDEOS -> {
                                VideoListContent(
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
                            }

                            uiState.selectedPill == VideoFilterPill.FAVORITES -> {
                                VideoFavoritesTabContent(
                                    favoriteVideos = uiState.favoriteVideos,
                                    isSelectionMode = uiState.isSelectionMode,
                                    selectedVideoIds = uiState.selectedVideoIds,
                                    useTrashDeleteLabel = useTrashDeleteLabel,
                                    listState = favoritesListState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onPlayAll = { list ->
                                        list.firstOrNull()?.let { first -> onVideoClick(first, list) }
                                    },
                                    onShufflePlay = { list ->
                                        val shuffled = list.shuffled()
                                        shuffled.firstOrNull()?.let { first -> onVideoClick(first, shuffled) }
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
                            }

                            uiState.selectedPill == VideoFilterPill.TRASH -> {
                                VideoTrashTabContent(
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
                            }

                            uiState.selectedPill == VideoFilterPill.NETWORK -> {
                                VideoNetworkTabContent(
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

@Composable
private fun VideosTopArea(
    uiState: VideosUiState,
    activeVideoScope: List<Video>,
    useTrashDeleteLabel: Boolean,
    onSelectPill: (VideoFilterPill) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenSortDialog: () -> Unit,
    onStartSelectFromMenu: () -> Unit,
    onRequestClearHistory: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onAddSelectedToFavorites: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onExitTrashSelectionMode: () -> Unit,
    onSelectAllTrashed: () -> Unit,
    onRestoreSelectedTrashed: () -> Unit,
    onDeleteSelectedTrashedForever: () -> Unit
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isPermissionGranted = uiState.permissionState == VideoPermissionState.GRANTED

    LaunchedEffect(uiState.isSearchActive) {
        if (uiState.isSearchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            when {
                uiState.isTrashSelectionMode -> {
                    val selectedCount = uiState.trashedVideos.count { it.id in uiState.selectedTrashedVideoIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onExitTrashSelectionMode,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("trash_exit_selection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.videos_clear_selection_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = stringResource(R.string.videos_selected_count, selectedCount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        IconButton(
                            onClick = onSelectAllTrashed,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("trash_select_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(R.string.videos_select_all_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = onRestoreSelectedTrashed,
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("trash_restore_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = stringResource(R.string.videos_trash_restore),
                                tint = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }

                        IconButton(
                            onClick = onDeleteSelectedTrashedForever,
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("trash_delete_forever_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = stringResource(R.string.videos_trash_delete_forever),
                                tint = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }
                }

                uiState.isSelectionMode -> {
                    val selectedCount = activeVideoScope.count { it.id in uiState.selectedVideoIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onExitSelectionMode,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_exit_selection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.videos_clear_selection_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = stringResource(R.string.videos_selected_count, selectedCount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        IconButton(
                            onClick = onSelectAll,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_select_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(R.string.videos_select_all_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = onAddSelectedToFavorites,
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_favorite_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.videos_add_favorites_selected_desc),
                                tint = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }

                        IconButton(
                            onClick = onShareSelected,
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_share_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.videos_share_selected_desc),
                                tint = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }

                        IconButton(
                            onClick = onDeleteSelected,
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_delete_selected_button")
                        ) {
                            Icon(
                                imageVector = if (useTrashDeleteLabel) Icons.Rounded.DeleteOutline else Icons.Rounded.Delete,
                                contentDescription = stringResource(
                                    if (useTrashDeleteLabel) R.string.videos_menu_move_to_trash
                                    else R.string.videos_delete_selected_desc
                                ),
                                tint = if (selectedCount > 0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }
                }

                uiState.isSearchActive -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseSearch,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("videos_close_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.search_close_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .testTag("videos_search_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.videos_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("videos_clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = stringResource(R.string.clear_search_desc),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.videos_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                        )

                        if (isPermissionGranted) {
                            if (uiState.selectedPill == VideoFilterPill.RECENT && uiState.recentPlayedVideos.isNotEmpty()) {
                                IconButton(
                                    onClick = onRequestClearHistory,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("videos_clear_history_top_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = stringResource(R.string.videos_recent_clear_history),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onOpenSearch,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("videos_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.search_open_desc),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = onOpenSortDialog,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("videos_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.videos_sort_desc),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("videos_overflow_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.videos_menu_desc),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                if (isPermissionGranted) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.videos_menu_select)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckBox,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onStartSelectFromMenu()
                                        },
                                        modifier = Modifier.testTag("videos_menu_select")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.videos_menu_refresh)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onRefresh()
                                        },
                                        modifier = Modifier.testTag("videos_menu_refresh")
                                    )
                                    if (uiState.selectedPill == VideoFilterPill.RECENT && uiState.recentPlayedVideos.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.videos_recent_clear_history)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteSweep,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                overflowExpanded = false
                                                onRequestClearHistory()
                                            },
                                            modifier = Modifier.testTag("videos_menu_clear_history")
                                        )
                                    }
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.videos_menu_settings)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("videos_menu_settings")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isPermissionGranted && !uiState.isSearchActive && !uiState.isSelectionMode && !uiState.isTrashSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VideoFilterPill.entries.forEach { pill ->
                    val label = when (pill) {
                        VideoFilterPill.FOLDERS -> stringResource(R.string.videos_pill_folders)
                        VideoFilterPill.RECENT -> stringResource(R.string.videos_pill_recent)
                        VideoFilterPill.ALL_VIDEOS -> stringResource(R.string.videos_pill_all)
                        VideoFilterPill.FAVORITES -> stringResource(R.string.videos_pill_favorites)
                        VideoFilterPill.TRASH -> stringResource(R.string.videos_pill_trash)
                        VideoFilterPill.NETWORK -> stringResource(R.string.videos_pill_network)
                    }
                    VideoFilterPillChip(
                        label = label,
                        selected = uiState.selectedPill == pill,
                        onClick = { onSelectPill(pill) },
                        modifier = Modifier.testTag("videos_pill_${pill.tag}")
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isRefreshing && isPermissionGranted,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun VideoFilterPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(durationMillis = 160),
        label = "video_pill_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 160),
        label = "video_pill_text"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(CircleShape)
                .background(backgroundColor)
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VideoFoldersContent(
    folders: List<VideoFolder>,
    recentCount: Int,
    showNewBadge: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onOpenRecent: () -> Unit,
    onFolderClick: (VideoFolder) -> Unit,
    onHideFolder: (VideoFolder) -> Unit
) {
    if (folders.isEmpty()) {
        VideoEmptyStateView(
            icon = Icons.Rounded.VideoLibrary,
            title = stringResource(R.string.videos_empty_title),
            body = stringResource(R.string.videos_empty_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("video_folders_list"),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            item(key = "videos_recent_shortcut", contentType = "recent_row") {
                val recentSubtitle = when (recentCount) {
                    0 -> stringResource(R.string.videos_recent_added_zero)
                    1 -> stringResource(R.string.videos_recent_added_single)
                    else -> stringResource(R.string.videos_recent_added_count, recentCount)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenRecent)
                        .defaultMinSize(minHeight = 68.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("videos_recent_shortcut_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.videos_recent_row_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = recentSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            items(
                items = folders,
                key = { it.key },
                contentType = { "folder_row" }
            ) { folder ->
                VideoFolderRow(
                    folder = folder,
                    showNewBadge = showNewBadge,
                    onClick = { onFolderClick(folder) },
                    onHideFolder = { onHideFolder(folder) }
                )
            }
        }
    }
}

@Composable
private fun VideoFolderRow(
    folder: VideoFolder,
    showNewBadge: Boolean,
    onClick: () -> Unit,
    onHideFolder: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val countText = if (folder.videoCount == 1) {
        stringResource(R.string.videos_count_single)
    } else {
        stringResource(R.string.videos_count_plural, folder.videoCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 68.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("video_folder_row_${folder.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showNewBadge && folder.hasNewVideos) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("video_folder_new_badge_${folder.key}")
                    ) {
                        Text(
                            text = stringResource(R.string.videos_badge_new),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            Text(
                text = countText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("video_folder_options_${folder.key}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.videos_folder_options_desc, folder.name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.videos_menu_hide_folder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onHideFolder()
                    },
                    modifier = Modifier.testTag("video_folder_hide_${folder.key}")
                )
            }
        }
    }
}

@Composable
private fun VideoListContent(
    videos: List<Video>,
    favoriteVideoIds: Set<Long>,
    isSelectionMode: Boolean,
    selectedVideoIds: Set<Long>,
    useTrashDeleteLabel: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyBody: String,
    onVideoClick: (Video) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit
) {
    if (videos.isEmpty()) {
        VideoEmptyStateView(
            icon = emptyIcon,
            title = emptyTitle,
            body = emptyBody,
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("videos_flat_list"),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            items(
                items = videos,
                key = { it.id },
                contentType = { "video_row" }
            ) { video ->
                val isSelected = video.id in selectedVideoIds
                VideoListRow(
                    video = video,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    isFavorite = video.id in favoriteVideoIds,
                    useTrashDeleteLabel = useTrashDeleteLabel,
                    onToggleFavorite = { onToggleFavorite(video) },
                    onClick = {
                        if (isSelectionMode) {
                            onToggleVideoSelection(video.id)
                        } else {
                            onVideoClick(video)
                        }
                    },
                    onLongClick = {
                        if (isSelectionMode) {
                            onToggleVideoSelection(video.id)
                        } else {
                            onEnterSelectionMode(video.id)
                        }
                    },
                    onPlay = { onVideoClick(video) },
                    onInfo = { onShowVideoInfo(video) },
                    onShare = { onShareVideos(listOf(video)) },
                    onRename = { onRequestRenameVideo(video) },
                    onDelete = { onRequestDeleteVideos(listOf(video)) }
                )
            }
        }
    }
}

@Composable
internal fun VideoEmptyStateView(
    icon: ImageVector,
    title: String,
    body: String,
    bottomOverlayPadding: Dp
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 32.dp,
                end = 32.dp,
                top = 24.dp,
                bottom = bottomOverlayPadding + 24.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

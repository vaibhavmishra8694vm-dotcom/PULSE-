package com.pulse.player.ui.library

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.pulse.player.R
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.components.PulseBottomDock
import com.pulse.player.ui.components.PulseBottomTab
import com.pulse.player.ui.player.MiniPlayerBar
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseTheme
import com.pulse.player.ui.videos.VideosUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
internal fun LibraryScreenEffects(
    context: Context,
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    coroutineScope: CoroutineScope,
    drawerState: DrawerState,
    uiState: LibraryUiState,
    videosUiState: VideosUiState,
    playerState: PlayerState,
    selectedBottomTab: PulseBottomTab,
    selectedPill: LibraryFilterPill,
    currentRoute: String?,
    isTopLevelLibrary: Boolean,
    isNowPlayingVisible: Boolean,
    isQueueVisible: Boolean,
    isDrawerOverlayVisible: Boolean,
    isVideoPlayerVisible: Boolean,
    resumeBackgroundVideoNonce: Int,
    onToggleFavoritesFilter: (Boolean) -> Unit,
    onVideosTabOpened: () -> Unit,
    onCloseNowPlayingAndQueue: () -> Unit,
    onPrepareForVideoPlayerResume: () -> Unit,
    onDismissPlaybackError: () -> Unit,
    onClearQueueFeedback: () -> Unit,
    onClearStatusSnackbar: () -> Unit,
    onClearVideoSnackbar: () -> Unit,
    onCloseSearch: () -> Unit,
    onReturnToHomeTab: () -> Unit
) {
    LaunchedEffect(selectedPill) { onToggleFavoritesFilter(selectedPill == LibraryFilterPill.FAVORITES) }
    LaunchedEffect(selectedBottomTab) { if (selectedBottomTab == PulseBottomTab.VIDEOS) onVideosTabOpened() }
    LaunchedEffect(resumeBackgroundVideoNonce) {
        if (resumeBackgroundVideoNonce > 0) {
            onPrepareForVideoPlayerResume()
            if (currentRoute != ROUTE_VIDEO_PLAYER) {
                navController.navigate("video_player/-1") { launchSingleTop = true }
            }
        }
    }
    LaunchedEffect(playerState.currentSong) {
        if (playerState.currentSong == null) {
            onCloseNowPlayingAndQueue()
        }
    }
    LaunchedEffect(playerState.errorMessage) {
        val message = playerState.errorMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
            onDismissPlaybackError()
        }
    }
    LaunchedEffect(uiState.queueFeedback) {
        val feedback = uiState.queueFeedback ?: return@LaunchedEffect
        val message = when (feedback.type) {
            QueueFeedbackType.PLAY_NEXT -> context.getString(R.string.snackbar_playing_next, feedback.songTitle)
            QueueFeedbackType.ADDED_TO_QUEUE -> context.getString(R.string.snackbar_added_to_queue, feedback.songTitle)
        }
        snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        onClearQueueFeedback()
    }
    LaunchedEffect(uiState.statusSnackbarMessage, isNowPlayingVisible, isQueueVisible) {
        val statusMsg = uiState.statusSnackbarMessage ?: return@LaunchedEffect
        if (!isNowPlayingVisible && !isQueueVisible) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message = statusMsg, duration = SnackbarDuration.Short)
            onClearStatusSnackbar()
        }
    }
    LaunchedEffect(videosUiState.snackbarMessage) {
        val videoMsg = videosUiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(message = videoMsg, duration = SnackbarDuration.Short)
        onClearVideoSnackbar()
    }

    BackHandler(enabled = drawerState.isOpen) { coroutineScope.launch { drawerState.close() } }
    BackHandler(
        enabled = isTopLevelLibrary && selectedBottomTab == PulseBottomTab.HOME && uiState.isSearchExpanded &&
            !drawerState.isOpen && !isNowPlayingVisible && !isQueueVisible && !isDrawerOverlayVisible
    ) { onCloseSearch() }
    BackHandler(
        enabled = isTopLevelLibrary && selectedBottomTab != PulseBottomTab.HOME &&
            !drawerState.isOpen && !isNowPlayingVisible && !isQueueVisible && !isDrawerOverlayVisible &&
            !isVideoPlayerVisible && !(selectedBottomTab == PulseBottomTab.VIDEOS &&
                (videosUiState.isSelectionMode || videosUiState.isTrashSelectionMode || videosUiState.isSearchActive))
    ) { onReturnToHomeTab() }
}

@Composable
internal fun LibraryBottomDockHost(
    selectedBottomTab: PulseBottomTab,
    onSelectTab: (PulseBottomTab) -> Unit,
    snackbarHostState: SnackbarHostState,
    playerState: PlayerState,
    likedSongIds: Set<Long>,
    dynamicAlbumArtColors: Boolean,
    playbackPositionMsFlow: StateFlow<Long>?,
    onTogglePlayPause: () -> Unit,
    onToggleFavorite: (Song, (Boolean) -> Unit) -> Unit,
    onNextTrack: () -> Unit,
    onPreviousTrack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier
) {
    PulseBottomDock(
        selectedTab = selectedBottomTab,
        onSelectTab = onSelectTab,
        modifier = modifier,
        snackbarContent = {
            val themeColors = PulseTheme.colors
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = PulseShapes.Medium,
                    containerColor = themeColors.snackbarBackground,
                    contentColor = themeColors.snackbarContent,
                    actionColor = themeColors.accent
                )
            }
        },
        miniPlayerContent = {
            val activeMiniSong = playerState.currentSong
            val isMiniLiked = activeMiniSong != null && activeMiniSong.id in likedSongIds
            MiniPlayerBar(
                playerState = playerState,
                isLiked = isMiniLiked,
                hasBottomNavBelow = true,
                useDynamicColors = dynamicAlbumArtColors,
                playbackPositionMsFlow = playbackPositionMsFlow,
                onTogglePlayPause = onTogglePlayPause,
                onToggleFavorite = { activeMiniSong?.let { onToggleFavorite(it) {} } },
                onNext = onNextTrack,
                onPrevious = onPreviousTrack,
                onClick = { if (playerState.currentSong != null) onOpenNowPlaying() }
            )
        }
    )
}

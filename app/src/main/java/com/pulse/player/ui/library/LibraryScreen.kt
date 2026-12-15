package com.pulse.player.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pulse.player.R
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.NETWORK_STREAM_VIDEO_ID
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.RemovedQueueItem
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.domain.model.createNetworkStreamVideo
import com.pulse.player.domain.repository.SaveApiKeyResult
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.settings.defaultOnlineProviderConfigs
import java.util.Locale
import com.pulse.player.ui.components.LocalGlassBlurIntensity
import com.pulse.player.ui.components.PulseBottomTab
import com.pulse.player.ui.drawer.PulseNavigationDrawerSheet
import com.pulse.player.ui.videos.VideoFilterPill
import com.pulse.player.ui.videos.VideosUiState
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import com.pulse.player.ui.videos.shareVideos
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    playerState: PlayerState,
    onRefresh: () -> Unit,
    onRefreshWithFeedback: () -> Unit = onRefresh,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCommitRecentSearch: (String) -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onSortOptionChange: (SortOption) -> Unit,
    onToggleFavoritesFilter: (Boolean) -> Unit,
    onToggleFavorite: (Song, (Boolean) -> Unit) -> Unit,
    onSongClick: (Song, List<Song>, String?) -> Unit,
    onPlayAll: (List<Song>, String) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onDismissSongInfo: () -> Unit,
    onClearQueueFeedback: () -> Unit,
    onClearStatusSnackbar: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPreviousTrack: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPlayQueueItem: (Long) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Long) -> RemovedQueueItem?,
    onRestoreQueueItem: (RemovedQueueItem) -> Unit,
    onClearQueue: () -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSelectAudioOutputDevice: (Int?) -> Unit,
    onDismissPlaybackError: () -> Unit,
    onUpdateProfile: (String, Int) -> Unit = { _, _ -> },
    onSetGaplessPlayback: (Boolean) -> Unit = {},
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    onSetAutoplaySimilarTracks: (Boolean) -> Unit = {},
    onSetAudioFocusAndHeadset: (Boolean) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSetMinTrackDurationSeconds: (Int) -> Unit = {},
    onLoadDeviceFolders: () -> Unit = {},
    onToggleExcludedFolder: (String) -> Unit = {},
    onClearCacheAndRescan: () -> Unit = {},
    onSetThemeMode: (AppThemeMode) -> Unit = {},
    onSetDynamicSystemColors: (Boolean) -> Unit = {},
    onSetDynamicAlbumArtColors: (Boolean) -> Unit = {},
    onSetKeepScreenOnNowPlaying: (Boolean) -> Unit = {},
    onSetPrivateSession: (Boolean) -> Unit = {},
    onSetEqualizerEnabled: (Boolean) -> Unit = {},
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit = {},
    onSetEqualizerBandLevel: (Int, Int) -> Unit = { _, _ -> },
    onSetBassBoostStrength: (Int) -> Unit = {},
    onClearListeningHistoryAndStats: () -> Unit = {},
    onResetAllSettings: () -> Unit = {},
    onPlayRecentRecord: (RecentPlayRecord) -> Unit = {},
    onPlayStatSong: (MostPlayedSongStat) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Playlist) -> Unit = {},
    onAddSongToPlaylist: (Long, Song) -> Unit = { _, _ -> },
    onCreatePlaylistAndAddSong: (String, Song) -> Unit = { _, _ -> },
    onReorderPlaylistSongs: (Long, List<Long>) -> Unit = { _, _ -> },
    onRemoveSongFromPlaylist: suspend (Long, Song) -> RemovedPlaylistSong? = { _, _ -> null },
    onRestoreSongToPlaylist: (RemovedPlaylistSong) -> Unit = {},
    onPlayPlaylist: (Playlist, Boolean) -> Unit = { _, _ -> },
    onPlayPlaylistSong: (Playlist, Song) -> Unit = { _, _ -> },
    onDeleteSongConfirmed: (Song) -> Unit = {},
    videosUiState: VideosUiState = VideosUiState(),
    isVideoTrashSupported: Boolean = false,
    onVideosTabOpened: () -> Unit = {},
    onRequestVideoPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onSelectVideoPill: (VideoFilterPill) -> Unit = {},
    onOpenVideoSearch: () -> Unit = {},
    onCloseVideoSearch: () -> Unit = {},
    onVideoSearchQueryChange: (String) -> Unit = {},
    onSetVideoSortPreference: (VideoSortPreference) -> Unit = {},
    onRefreshVideos: () -> Unit = {},
    onRefreshVideosWithFeedback: () -> Unit = {},
    onHideVideoFolder: (VideoFolder) -> Unit = {},
    onUnhideVideoFolder: (HiddenFolderItem) -> Unit = {},
    onMarkVideoFolderSeen: (VideoFolder) -> Unit = {},
    onMarkVideoSeen: (Long) -> Unit = {},
    onRecordVideoPlayed: (Long) -> Unit = {},
    onRemoveVideoFromHistory: (Video) -> Unit = {},
    onClearVideoWatchHistory: () -> Unit = {},
    onEnterVideoSelectionMode: (Long?) -> Unit = {},
    onToggleVideoSelection: (Long) -> Unit = {},
    onSelectAllVideos: (List<Video>) -> Unit = {},
    onExitVideoSelectionMode: () -> Unit = {},
    onAddSelectedVideosToFavorites: (List<Video>) -> Unit = {},
    onEnterTrashSelectionMode: (Long?) -> Unit = {},
    onToggleTrashSelection: (Long) -> Unit = {},
    onSelectAllTrashedVideos: () -> Unit = {},
    onExitTrashSelectionMode: () -> Unit = {},
    onRestoreTrashedVideos: (List<TrashedVideoItem>) -> Unit = {},
    onDeleteTrashedVideosForever: (List<TrashedVideoItem>) -> Unit = {},
    onSaveNetworkStream: (url: String, title: String) -> Unit = { _, _ -> },
    onRenameNetworkStream: (url: String, newTitle: String) -> Unit = { _, _ -> },
    onDeleteNetworkStream: (url: String) -> Unit = {},
    onClearNetworkStreams: () -> Unit = {},
    onShowVideoMessage: (String) -> Unit = {},
    onRenameVideoConfirmed: (Video, String) -> Unit = { _, _ -> },
    onDeleteVideosConfirmed: (List<Video>) -> Unit = {},
    onTrashVideosRequested: (List<Video>) -> Unit = {},
    onClearVideoSnackbar: () -> Unit = {},
    onPauseMusicPlayer: () -> Unit = {},
    onSaveVideoWatchProgress: suspend (Long, Long) -> Unit = { _, _ -> },
    onLoadVideoWatchProgress: suspend (Long) -> Long = { 0L },
    onSetVideoDecoderMode: (VideoDecoderMode) -> Unit = {},
    onSetVideoAspectRatioMode: (VideoAspectRatioMode) -> Unit = {},
    onSetVideoOrientationMode: (VideoOrientationMode) -> Unit = {},
    onSetVideoRepeatMode: (VideoRepeatMode) -> Unit = {},
    onSetVideoAutoPlayNext: (Boolean) -> Unit = {},
    onSetVideoNightModeEnabled: (Boolean) -> Unit = {},
    onSetVideoNightModeStrength: (Float) -> Unit = {},
    onSetVideoRememberBrightness: (Boolean) -> Unit = {},
    onSetVideoRememberPlaybackPosition: (Boolean) -> Unit = {},
    onClearAllVideoResumePositions: () -> Unit = {},
    onSetVideoSavedBrightness: (Float) -> Unit = {},
    onSetVideoDoubleTapSeekSeconds: (Int) -> Unit = {},
    onSetVideoLongPressSpeed: (Float) -> Unit = {},
    onSetVideoLongPressRampUp: (Boolean) -> Unit = {},
    onSetVideoBackgroundPlayEnabled: (Boolean) -> Unit = {},
    onSetVideoEnginePreference: (VideoEnginePreference) -> Unit = {},
    onSetVideoSubtitleStyle: (SubtitleStyleSettings) -> Unit = {},
    onSetVideoDeleteDirectlySkipTrash: (Boolean) -> Unit = {},
    onSetVideoShowNewBadgeOnFolders: (Boolean) -> Unit = {},
    onSetVideoAllowInsecureHttpStreams: (Boolean) -> Unit = {},
    onToggleFavoriteVideo: (Long) -> Unit = {},
    onLoadVideoTrackPrefs: suspend (Long) -> VideoTrackPrefs? = { null },
    onSaveVideoTrackPrefs: suspend (VideoTrackPrefs) -> Unit = {},
    resumeBackgroundVideoNonce: Int = 0,
    playbackPositionMsFlow: StateFlow<Long>? = null,
    onlineProviderConfigs: Map<OnlineAudioSource, OnlineProviderConfigState> = defaultOnlineProviderConfigs(),
    isOnline: Boolean = false,
    onSaveOnlineApiKey: suspend (OnlineAudioSource, String) -> SaveApiKeyResult = { _, _ -> SaveApiKeyResult.Saved },
    onClearOnlineApiKey: suspend (OnlineAudioSource) -> Unit = {},
    onTestOnlineProviderConnection: suspend (OnlineAudioSource, String) -> OnlineConnectionTestResult = { source, _ ->
        OnlineConnectionTestResult.Failure("Connection test unavailable for ${source.displayName}")
    },
    onlineCatalogState: OnlineCatalogUiState = OnlineCatalogUiState(isOnline = isOnline),
    onSelectHomePill: (LibraryFilterPill) -> LibraryFilterPill = { it },
    onRefreshOnline: () -> Unit = {},
    onRetryOnline: () -> Unit = {},
    onShuffleOnline: () -> Unit = {},
    onPlayOnlinePlaylist: (OnlinePlaylist) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var isQueueOpen by rememberSaveable { mutableStateOf(false) }
    var activeOverlay by rememberSaveable { mutableStateOf(DrawerOverlayDestination.NONE) }
    var showProfileEditDialog by rememberSaveable { mutableStateOf(false) }
    var selectedBottomTab by rememberSaveable { mutableStateOf(PulseBottomTab.HOME) }
    var selectedPill by rememberSaveable { mutableStateOf(LibraryFilterPill.ALL) }
    var songForPlaylistSheet by remember { mutableStateOf<Song?>(null) }
    var showNewPlaylistDialogForSheet by remember { mutableStateOf(false) }
    var songPendingDelete by remember { mutableStateOf<Song?>(null) }
    var showVideoSortDialog by rememberSaveable { mutableStateOf(false) }
    var videoForInfoDialog by remember { mutableStateOf<Video?>(null) }
    var videoForRenameDialog by remember { mutableStateOf<Video?>(null) }
    var videosPendingDelete by remember { mutableStateOf<List<Video>>(emptyList()) }
    var activeVideoQueue by remember { mutableStateOf<List<Video>>(emptyList()) }
    var recentCollectionVisits by remember { mutableStateOf<List<RecentCollectionVisit>>(emptyList()) }
    val recordCollectionVisit: (RecentCollectionVisit) -> Unit = { visit ->
        recentCollectionVisits = (listOf(visit) + recentCollectionVisits.filterNot { it.id == visit.id }).take(20)
    }

    val openAddToPlaylistSheet: (Song) -> Unit = { song ->
        if (!song.isOnlineTrack) {
            showNewPlaylistDialogForSheet = false
            songForPlaylistSheet = song
        }
    }
    val requestDeleteConfirmation: (Song) -> Unit = { song ->
        if (!song.isOnlineTrack) {
            songPendingDelete = song
        }
    }
    val useTrashDelete = isVideoTrashSupported && !videosUiState.videoPreferences.deleteDirectlySkipTrash
    val handleRequestDeleteVideos: (List<Video>) -> Unit = { targets ->
        if (targets.isNotEmpty()) {
            if (useTrashDelete) onTrashVideosRequested(targets) else videosPendingDelete = targets
        }
    }
    val openVideoPlayer: (Video, List<Video>) -> Unit = { video, queue ->
        onMarkVideoSeen(video.id)
        activeVideoQueue = queue.ifEmpty { listOf(video) }
        navController.navigate("video_player/${video.id}") { launchSingleTop = true }
    }
    val openNetworkStreamPlayer: (String, String) -> Unit = { url, title ->
        onSaveNetworkStream(url, title)
        activeVideoQueue = listOf(createNetworkStreamVideo(url = url, title = title))
        navController.navigate("video_player/$NETWORK_STREAM_VIDEO_ID") { launchSingleTop = true }
    }
    val handleShareVideos: (List<Video>) -> Unit = remember(context, snackbarHostState, coroutineScope) {
        { targets ->
            shareVideos(context = context, videos = targets, onFailure = {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.videos_share_unavailable),
                        duration = SnackbarDuration.Short
                    )
                }
            })
        }
    }
    val shareSong: (Song) -> Unit = remember(context, snackbarHostState, coroutineScope) {
        { song ->
            shareAudioFile(context = context, song = song, onFailure = {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.share_unavailable),
                        duration = SnackbarDuration.Short
                    )
                }
            })
        }
    }

    val allListState = rememberLazyListState()
    val songsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val onlineListState = rememberLazyListState()
    val onlineSongsListState = rememberLazyListState()
    val onlineAlbumsGridState = rememberLazyGridState()
    val onlineArtistsListState = rememberLazyListState()
    val deviceListState = rememberLazyListState()
    val handleSelectPill: (LibraryFilterPill) -> Unit = { clicked ->
        selectedPill = onSelectHomePill(clicked)
    }
    val isOnlineModeActive = selectedBottomTab == PulseBottomTab.HOME &&
        onlineCatalogState.resolveMode(selectedPill) == HomeCatalogMode.ONLINE_CATALOG

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelLibrary = currentRoute == ROUTE_LIBRARY || currentRoute == null

    val activeSongId = playerState.currentSong?.id
    val isCurrentlyPlaying = playerState.isPlaying
    val isNowPlayingVisible = isNowPlayingOpen && playerState.currentSong != null
    val isQueueVisible = isQueueOpen && playerState.currentSong != null
    val isDrawerOverlayVisible = activeOverlay != DrawerOverlayDestination.NONE
    val isVideoPlayerVisible = currentRoute == ROUTE_VIDEO_PLAYER

    LibraryScreenEffects(
        context = context,
        navController = navController,
        snackbarHostState = snackbarHostState,
        coroutineScope = coroutineScope,
        drawerState = drawerState,
        uiState = uiState,
        videosUiState = videosUiState,
        playerState = playerState,
        selectedBottomTab = selectedBottomTab,
        selectedPill = selectedPill,
        currentRoute = currentRoute,
        isTopLevelLibrary = isTopLevelLibrary,
        isNowPlayingVisible = isNowPlayingVisible,
        isQueueVisible = isQueueVisible,
        isDrawerOverlayVisible = isDrawerOverlayVisible,
        isVideoPlayerVisible = isVideoPlayerVisible,
        resumeBackgroundVideoNonce = resumeBackgroundVideoNonce,
        onToggleFavoritesFilter = onToggleFavoritesFilter,
        onVideosTabOpened = onVideosTabOpened,
        onCloseNowPlayingAndQueue = {
            if (isQueueOpen) isQueueOpen = false
            if (isNowPlayingOpen) isNowPlayingOpen = false
        },
        onPrepareForVideoPlayerResume = {
            if (isQueueOpen) isQueueOpen = false
            if (isNowPlayingOpen) isNowPlayingOpen = false
            if (activeOverlay != DrawerOverlayDestination.NONE) {
                activeOverlay = DrawerOverlayDestination.NONE
            }
            if (drawerState.isOpen) {
                coroutineScope.launch { drawerState.close() }
            }
        },
        onDismissPlaybackError = onDismissPlaybackError,
        onClearQueueFeedback = onClearQueueFeedback,
        onClearStatusSnackbar = onClearStatusSnackbar,
        onClearVideoSnackbar = onClearVideoSnackbar,
        onCloseSearch = onCloseSearch,
        onReturnToHomeTab = { selectedBottomTab = PulseBottomTab.HOME }
    )

    val isBottomDockVisible = !isNowPlayingVisible && !isQueueVisible && !isDrawerOverlayVisible && !isVideoPlayerVisible
    val hasMiniPlayer = playerState.currentSong != null
    val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomOverlayPadding = navBarInsetBottom + 58.dp + (if (hasMiniPlayer) 64.dp else 0.dp)

    val quickAccessSongs = remember(uiState.recentPlays, uiState.listeningStats.mostPlayedSongs, uiState.allSongs) {
        buildQuickAccessSongs(uiState.recentPlays, uiState.listeningStats.mostPlayedSongs, uiState.allSongs, 8)
    }
    val allFavoriteSongs = remember(uiState.allSongs, uiState.likedSongIds) {
        uiState.allSongs.filter { it.id in uiState.likedSongIds }
    }
    val filteredFavoriteSongs = remember(uiState.songs, uiState.likedSongIds) {
        uiState.songs.filter { it.id in uiState.likedSongIds }
    }

    CompositionLocalProvider(LocalGlassBlurIntensity provides uiState.settings.blurIntensity) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = isBottomDockVisible,
            drawerContent = {
                PulseNavigationDrawerSheet(
                    settings = uiState.settings,
                    onEditProfile = { showProfileEditDialog = true },
                    onOpenListeningStats = {
                        coroutineScope.launch { drawerState.close(); activeOverlay = DrawerOverlayDestination.STATS }
                    },
                    onOpenRecents = {
                        coroutineScope.launch { drawerState.close(); activeOverlay = DrawerOverlayDestination.RECENTS }
                    },
                    onOpenEqualizer = {
                        coroutineScope.launch { drawerState.close(); activeOverlay = DrawerOverlayDestination.EQUALIZER }
                    },
                    onRescanAudio = {
                        coroutineScope.launch { drawerState.close(); onRefreshWithFeedback() }
                    },
                    onOpenSettings = {
                        coroutineScope.launch { drawerState.close(); activeOverlay = DrawerOverlayDestination.SETTINGS }
                    }
                )
            }
        ) {
            Box(modifier = modifier.fillMaxSize()) {
                AmbientGlassBackground()

                Scaffold(
                    modifier = Modifier.fillMaxSize().testTag("library_screen"),
                    contentWindowInsets = WindowInsets(
                        left = WindowInsets.safeDrawing.getLeft(LocalDensity.current, LocalLayoutDirection.current),
                        right = WindowInsets.safeDrawing.getRight(LocalDensity.current, LocalLayoutDirection.current),
                        top = 0,
                        bottom = 0
                    ),
                    containerColor = Color.Transparent,
                    topBar = {
                        if (isTopLevelLibrary && selectedBottomTab == PulseBottomTab.HOME) {
                            LibraryTopBar(
                                selectedPill = selectedPill,
                                onSelectPill = handleSelectPill,
                                searchQuery = uiState.searchQuery,
                                isSearchExpanded = uiState.isSearchExpanded,
                                sortOption = uiState.sortOption,
                                isRefreshing = uiState.isRefreshing ||
                                    onlineCatalogState.isResolvingStream ||
                                    (isOnlineModeActive && (onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote)),
                                onOpenSearch = onOpenSearch,
                                onCloseSearch = onCloseSearch,
                                onSearchQueryChange = onSearchQueryChange,
                                onSortOptionChange = onSortOptionChange,
                                onOpenDrawer = { coroutineScope.launch { drawerState.open() } }
                            )
                        }
                    }
                ) { innerPadding ->
                    LibraryNavHost(
                        navController = navController,
                        innerPadding = innerPadding,
                        uiState = uiState,
                        videosUiState = videosUiState,
                        selectedBottomTab = selectedBottomTab,
                        selectedPill = selectedPill,
                        onSelectPill = handleSelectPill,
                        activeSongId = activeSongId,
                        isCurrentlyPlaying = isCurrentlyPlaying,
                        bottomOverlayPadding = bottomOverlayPadding,
                        allListState = allListState,
                        songsListState = songsListState,
                        albumsGridState = albumsGridState,
                        artistsListState = artistsListState,
                        favoritesListState = favoritesListState,
                        quickAccessSongs = quickAccessSongs,
                        allFavoriteSongs = allFavoriteSongs,
                        filteredFavoriteSongs = filteredFavoriteSongs,
                        isVideoTrashSupported = isVideoTrashSupported,
                        useTrashDelete = useTrashDelete,
                        activeVideoQueue = activeVideoQueue,
                        onRefresh = onRefresh,
                        onCloseSearch = onCloseSearch,
                        onSearchQueryChange = onSearchQueryChange,
                        onCommitRecentSearch = onCommitRecentSearch,
                        onRemoveRecentSearch = onRemoveRecentSearch,
                        onClearRecentSearches = onClearRecentSearches,
                        onToggleFavoritesFilter = onToggleFavoritesFilter,
                        onSongClick = onSongClick,
                        onPlayAll = onPlayAll,
                        onShuffleAll = onShuffleAll,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onShowSongInfo = onShowSongInfo,
                        onShareSong = shareSong,
                        onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                        onOpenAddToPlaylistSheet = openAddToPlaylistSheet,
                        onRequestDeleteSong = requestDeleteConfirmation,
                        onCreatePlaylist = onCreatePlaylist,
                        onRenamePlaylist = onRenamePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                        onReorderPlaylistSongs = onReorderPlaylistSongs,
                        onRemoveSongFromPlaylist = onRemoveSongFromPlaylist,
                        onRestoreSongToPlaylist = onRestoreSongToPlaylist,
                        onPlayPlaylist = onPlayPlaylist,
                        onPlayPlaylistSong = onPlayPlaylistSong,
                        onRequestVideoPermission = onRequestVideoPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onSelectVideoPill = onSelectVideoPill,
                        onOpenVideoSearch = onOpenVideoSearch,
                        onCloseVideoSearch = onCloseVideoSearch,
                        onVideoSearchQueryChange = onVideoSearchQueryChange,
                        onOpenVideoSortDialog = { showVideoSortDialog = true },
                        onRefreshVideos = onRefreshVideos,
                        onRefreshVideosWithFeedback = onRefreshVideosWithFeedback,
                        onOpenSettingsOverlay = { activeOverlay = DrawerOverlayDestination.SETTINGS },
                        onHideVideoFolder = onHideVideoFolder,
                        onMarkVideoFolderSeen = onMarkVideoFolderSeen,
                        onMarkVideoSeen = onMarkVideoSeen,
                        onRecordVideoPlayed = onRecordVideoPlayed,
                        onOpenVideoPlayer = openVideoPlayer,
                        onOpenNetworkStreamPlayer = openNetworkStreamPlayer,
                        onEnterVideoSelectionMode = onEnterVideoSelectionMode,
                        onToggleVideoSelection = onToggleVideoSelection,
                        onSelectAllVideos = onSelectAllVideos,
                        onExitVideoSelectionMode = onExitVideoSelectionMode,
                        onToggleFavoriteVideo = onToggleFavoriteVideo,
                        onAddSelectedVideosToFavorites = onAddSelectedVideosToFavorites,
                        onRemoveVideoFromHistory = onRemoveVideoFromHistory,
                        onClearVideoWatchHistory = onClearVideoWatchHistory,
                        onEnterTrashSelectionMode = onEnterTrashSelectionMode,
                        onToggleTrashSelection = onToggleTrashSelection,
                        onSelectAllTrashedVideos = onSelectAllTrashedVideos,
                        onExitTrashSelectionMode = onExitTrashSelectionMode,
                        onRestoreTrashedVideos = onRestoreTrashedVideos,
                        onDeleteTrashedVideosForever = onDeleteTrashedVideosForever,
                        onRenameNetworkStream = onRenameNetworkStream,
                        onDeleteNetworkStream = onDeleteNetworkStream,
                        onClearNetworkStreams = onClearNetworkStreams,
                        onShowVideoMessage = onShowVideoMessage,
                        onShowVideoInfo = { videoForInfoDialog = it },
                        onShareVideos = handleShareVideos,
                        onRequestRenameVideo = { videoForRenameDialog = it },
                        onRequestDeleteVideos = handleRequestDeleteVideos,
                        onPauseMusicPlayer = onPauseMusicPlayer,
                        onSaveVideoWatchProgress = onSaveVideoWatchProgress,
                        onLoadVideoWatchProgress = onLoadVideoWatchProgress,
                        onLoadVideoTrackPrefs = onLoadVideoTrackPrefs,
                        onSaveVideoTrackPrefs = onSaveVideoTrackPrefs,
                        onSetVideoDecoderMode = onSetVideoDecoderMode,
                        onSetVideoAspectRatioMode = onSetVideoAspectRatioMode,
                        onSetVideoOrientationMode = onSetVideoOrientationMode,
                        onSetVideoRepeatMode = onSetVideoRepeatMode,
                        onSetVideoNightModeEnabled = onSetVideoNightModeEnabled,
                        onSetVideoNightModeStrength = onSetVideoNightModeStrength,
                        onSetVideoSavedBrightness = onSetVideoSavedBrightness,
                        onSetVideoSubtitleStyle = onSetVideoSubtitleStyle,
                        onSetEqualizerEnabled = onSetEqualizerEnabled,
                        onSelectEqualizerPreset = onSelectEqualizerPreset,
                        onSetEqualizerBandLevel = onSetEqualizerBandLevel,
                        onSetBassBoostStrength = onSetBassBoostStrength,
                        onlineCatalogState = onlineCatalogState,
                        onlineListState = onlineListState,
                        onlineSongsListState = onlineSongsListState,
                        onlineAlbumsGridState = onlineAlbumsGridState,
                        onlineArtistsListState = onlineArtistsListState,
                        deviceListState = deviceListState,
                        onRefreshOnline = onRefreshOnline,
                        onRetryOnline = onRetryOnline,
                        onShuffleOnline = onShuffleOnline,
                        recentCollectionVisits = recentCollectionVisits,
                        onRecordCollectionVisit = recordCollectionVisit,
                        onOpenRecents = { activeOverlay = DrawerOverlayDestination.RECENTS },
                        onPlayOnlinePlaylist = onPlayOnlinePlaylist
                    )
                }

                if (isBottomDockVisible) {
                    LibraryBottomDockHost(
                        selectedBottomTab = selectedBottomTab,
                        onSelectTab = { tab ->
                            if (selectedBottomTab == PulseBottomTab.VIDEOS && tab != PulseBottomTab.VIDEOS) {
                                if (videosUiState.isSelectionMode) onExitVideoSelectionMode()
                                if (videosUiState.isTrashSelectionMode) onExitTrashSelectionMode()
                            }
                            selectedBottomTab = tab
                            if (!isTopLevelLibrary) navController.popBackStack(ROUTE_LIBRARY, inclusive = false)
                        },
                        snackbarHostState = snackbarHostState,
                        playerState = playerState,
                        likedSongIds = uiState.likedSongIds,
                        dynamicAlbumArtColors = uiState.settings.dynamicAlbumArtColors,
                        playbackPositionMsFlow = playbackPositionMsFlow,
                        onTogglePlayPause = onTogglePlayPause,
                        onToggleFavorite = onToggleFavorite,
                        onNextTrack = onNextTrack,
                        onPreviousTrack = onPreviousTrack,
                        onOpenNowPlaying = { isNowPlayingOpen = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                LibraryOverlays(
                    uiState = uiState,
                    videosUiState = videosUiState,
                    playerState = playerState,
                    playbackPositionMsFlow = playbackPositionMsFlow,
                    isNowPlayingVisible = isNowPlayingVisible,
                    isQueueVisible = isQueueVisible,
                    activeOverlay = activeOverlay,
                    isVideoTrashSupported = isVideoTrashSupported,
                    onCloseNowPlaying = { isNowPlayingOpen = false },
                    onOpenQueue = { isQueueOpen = true },
                    onCloseQueue = { isQueueOpen = false },
                    onSelectOverlay = { activeOverlay = it },
                    onOpenProfileEditor = { showProfileEditDialog = true },
                    onTogglePlayPause = onTogglePlayPause,
                    onNextTrack = onNextTrack,
                    onPreviousTrack = onPreviousTrack,
                    onSeekTo = onSeekTo,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeatMode = onCycleRepeatMode,
                    onToggleFavorite = onToggleFavorite,
                    onPlayQueueItem = onPlayQueueItem,
                    onMoveQueueItem = onMoveQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onRestoreQueueItem = onRestoreQueueItem,
                    onClearQueue = onClearQueue,
                    onLastSongExcluded = { removed ->
                        isNowPlayingOpen = false
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = context.getString(R.string.queue_removed_snackbar, removed.song.title),
                                actionLabel = context.getString(R.string.undo_action),
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) onRestoreQueueItem(removed)
                        }
                    },
                    onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                    onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                    onCancelSleepTimer = onCancelSleepTimer,
                    onSelectAudioOutputDevice = onSelectAudioOutputDevice,
                    onShowSongInfo = onShowSongInfo,
                    onShareSong = shareSong,
                    onGoToAlbum = { song ->
                        val albumKey = song.album.trim().ifBlank { "Unknown Album" }.lowercase(Locale.ROOT)
                        isQueueOpen = false
                        isNowPlayingOpen = false
                        navController.navigate("album_detail/${encodeRouteArg(albumKey)}") { launchSingleTop = true }
                    },
                    onGoToArtist = { song ->
                        val artistKey = song.artist.trim().ifBlank { "Unknown Artist" }.lowercase(Locale.ROOT)
                        isQueueOpen = false
                        isNowPlayingOpen = false
                        navController.navigate("artist_detail/${encodeRouteArg(artistKey)}") { launchSingleTop = true }
                    },
                    onAddToPlaylist = openAddToPlaylistSheet,
                    onDeleteSong = requestDeleteConfirmation,
                    onClearStatusSnackbar = onClearStatusSnackbar,
                    onPlayStatSong = onPlayStatSong,
                    onPlayRecentRecord = onPlayRecentRecord,
                    onClearListeningHistoryAndStats = onClearListeningHistoryAndStats,
                    onResetAllSettings = onResetAllSettings,
                    onSetEqualizerEnabled = onSetEqualizerEnabled,
                    onSelectEqualizerPreset = onSelectEqualizerPreset,
                    onSetEqualizerBandLevel = onSetEqualizerBandLevel,
                    onSetBassBoostStrength = onSetBassBoostStrength,
                    onSetGaplessPlayback = onSetGaplessPlayback,
                    onSetCrossfadeSeconds = onSetCrossfadeSeconds,
                    onSetAutoplaySimilarTracks = onSetAutoplaySimilarTracks,
                    onSetAudioFocusAndHeadset = onSetAudioFocusAndHeadset,
                    onSetPlaybackSpeed = onSetPlaybackSpeed,
                    onSetMinTrackDurationSeconds = onSetMinTrackDurationSeconds,
                    onLoadDeviceFolders = onLoadDeviceFolders,
                    onToggleExcludedFolder = onToggleExcludedFolder,
                    onClearCacheAndRescan = onClearCacheAndRescan,
                    onSetThemeMode = onSetThemeMode,
                    onSetDynamicSystemColors = onSetDynamicSystemColors,
                    onSetDynamicAlbumArtColors = onSetDynamicAlbumArtColors,
                    onSetKeepScreenOnNowPlaying = onSetKeepScreenOnNowPlaying,
                    onSetPrivateSession = onSetPrivateSession,
                    onSetVideoAutoPlayNext = onSetVideoAutoPlayNext,
                    onSetVideoDecoderMode = onSetVideoDecoderMode,
                    onSetVideoAspectRatioMode = onSetVideoAspectRatioMode,
                    onSetVideoOrientationMode = onSetVideoOrientationMode,
                    onSetVideoRememberBrightness = onSetVideoRememberBrightness,
                    onSetVideoRememberPlaybackPosition = onSetVideoRememberPlaybackPosition,
                    onClearAllVideoResumePositions = onClearAllVideoResumePositions,
                    onSetVideoDoubleTapSeekSeconds = onSetVideoDoubleTapSeekSeconds,
                    onSetVideoLongPressSpeed = onSetVideoLongPressSpeed,
                    onSetVideoLongPressRampUp = onSetVideoLongPressRampUp,
                    onSetVideoSubtitleStyle = onSetVideoSubtitleStyle,
                    onSetVideoBackgroundPlayEnabled = onSetVideoBackgroundPlayEnabled,
                    onSetVideoEnginePreference = onSetVideoEnginePreference,
                    onSetVideoDeleteDirectlySkipTrash = onSetVideoDeleteDirectlySkipTrash,
                    onSetVideoShowNewBadgeOnFolders = onSetVideoShowNewBadgeOnFolders,
                    onSetVideoAllowInsecureHttpStreams = onSetVideoAllowInsecureHttpStreams,
                    onUnhideVideoFolder = onUnhideVideoFolder,
                    onlineProviderConfigs = onlineProviderConfigs,
                    isOnline = isOnline,
                    onSaveOnlineApiKey = onSaveOnlineApiKey,
                    onClearOnlineApiKey = onClearOnlineApiKey,
                    onTestOnlineProviderConnection = onTestOnlineProviderConnection
                )

                LibraryDialogs(
                    uiState = uiState,
                    videosUiState = videosUiState,
                    showProfileEditDialog = showProfileEditDialog,
                    songForPlaylistSheet = songForPlaylistSheet,
                    showNewPlaylistDialogForSheet = showNewPlaylistDialogForSheet,
                    songPendingDelete = songPendingDelete,
                    showVideoSortDialog = showVideoSortDialog,
                    videoForInfoDialog = videoForInfoDialog,
                    videoForRenameDialog = videoForRenameDialog,
                    videosPendingDelete = videosPendingDelete,
                    onDismissSongInfo = onDismissSongInfo,
                    onUpdateProfile = onUpdateProfile,
                    onDismissProfileEdit = { showProfileEditDialog = false },
                    onAddSongToPlaylist = onAddSongToPlaylist,
                    onCreatePlaylistAndAddSong = onCreatePlaylistAndAddSong,
                    onShowNewPlaylistDialogForSheet = { showNewPlaylistDialogForSheet = it },
                    onDismissPlaylistSheet = { songForPlaylistSheet = null },
                    onDeleteSongConfirmed = onDeleteSongConfirmed,
                    onDismissSongDelete = { songPendingDelete = null },
                    onSetVideoSortPreference = onSetVideoSortPreference,
                    onDismissVideoSortDialog = { showVideoSortDialog = false },
                    onDismissVideoInfoDialog = { videoForInfoDialog = null },
                    onRenameVideoConfirmed = onRenameVideoConfirmed,
                    onDismissVideoRenameDialog = { videoForRenameDialog = null },
                    onDeleteVideosConfirmed = onDeleteVideosConfirmed,
                    onDismissVideosDeleteDialog = { videosPendingDelete = emptyList() }
                )
            }
        }
    }
}

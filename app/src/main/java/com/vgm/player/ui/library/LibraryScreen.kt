package com.vgm.player.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vgm.player.R
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.BlurIntensity
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.MostPlayedSongStat
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.RecentPlayRecord
import com.vgm.player.domain.model.RemovedPlaylistSong
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.domain.model.SortOption
import com.vgm.player.ui.components.AmbientGlassBackground
import com.vgm.player.ui.components.LocalGlassBlurIntensity
import com.vgm.player.ui.components.SongInfoDialog
import com.vgm.player.ui.components.VgmBottomDock
import com.vgm.player.ui.components.VgmBottomTab
import com.vgm.player.ui.drawer.ListeningStatsScreen
import com.vgm.player.ui.drawer.ProfileEditDialog
import com.vgm.player.ui.drawer.RecentsScreen
import com.vgm.player.ui.drawer.VgmNavigationDrawerSheet
import com.vgm.player.ui.equalizer.EqualizerScreen
import com.vgm.player.ui.player.MiniPlayerBar
import com.vgm.player.ui.player.NowPlayingScreen
import com.vgm.player.ui.player.QueueScreen
import com.vgm.player.ui.playlist.AddToPlaylistBottomSheet
import com.vgm.player.ui.playlist.PlaylistDetailScreen
import com.vgm.player.ui.playlist.PlaylistNameDialog
import com.vgm.player.ui.search.SearchScreen
import com.vgm.player.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_ALBUM_DETAIL = "album_detail/{albumKey}"
private const val ROUTE_ARTIST_DETAIL = "artist_detail/{artistKey}"
private const val ROUTE_PLAYLIST_DETAIL = "playlist_detail/{playlistId}"

private fun encodeRouteArg(raw: String): String {
    return Base64.encodeToString(
        raw.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
}

private fun decodeRouteArg(encoded: String): String {
    return runCatching {
        String(
            Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8
        )
    }.getOrDefault(encoded)
}

private enum class DrawerOverlayDestination {
    NONE,
    STATS,
    RECENTS,
    EQUALIZER,
    SETTINGS
}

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
    onLoadLyrics: suspend (Song) -> SongLyrics,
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
    var selectedBottomTab by rememberSaveable { mutableStateOf(VgmBottomTab.HOME) }
    var selectedPill by rememberSaveable { mutableStateOf(LibraryFilterPill.ALL) }
    var songForPlaylistSheet by remember { mutableStateOf<Song?>(null) }
    var showNewPlaylistDialogForSheet by remember { mutableStateOf(false) }
    var songPendingDelete by remember { mutableStateOf<Song?>(null) }
    val openAddToPlaylistSheet: (Song) -> Unit = { song ->
        showNewPlaylistDialogForSheet = false
        songForPlaylistSheet = song
    }
    val requestDeleteConfirmation: (Song) -> Unit = { song ->
        songPendingDelete = song
    }

    // Hoist scroll states per pill so every filter preserves its exact scroll position
    val allListState = rememberLazyListState()
    val songsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelLibrary = currentRoute == ROUTE_LIBRARY || currentRoute == null

    LaunchedEffect(selectedPill) {
        onToggleFavoritesFilter(selectedPill == LibraryFilterPill.FAVORITES)
    }

    LaunchedEffect(playerState.currentSong) {
        if (playerState.currentSong == null) {
            if (isQueueOpen) isQueueOpen = false
            if (isNowPlayingOpen) isNowPlayingOpen = false
        }
    }

    LaunchedEffect(playerState.errorMessage) {
        val message = playerState.errorMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            onDismissPlaybackError()
        }
    }

    LaunchedEffect(uiState.queueFeedback) {
        val feedback = uiState.queueFeedback ?: return@LaunchedEffect
        val message = when (feedback.type) {
            QueueFeedbackType.PLAY_NEXT ->
                context.getString(R.string.snackbar_playing_next, feedback.songTitle)
            QueueFeedbackType.ADDED_TO_QUEUE ->
                context.getString(R.string.snackbar_added_to_queue, feedback.songTitle)
        }
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short
        )
        onClearQueueFeedback()
    }

    val activeSongId = playerState.currentSong?.id
    val isCurrentlyPlaying = playerState.isPlaying
    val isNowPlayingVisible = isNowPlayingOpen && playerState.currentSong != null
    val isQueueVisible = isQueueOpen && playerState.currentSong != null
    val isDrawerOverlayVisible = activeOverlay != DrawerOverlayDestination.NONE

    LaunchedEffect(uiState.statusSnackbarMessage, isNowPlayingVisible, isQueueVisible) {
        val statusMsg = uiState.statusSnackbarMessage ?: return@LaunchedEffect
        if (!isNowPlayingVisible && !isQueueVisible) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = statusMsg,
                duration = SnackbarDuration.Short
            )
            onClearStatusSnackbar()
        }
    }

    val shareSong: (Song) -> Unit = remember(context, snackbarHostState, coroutineScope) {
        { song ->
            shareAudioFile(
                context = context,
                song = song,
                onFailure = {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = context.getString(R.string.share_unavailable),
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            )
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    BackHandler(
        enabled = isTopLevelLibrary &&
            selectedBottomTab == VgmBottomTab.HOME &&
            uiState.isSearchExpanded &&
            !drawerState.isOpen &&
            !isNowPlayingVisible &&
            !isQueueVisible &&
            !isDrawerOverlayVisible
    ) {
        onCloseSearch()
    }

    BackHandler(
        enabled = isTopLevelLibrary &&
            selectedBottomTab != VgmBottomTab.HOME &&
            !drawerState.isOpen &&
            !isNowPlayingVisible &&
            !isQueueVisible &&
            !isDrawerOverlayVisible
    ) {
        selectedBottomTab = VgmBottomTab.HOME
    }

    val isBottomDockVisible = !isNowPlayingVisible && !isQueueVisible && !isDrawerOverlayVisible
    val hasMiniPlayer = playerState.currentSong != null
    val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomOverlayPadding = navBarInsetBottom + 58.dp + (if (hasMiniPlayer) 64.dp else 0.dp)

    val quickAccessSongs = remember(
        uiState.recentPlays,
        uiState.listeningStats.mostPlayedSongs,
        uiState.allSongs
    ) {
        buildQuickAccessSongs(
            recentPlays = uiState.recentPlays,
            mostPlayedSongs = uiState.listeningStats.mostPlayedSongs,
            allSongs = uiState.allSongs,
            maxItems = 8
        )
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
            gesturesEnabled = !isNowPlayingVisible && !isQueueVisible && !isDrawerOverlayVisible,
            drawerContent = {
                VgmNavigationDrawerSheet(
                    settings = uiState.settings,
                    onEditProfile = {
                        showProfileEditDialog = true
                    },
                    onOpenListeningStats = {
                        coroutineScope.launch {
                            drawerState.close()
                            activeOverlay = DrawerOverlayDestination.STATS
                        }
                    },
                    onOpenRecents = {
                        coroutineScope.launch {
                            drawerState.close()
                            activeOverlay = DrawerOverlayDestination.RECENTS
                        }
                    },
                    onOpenEqualizer = {
                        coroutineScope.launch {
                            drawerState.close()
                            activeOverlay = DrawerOverlayDestination.EQUALIZER
                        }
                    },
                    onRescanAudio = {
                        coroutineScope.launch {
                            drawerState.close()
                            onRefreshWithFeedback()
                        }
                    },
                    onOpenSettings = {
                        coroutineScope.launch {
                            drawerState.close()
                            activeOverlay = DrawerOverlayDestination.SETTINGS
                        }
                    }
                )
            }
        ) {
            Box(modifier = modifier.fillMaxSize()) {
                AmbientGlassBackground()

                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("library_screen"),
                    contentWindowInsets = WindowInsets(
                        left = WindowInsets.safeDrawing.getLeft(
                            LocalDensity.current,
                            LocalLayoutDirection.current
                        ),
                        right = WindowInsets.safeDrawing.getRight(
                            LocalDensity.current,
                            LocalLayoutDirection.current
                        ),
                        top = 0,
                        bottom = 0
                    ),
                    containerColor = Color.Transparent,
                    topBar = {
                        if (isTopLevelLibrary && selectedBottomTab == VgmBottomTab.HOME) {
                            LibraryTopBar(
                                selectedPill = selectedPill,
                                onSelectPill = { pill ->
                                    selectedPill = pill
                                },
                                searchQuery = uiState.searchQuery,
                                isSearchExpanded = uiState.isSearchExpanded,
                                sortOption = uiState.sortOption,
                                isRefreshing = uiState.isRefreshing,
                                onOpenSearch = onOpenSearch,
                                onCloseSearch = onCloseSearch,
                                onSearchQueryChange = onSearchQueryChange,
                                onSortOptionChange = onSortOptionChange,
                                onOpenDrawer = {
                                    coroutineScope.launch { drawerState.open() }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_LIBRARY,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding())
                    ) {
                        composable(ROUTE_LIBRARY) {
                            when (selectedBottomTab) {
                                VgmBottomTab.HOME -> when (selectedPill) {
                                LibraryFilterPill.ALL -> {
                                    SongsTab(
                                        songs = uiState.songs,
                                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                                        likedCount = uiState.likedCount,
                                        debouncedQuery = uiState.debouncedQuery,
                                        sortOption = uiState.sortOption,
                                        isRefreshing = uiState.isRefreshing,
                                        hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                        showQuickAccessGrid = true,
                                        quickAccessSongs = quickAccessSongs,
                                        showAlphabetScroller = false,
                                        isFavoritesView = false,
                                        headerTitle = stringResource(R.string.filter_all_songs),
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        listState = allListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefresh,
                                        onClearSearch = onCloseSearch,
                                        onSongClick = { song -> onSongClick(song, uiState.songs, null) },
                                        onQuickAccessClick = { song ->
                                            val queue = uiState.allSongs.ifEmpty { listOf(song) }
                                            onSongClick(song, queue, PlayerState.DEFAULT_PLAYBACK_SOURCE)
                                        },
                                        onShuffleAll = onShuffleAll,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSongInfo = onShowSongInfo,
                                        onShare = shareSong,
                                        onAddToPlaylist = openAddToPlaylistSheet,
                                        onDeleteSong = requestDeleteConfirmation
                                    )
                                }

                                LibraryFilterPill.SONGS -> {
                                    SongsTab(
                                        songs = uiState.songs,
                                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                                        likedCount = uiState.likedCount,
                                        debouncedQuery = uiState.debouncedQuery,
                                        sortOption = uiState.sortOption,
                                        isRefreshing = uiState.isRefreshing,
                                        hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                        showQuickAccessGrid = false,
                                        showAlphabetScroller = true,
                                        isFavoritesView = false,
                                        headerTitle = stringResource(R.string.tab_songs),
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        listState = songsListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefresh,
                                        onClearSearch = onCloseSearch,
                                        onSongClick = { song -> onSongClick(song, uiState.songs, null) },
                                        onShuffleAll = onShuffleAll,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSongInfo = onShowSongInfo,
                                        onShare = shareSong,
                                        onAddToPlaylist = openAddToPlaylistSheet,
                                        onDeleteSong = requestDeleteConfirmation
                                    )
                                }

                                LibraryFilterPill.ALBUMS -> {
                                    AlbumsTab(
                                        albums = uiState.albums,
                                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                                        debouncedQuery = uiState.debouncedQuery,
                                        isRefreshing = uiState.isRefreshing,
                                        hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                        gridState = albumsGridState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefresh,
                                        onClearSearch = onCloseSearch,
                                        onAlbumClick = { album ->
                                            navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                                        }
                                    )
                                }

                                LibraryFilterPill.ARTISTS -> {
                                    ArtistsTab(
                                        artists = uiState.artists,
                                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                                        debouncedQuery = uiState.debouncedQuery,
                                        isRefreshing = uiState.isRefreshing,
                                        hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                        listState = artistsListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefresh,
                                        onClearSearch = onCloseSearch,
                                        onArtistClick = { artist ->
                                            navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                                        }
                                    )
                                }

                                LibraryFilterPill.FAVORITES -> {
                                    SongsTab(
                                        songs = filteredFavoriteSongs,
                                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                                        likedCount = uiState.likedCount,
                                        debouncedQuery = uiState.debouncedQuery,
                                        sortOption = uiState.sortOption,
                                        isRefreshing = uiState.isRefreshing,
                                        hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                        showQuickAccessGrid = false,
                                        showAlphabetScroller = false,
                                        isFavoritesView = true,
                                        headerTitle = stringResource(R.string.filter_favorites_label),
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        listState = favoritesListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefresh,
                                        onClearSearch = onCloseSearch,
                                        onSwitchToAllSongs = {
                                            selectedPill = LibraryFilterPill.ALL
                                            onToggleFavoritesFilter(false)
                                        },
                                        onSongClick = { song ->
                                            onSongClick(song, filteredFavoriteSongs, "Favorites")
                                        },
                                        onShuffleAll = onShuffleAll,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSongInfo = onShowSongInfo,
                                        onShare = shareSong,
                                        onAddToPlaylist = openAddToPlaylistSheet,
                                        onDeleteSong = requestDeleteConfirmation
                                    )
                                }
                            }

                                VgmBottomTab.SEARCH -> {
                                    SearchScreen(
                                        searchQuery = uiState.searchQuery,
                                        debouncedQuery = uiState.debouncedQuery,
                                        recentSearches = uiState.recentSearches,
                                        songs = uiState.searchSongs,
                                        albums = uiState.albums,
                                        artists = uiState.artists,
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onSearchQueryChange = onSearchQueryChange,
                                        onCommitRecentSearch = onCommitRecentSearch,
                                        onRemoveRecentSearch = onRemoveRecentSearch,
                                        onClearRecentSearches = onClearRecentSearches,
                                        onSongClick = { song ->
                                            val queue = uiState.searchSongs.ifEmpty { listOf(song) }
                                            onSongClick(song, queue, "Search Results")
                                        },
                                        onAlbumClick = { album ->
                                            navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                                        },
                                        onArtistClick = { artist ->
                                            navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                                        },
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSongInfo = onShowSongInfo,
                                        onShare = shareSong,
                                        onOpenDrawer = {
                                            coroutineScope.launch { drawerState.open() }
                                        },
                                        onAddToPlaylist = openAddToPlaylistSheet,
                                        onDeleteSong = requestDeleteConfirmation
                                    )
                                }

                                VgmBottomTab.LIBRARY -> {
                                    YourLibraryScreen(
                                        albums = uiState.allAlbums,
                                        artists = uiState.allArtists,
                                        favoriteSongs = allFavoriteSongs,
                                        playlists = uiState.playlists,
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onOpenDrawer = {
                                            coroutineScope.launch { drawerState.open() }
                                        },
                                        onPlaylistClick = { playlist ->
                                            navController.navigate("playlist_detail/${playlist.id}")
                                        },
                                        onCreatePlaylist = onCreatePlaylist,
                                        onRenamePlaylist = onRenamePlaylist,
                                        onDeletePlaylist = onDeletePlaylist,
                                        onAlbumClick = { album ->
                                            navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                                        },
                                        onArtistClick = { artist ->
                                            navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                                        },
                                        onPlayFavoritesAll = { favs ->
                                            onPlayAll(favs, "Favorites")
                                        },
                                        onFavoriteSongClick = { song, favs ->
                                            onSongClick(song, favs, "Favorites")
                                        },
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onAddToPlaylist = openAddToPlaylistSheet,
                                        onSongInfo = onShowSongInfo,
                                        onShare = shareSong,
                                        onDeleteSong = requestDeleteConfirmation
                                    )
                                }
                            }
                        }

                        composable(
                            route = ROUTE_ALBUM_DETAIL,
                            arguments = listOf(navArgument("albumKey") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val encodedKey = backStackEntry.arguments?.getString("albumKey").orEmpty()
                            val albumKey = decodeRouteArg(encodedKey)
                            val album = uiState.findAlbumByKey(albumKey)
                            val albumSource = album?.name ?: PlayerState.DEFAULT_PLAYBACK_SOURCE
                            AlbumDetailScreen(
                                album = album,
                                currentSongId = activeSongId,
                                isPlaying = isCurrentlyPlaying,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { songs -> onPlayAll(songs, albumSource) },
                                onSongClick = { song, queue -> onSongClick(song, queue, albumSource) },
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onSongInfo = onShowSongInfo,
                                onShare = shareSong,
                                onAddToPlaylist = openAddToPlaylistSheet,
                                onDeleteSong = requestDeleteConfirmation
                            )
                        }

                        composable(
                            route = ROUTE_ARTIST_DETAIL,
                            arguments = listOf(navArgument("artistKey") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val encodedKey = backStackEntry.arguments?.getString("artistKey").orEmpty()
                            val artistKey = decodeRouteArg(encodedKey)
                            val artist = uiState.findArtistByKey(artistKey)
                            val artistSource = artist?.name ?: PlayerState.DEFAULT_PLAYBACK_SOURCE
                            ArtistDetailScreen(
                                artist = artist,
                                currentSongId = activeSongId,
                                isPlaying = isCurrentlyPlaying,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { songs -> onPlayAll(songs, artistSource) },
                                onSongClick = { song, queue -> onSongClick(song, queue, artistSource) },
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onSongInfo = onShowSongInfo,
                                onShare = shareSong,
                                onAddToPlaylist = openAddToPlaylistSheet,
                                onDeleteSong = requestDeleteConfirmation
                            )
                        }

                        composable(
                            route = ROUTE_PLAYLIST_DETAIL,
                            arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: -1L
                            val playlist = uiState.findPlaylistById(playlistId)
                            PlaylistDetailScreen(
                                playlist = playlist,
                                currentSongId = activeSongId,
                                isPlaying = isCurrentlyPlaying,
                                bottomOverlayPadding = bottomOverlayPadding,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { pl -> onPlayPlaylist(pl, false) },
                                onShufflePlay = { pl -> onPlayPlaylist(pl, true) },
                                onSongClick = { pl, song -> onPlayPlaylistSong(pl, song) },
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = openAddToPlaylistSheet,
                                onSongInfo = onShowSongInfo,
                                onShare = shareSong,
                                onRenamePlaylist = onRenamePlaylist,
                                onDeletePlaylist = onDeletePlaylist,
                                onReorderSongs = onReorderPlaylistSongs,
                                onRemoveSong = onRemoveSongFromPlaylist,
                                onRestoreSong = onRestoreSongToPlaylist,
                                onDeleteSong = requestDeleteConfirmation
                            )
                        }
                    }
                }

                // Flush Bottom Dock (Mini-Player directly above pure black Bottom Navigation Bar)
                if (isBottomDockVisible) {
                    VgmBottomDock(
                        selectedTab = selectedBottomTab,
                        onSelectTab = { tab ->
                            selectedBottomTab = tab
                            if (!isTopLevelLibrary) {
                                navController.popBackStack(ROUTE_LIBRARY, inclusive = false)
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                        snackbarContent = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            ) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    actionColor = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        miniPlayerContent = {
                            val activeMiniSong = playerState.currentSong
                            val isMiniLiked = activeMiniSong != null && activeMiniSong.id in uiState.likedSongIds
                            MiniPlayerBar(
                                playerState = playerState,
                                isLiked = isMiniLiked,
                                hasBottomNavBelow = true,
                                onTogglePlayPause = onTogglePlayPause,
                                onToggleFavorite = {
                                    activeMiniSong?.let { song ->
                                        onToggleFavorite(song) {}
                                    }
                                },
                                onNext = onNextTrack,
                                onPrevious = onPreviousTrack,
                                onClick = {
                                    if (playerState.currentSong != null) {
                                        isNowPlayingOpen = true
                                    }
                                }
                            )
                        }
                    )
                }

                AnimatedVisibility(
                    visible = isNowPlayingVisible,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 320),
                        initialOffsetY = { it }
                    ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 280),
                        targetOffsetY = { it }
                    ) + fadeOut(animationSpec = tween(durationMillis = 200))
                ) {
                    NowPlayingScreen(
                        playerState = playerState,
                        likedSongIds = uiState.likedSongIds,
                        onClose = { isNowPlayingOpen = false },
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNextTrack,
                        onPrevious = onPreviousTrack,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeatMode = onCycleRepeatMode,
                        onToggleFavorite = onToggleFavorite,
                        onExcludeCurrentTrack = onRemoveQueueItem,
                        onRestoreQueueItem = onRestoreQueueItem,
                        onLastSongExcluded = { removed ->
                            isNowPlayingOpen = false
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = context.getString(R.string.queue_removed_snackbar, removed.song.title),
                                    actionLabel = context.getString(R.string.undo_action),
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    onRestoreQueueItem(removed)
                                }
                            }
                        },
                        onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                        onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                        onCancelSleepTimer = onCancelSleepTimer,
                        onSelectAudioOutputDevice = onSelectAudioOutputDevice,
                        onLoadLyrics = onLoadLyrics,
                        onOpenQueue = { isQueueOpen = true },
                        onShowSongInfo = onShowSongInfo,
                        onShare = shareSong,
                        onGoToAlbum = { song ->
                            val albumKey = song.album.trim().ifBlank { "Unknown Album" }.lowercase()
                            isQueueOpen = false
                            isNowPlayingOpen = false
                            navController.navigate("album_detail/${encodeRouteArg(albumKey)}") {
                                launchSingleTop = true
                            }
                        },
                        onGoToArtist = { song ->
                            val artistKey = song.artist.trim().ifBlank { "Unknown Artist" }.lowercase()
                            isQueueOpen = false
                            isNowPlayingOpen = false
                            navController.navigate("artist_detail/${encodeRouteArg(artistKey)}") {
                                launchSingleTop = true
                            }
                        },
                        onAddToPlaylist = openAddToPlaylistSheet,
                        onDeleteSong = requestDeleteConfirmation,
                        externalSnackbarMessage = if (isNowPlayingVisible && !isQueueVisible) {
                            uiState.statusSnackbarMessage
                        } else {
                            null
                        },
                        onConsumeExternalSnackbar = onClearStatusSnackbar,
                        dynamicAlbumArtColors = uiState.settings.dynamicAlbumArtColors,
                        keepScreenOn = uiState.settings.keepScreenOnNowPlaying
                    )
                }

                AnimatedVisibility(
                    visible = isQueueVisible,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 300),
                        initialOffsetY = { it }
                    ) + fadeIn(animationSpec = tween(durationMillis = 200)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 260),
                        targetOffsetY = { it }
                    ) + fadeOut(animationSpec = tween(durationMillis = 180))
                ) {
                    QueueScreen(
                        playerState = playerState,
                        onClose = { isQueueOpen = false },
                        onPlayQueueItem = onPlayQueueItem,
                        onMoveQueueItem = onMoveQueueItem,
                        onRemoveQueueItem = onRemoveQueueItem,
                        onRestoreQueueItem = onRestoreQueueItem,
                        onClearQueue = onClearQueue,
                        onAddToPlaylist = openAddToPlaylistSheet,
                        onShowSongInfo = onShowSongInfo,
                        onShare = shareSong,
                        onDeleteSong = requestDeleteConfirmation,
                        externalSnackbarMessage = if (isQueueVisible) uiState.statusSnackbarMessage else null,
                        onConsumeExternalSnackbar = onClearStatusSnackbar
                    )
                }

                AnimatedVisibility(
                    visible = activeOverlay == DrawerOverlayDestination.STATS,
                    enter = slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
                ) {
                    ListeningStatsScreen(
                        stats = uiState.listeningStats,
                        isPrivateSession = uiState.settings.privateSession,
                        onBack = { activeOverlay = DrawerOverlayDestination.NONE },
                        onPlayMostPlayedSong = { stat ->
                            onPlayStatSong(stat)
                            activeOverlay = DrawerOverlayDestination.NONE
                        }
                    )
                }

                AnimatedVisibility(
                    visible = activeOverlay == DrawerOverlayDestination.RECENTS,
                    enter = slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
                ) {
                    RecentsScreen(
                        recentPlays = uiState.recentPlays,
                        onBack = { activeOverlay = DrawerOverlayDestination.NONE },
                        onPlayRecent = { record ->
                            onPlayRecentRecord(record)
                            activeOverlay = DrawerOverlayDestination.NONE
                        },
                        onClearHistory = onClearListeningHistoryAndStats
                    )
                }

                AnimatedVisibility(
                    visible = activeOverlay == DrawerOverlayDestination.EQUALIZER,
                    enter = slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
                ) {
                    EqualizerScreen(
                        settings = uiState.settings,
                        onBack = { activeOverlay = DrawerOverlayDestination.NONE },
                        onSetEnabled = onSetEqualizerEnabled,
                        onSelectPreset = onSelectEqualizerPreset,
                        onSetBandLevel = onSetEqualizerBandLevel,
                        onSetBassBoost = onSetBassBoostStrength
                    )
                }

                AnimatedVisibility(
                    visible = activeOverlay == DrawerOverlayDestination.SETTINGS,
                    enter = slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
                ) {
                    SettingsScreen(
                        settings = uiState.settings,
                        deviceFolders = uiState.deviceFolders,
                        isLoadingFolders = uiState.isLoadingFolders,
                        onBack = { activeOverlay = DrawerOverlayDestination.NONE },
                        onOpenProfileEditor = { showProfileEditDialog = true },
                        onSetGaplessPlayback = onSetGaplessPlayback,
                        onSetCrossfadeSeconds = onSetCrossfadeSeconds,
                        onSetAutoplaySimilarTracks = onSetAutoplaySimilarTracks,
                        onSetAudioFocusAndHeadset = onSetAudioFocusAndHeadset,
                        onOpenEqualizer = { activeOverlay = DrawerOverlayDestination.EQUALIZER },
                        onSetPlaybackSpeed = onSetPlaybackSpeed,
                        onSetMinTrackDurationSeconds = onSetMinTrackDurationSeconds,
                        onLoadDeviceFolders = onLoadDeviceFolders,
                        onToggleExcludedFolder = onToggleExcludedFolder,
                        onClearCacheAndRescan = {
                            onClearCacheAndRescan()
                            activeOverlay = DrawerOverlayDestination.NONE
                        },
                        onSetThemeMode = onSetThemeMode,
                        onSetDynamicSystemColors = onSetDynamicSystemColors,
                        onSetDynamicAlbumArtColors = onSetDynamicAlbumArtColors,
                        onSetKeepScreenOnNowPlaying = onSetKeepScreenOnNowPlaying,
                        onSetPrivateSession = onSetPrivateSession,
                        onClearListeningHistoryAndStats = onClearListeningHistoryAndStats
                    )
                }

                uiState.songForInfoDialog?.let { infoSong ->
                    SongInfoDialog(
                        song = infoSong,
                        onDismiss = onDismissSongInfo
                    )
                }

                if (showProfileEditDialog) {
                    ProfileEditDialog(
                        currentName = uiState.settings.displayName,
                        currentAccentIndex = uiState.settings.avatarAccentIndex,
                        onSave = onUpdateProfile,
                        onDismiss = { showProfileEditDialog = false }
                    )
                }

                songForPlaylistSheet?.let { targetSong ->
                    if (!showNewPlaylistDialogForSheet) {
                        AddToPlaylistBottomSheet(
                            song = targetSong,
                            playlists = uiState.playlists,
                            onSelectPlaylist = { playlist ->
                                songForPlaylistSheet = null
                                onAddSongToPlaylist(playlist.id, targetSong)
                            },
                            onNewPlaylistClick = {
                                showNewPlaylistDialogForSheet = true
                            },
                            onDismiss = {
                                songForPlaylistSheet = null
                            }
                        )
                    } else {
                        PlaylistNameDialog(
                            title = stringResource(R.string.playlist_create_title),
                            confirmLabel = stringResource(R.string.create_button),
                            onConfirm = { trimmed ->
                                showNewPlaylistDialogForSheet = false
                                songForPlaylistSheet = null
                                onCreatePlaylistAndAddSong(trimmed, targetSong)
                            },
                            onDismiss = {
                                showNewPlaylistDialogForSheet = false
                            }
                        )
                    }
                }

                songPendingDelete?.let { targetSong ->
                    AlertDialog(
                        onDismissRequest = { songPendingDelete = null },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        title = {
                            Text(
                                text = stringResource(R.string.delete_song_dialog_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.delete_song_dialog_body, targetSong.title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    songPendingDelete = null
                                    onDeleteSongConfirmed(targetSong)
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.testTag("delete_song_confirm_button")
                            ) {
                                Text(stringResource(R.string.delete_button))
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { songPendingDelete = null },
                                modifier = Modifier.testTag("delete_song_cancel_button")
                            ) {
                                Text(stringResource(R.string.cancel_button))
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun shareAudioFile(
    context: Context,
    song: Song,
    onFailure: () -> Unit
) {
    runCatching {
        val shareUri = Uri.parse(song.contentUri)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = song.mimeType ?: "audio/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_song_title, song.title)
        )
        context.startActivity(chooser)
    }.onFailure {
        onFailure()
    }
}

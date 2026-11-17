package com.example.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.domain.model.AppThemeMode
import com.example.domain.model.BlurIntensity
import com.example.domain.model.EqualizerPresetOption
import com.example.domain.model.MostPlayedSongStat
import com.example.domain.model.PlayerState
import com.example.domain.model.RecentPlayRecord
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.Song
import com.example.domain.model.SongLyrics
import com.example.domain.model.SortOption
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalGlassBlurIntensity
import com.example.ui.components.SongInfoDialog
import com.example.ui.drawer.ListeningStatsScreen
import com.example.ui.drawer.ProfileEditDialog
import com.example.ui.drawer.RecentsScreen
import com.example.ui.drawer.VgmNavigationDrawerSheet
import com.example.ui.equalizer.EqualizerScreen
import com.example.ui.player.MiniPlayerBar
import com.example.ui.player.NowPlayingScreen
import com.example.ui.player.QueueScreen
import com.example.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private const val ROUTE_SONGS = "songs"
private const val ROUTE_ALBUMS = "albums"
private const val ROUTE_ARTISTS = "artists"
private const val ROUTE_ALBUM_DETAIL = "album_detail/{albumKey}"
private const val ROUTE_ARTIST_DETAIL = "artist_detail/{artistKey}"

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
    onSetBlurIntensity: (BlurIntensity) -> Unit = {},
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

    // Hoist scroll states for all 3 tabs so scroll positions persist cleanly across tab switches
    val songsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsListState = rememberLazyListState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    val currentTab = when (currentRoute) {
        ROUTE_ALBUMS -> LibraryTab.ALBUMS
        ROUTE_ARTISTS -> LibraryTab.ARTISTS
        else -> LibraryTab.SONGS
    }
    val isTopLevelTab = currentRoute == ROUTE_SONGS ||
        currentRoute == ROUTE_ALBUMS ||
        currentRoute == ROUTE_ARTISTS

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

    LaunchedEffect(uiState.statusSnackbarMessage) {
        val statusMsg = uiState.statusSnackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = statusMsg,
            duration = SnackbarDuration.Short
        )
        onClearStatusSnackbar()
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

    // Extract primitives from playerState so list tabs don't recompose on every 500ms position tick
    val activeSongId = playerState.currentSong?.id
    val isCurrentlyPlaying = playerState.isPlaying
    val isNowPlayingVisible = isNowPlayingOpen && playerState.currentSong != null
    val isQueueVisible = isQueueOpen && playerState.currentSong != null
    val isDrawerOverlayVisible = activeOverlay != DrawerOverlayDestination.NONE

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    val hasMiniPlayer = playerState.currentSong != null
    val hasBottomNav = isTopLevelTab && !isNowPlayingVisible
    val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomOverlayPadding = navBarInsetBottom +
        (if (hasMiniPlayer) 82.dp else 0.dp) +
        (if (hasBottomNav) 80.dp else 0.dp)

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
                // Layered ambient obsidian canvas with soft teal & violet glows
                AmbientGlassBackground()

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("library_screen"),
            contentWindowInsets = WindowInsets(
                left = WindowInsets.safeDrawing.getLeft(
                    androidx.compose.ui.platform.LocalDensity.current,
                    androidx.compose.ui.platform.LocalLayoutDirection.current
                ),
                right = WindowInsets.safeDrawing.getRight(
                    androidx.compose.ui.platform.LocalDensity.current,
                    androidx.compose.ui.platform.LocalLayoutDirection.current
                ),
                top = 0,
                bottom = 0
            ),
            containerColor = Color.Transparent,
            topBar = {
                if (isTopLevelTab) {
                    val itemCount = when (currentTab) {
                        LibraryTab.SONGS -> uiState.songs.size
                        LibraryTab.ALBUMS -> uiState.albums.size
                        LibraryTab.ARTISTS -> uiState.artists.size
                    }
                    LibraryTopBar(
                        currentTab = currentTab,
                        itemCount = itemCount,
                        totalDurationFormatted = uiState.totalDurationFormatted,
                        searchQuery = uiState.searchQuery,
                        isSearchExpanded = uiState.isSearchExpanded,
                        sortOption = uiState.sortOption,
                        isRefreshing = uiState.isRefreshing,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onSearchQueryChange = onSearchQueryChange,
                        onSortOptionChange = onSortOptionChange,
                        onRefresh = onRefreshWithFeedback,
                        onOpenDrawer = {
                            coroutineScope.launch { drawerState.open() }
                        }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_SONGS,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                composable(ROUTE_SONGS) {
                    SongsTab(
                        songs = uiState.songs,
                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                        likedCount = uiState.likedCount,
                        showFavoritesOnly = uiState.showFavoritesOnly,
                        debouncedQuery = uiState.debouncedQuery,
                        sortOption = uiState.sortOption,
                        isRefreshing = uiState.isRefreshing,
                        currentSongId = activeSongId,
                        isPlaying = isCurrentlyPlaying,
                        listState = songsListState,
                        bottomOverlayPadding = bottomOverlayPadding,
                        onToggleFavoritesFilter = onToggleFavoritesFilter,
                        onRefresh = onRefresh,
                        onClearSearch = onCloseSearch,
                        onSongClick = { song -> onSongClick(song, uiState.songs, null) },
                        onShuffleAll = onShuffleAll,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onSongInfo = onShowSongInfo,
                        onShare = shareSong
                    )
                }

                composable(ROUTE_ALBUMS) {
                    AlbumsTab(
                        albums = uiState.albums,
                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                        debouncedQuery = uiState.debouncedQuery,
                        isRefreshing = uiState.isRefreshing,
                        gridState = albumsGridState,
                        bottomOverlayPadding = bottomOverlayPadding,
                        onRefresh = onRefresh,
                        onClearSearch = onCloseSearch,
                        onAlbumClick = { album ->
                            navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                        }
                    )
                }

                composable(ROUTE_ARTISTS) {
                    ArtistsTab(
                        artists = uiState.artists,
                        totalCachedSongsCount = uiState.totalCachedSongsCount,
                        debouncedQuery = uiState.debouncedQuery,
                        isRefreshing = uiState.isRefreshing,
                        listState = artistsListState,
                        bottomOverlayPadding = bottomOverlayPadding,
                        onRefresh = onRefresh,
                        onClearSearch = onCloseSearch,
                        onArtistClick = { artist ->
                            navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                        }
                    )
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
                        onShare = shareSong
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
                        onShare = shareSong
                    )
                }
            }
        }

        // Floating Bottom Glass Dock (MiniPlayer + GPay-style Pill Navigation) overlaid so lists scroll behind it
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary
                )
            }

            MiniPlayerBar(
                playerState = playerState,
                hasBottomNavBelow = hasBottomNav,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNextTrack,
                onClick = {
                    if (playerState.currentSong != null) {
                        isNowPlayingOpen = true
                    }
                }
            )

            AnimatedVisibility(visible = hasBottomNav) {
                VgmBottomNavigationBar(
                    currentRoute = currentRoute,
                    hierarchy = currentDestination?.hierarchy,
                    onSelectTab = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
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
                onClearQueue = onClearQueue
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
                onSetBlurIntensity = onSetBlurIntensity,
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
            }
        }
    }
}

@Composable
private fun VgmBottomNavigationBar(
    currentRoute: String?,
    hierarchy: Sequence<androidx.navigation.NavDestination>?,
    onSelectTab: (String) -> Unit
) {
    val items = listOf(
        Triple(ROUTE_SONGS, R.string.tab_songs, Pair(Icons.Filled.MusicNote, Icons.Outlined.MusicNote)),
        Triple(ROUTE_ALBUMS, R.string.tab_albums, Pair(Icons.Filled.Album, Icons.Outlined.Album)),
        Triple(ROUTE_ARTISTS, R.string.tab_artists, Pair(Icons.Filled.Person, Icons.Outlined.Person))
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("library_bottom_nav"),
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            containerAlpha = 0.96f,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (route, labelRes, icons) ->
                    val selected = hierarchy?.any { it.route == route } ?: (currentRoute == route)
                    val tint by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(200),
                        label = "dock_tab_tint"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.02f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dock_tab_scale"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectTab(route) }
                            )
                            .testTag("bottom_nav_$route"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            GlassSurface(
                                modifier = Modifier.matchParentSize(),
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                containerAlpha = 1f
                            ) {}
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) icons.first else icons.second,
                                contentDescription = stringResource(labelRes),
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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

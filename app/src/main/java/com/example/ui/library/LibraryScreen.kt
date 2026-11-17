package com.example.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.domain.model.PlayerState
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.Song
import com.example.domain.model.SortOption
import com.example.ui.components.SongInfoDialog
import com.example.ui.player.MiniPlayerBar
import com.example.ui.player.NowPlayingScreen
import com.example.ui.player.QueueScreen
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

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    playerState: PlayerState,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOptionChange: (SortOption) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onDismissSongInfo: () -> Unit,
    onClearQueueFeedback: () -> Unit,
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
    onDismissPlaybackError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var isQueueOpen by rememberSaveable { mutableStateOf(false) }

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

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("library_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary
                )
            }
        },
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
                    onRefresh = onRefresh
                )
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                MiniPlayerBar(
                    playerState = playerState,
                    hasBottomNavBelow = isTopLevelTab && !isNowPlayingVisible,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNextTrack,
                    onClick = {
                        if (playerState.currentSong != null) {
                            isNowPlayingOpen = true
                        }
                    }
                )

                AnimatedVisibility(visible = isTopLevelTab && !isNowPlayingVisible) {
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
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_SONGS,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(ROUTE_SONGS) {
                SongsTab(
                    songs = uiState.songs,
                    totalCachedSongsCount = uiState.totalCachedSongsCount,
                    debouncedQuery = uiState.debouncedQuery,
                    sortOption = uiState.sortOption,
                    isRefreshing = uiState.isRefreshing,
                    currentSongId = activeSongId,
                    isPlaying = isCurrentlyPlaying,
                    listState = songsListState,
                    onRefresh = onRefresh,
                    onClearSearch = onCloseSearch,
                    onSongClick = { song -> onSongClick(song, uiState.songs) },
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
                AlbumDetailScreen(
                    album = album,
                    currentSongId = activeSongId,
                    isPlaying = isCurrentlyPlaying,
                    onBack = { navController.popBackStack() },
                    onPlayAll = onPlayAll,
                    onSongClick = onSongClick,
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
                ArtistDetailScreen(
                    artist = artist,
                    currentSongId = activeSongId,
                    isPlaying = isCurrentlyPlaying,
                    onBack = { navController.popBackStack() },
                    onPlayAll = onPlayAll,
                    onSongClick = onSongClick,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onSongInfo = onShowSongInfo,
                    onShare = shareSong
                )
            }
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
                onClose = { isNowPlayingOpen = false },
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNextTrack,
                onPrevious = onPreviousTrack,
                onSeekTo = onSeekTo,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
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
                }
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

        uiState.songForInfoDialog?.let { infoSong ->
            SongInfoDialog(
                song = infoSong,
                onDismiss = onDismissSongInfo
            )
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

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("library_bottom_nav")
    ) {
        items.forEach { (route, labelRes, icons) ->
            val selected = hierarchy?.any { it.route == route } ?: (currentRoute == route)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(route) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = stringResource(labelRes)
                    )
                },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("bottom_nav_$route")
            )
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

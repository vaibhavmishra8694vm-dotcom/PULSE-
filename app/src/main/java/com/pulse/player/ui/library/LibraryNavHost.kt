package com.pulse.player.ui.library

import android.util.Base64
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavHostController
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseTheme
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.pulse.player.R
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.ui.components.PulseBottomTab
import com.pulse.player.ui.playlist.PlaylistDetailScreen
import com.pulse.player.ui.search.SearchScreen
import com.pulse.player.ui.videos.VideoFilterPill
import com.pulse.player.ui.videos.VideoFolderDetailScreen
import com.pulse.player.ui.videos.VideosTabScreen
import com.pulse.player.ui.videos.VideosUiState
import com.pulse.player.ui.videos.player.VideoPlayerScreen

internal const val ROUTE_LIBRARY = "library"
internal const val ROUTE_ALBUM_DETAIL = "album_detail/{albumKey}"
internal const val ROUTE_ARTIST_DETAIL = "artist_detail/{artistKey}"
internal const val ROUTE_PLAYLIST_DETAIL = "playlist_detail/{playlistId}"
internal const val ROUTE_COLLECTION_DETAIL = "collection_detail/{collectionId}"
internal const val ROUTE_VIDEO_FOLDER_DETAIL = "video_folder_detail/{folderKey}"
internal const val ROUTE_VIDEO_PLAYER = "video_player/{videoId}"

internal fun encodeRouteArg(raw: String): String {
    return Base64.encodeToString(
        raw.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
}

internal fun decodeRouteArg(encoded: String): String {
    return runCatching {
        String(
            Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8
        )
    }.getOrDefault(encoded)
}

@Composable
internal fun LibraryNavHost(
    navController: NavHostController,
    innerPadding: PaddingValues,
    uiState: LibraryUiState,
    videosUiState: VideosUiState,
    selectedBottomTab: PulseBottomTab,
    selectedPill: LibraryFilterPill,
    onSelectPill: (LibraryFilterPill) -> Unit,
    activeSongId: Long?,
    isCurrentlyPlaying: Boolean,
    bottomOverlayPadding: Dp,
    allListState: LazyListState,
    songsListState: LazyListState,
    albumsGridState: LazyGridState,
    artistsListState: LazyListState,
    favoritesListState: LazyListState,
    quickAccessSongs: List<Song>,
    allFavoriteSongs: List<Song>,
    filteredFavoriteSongs: List<Song>,
    isVideoTrashSupported: Boolean,
    useTrashDelete: Boolean,
    activeVideoQueue: List<Video>,
    onRefresh: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCommitRecentSearch: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onToggleFavoritesFilter: (Boolean) -> Unit,
    onSongClick: (Song, List<Song>, String?) -> Unit,
    onPlayAll: (List<Song>, String) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onShareSong: (Song) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenAddToPlaylistSheet: (Song) -> Unit,
    onRequestDeleteSong: (Song) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onReorderPlaylistSongs: (Long, List<Long>) -> Unit,
    onRemoveSongFromPlaylist: suspend (Long, Song) -> RemovedPlaylistSong?,
    onRestoreSongToPlaylist: (RemovedPlaylistSong) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onPlayPlaylistSong: (Playlist, Song) -> Unit,
    onRequestVideoPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSelectVideoPill: (VideoFilterPill) -> Unit,
    onOpenVideoSearch: () -> Unit,
    onCloseVideoSearch: () -> Unit,
    onVideoSearchQueryChange: (String) -> Unit,
    onOpenVideoSortDialog: () -> Unit,
    onRefreshVideos: () -> Unit,
    onRefreshVideosWithFeedback: () -> Unit,
    onOpenSettingsOverlay: () -> Unit,
    onHideVideoFolder: (VideoFolder) -> Unit,
    onMarkVideoFolderSeen: (VideoFolder) -> Unit,
    onMarkVideoSeen: (Long) -> Unit,
    onRecordVideoPlayed: (Long) -> Unit,
    onOpenVideoPlayer: (Video, List<Video>) -> Unit,
    onOpenNetworkStreamPlayer: (String, String) -> Unit,
    onEnterVideoSelectionMode: (Long?) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onSelectAllVideos: (List<Video>) -> Unit,
    onExitVideoSelectionMode: () -> Unit,
    onToggleFavoriteVideo: (Long) -> Unit,
    onAddSelectedVideosToFavorites: (List<Video>) -> Unit,
    onRemoveVideoFromHistory: (Video) -> Unit,
    onClearVideoWatchHistory: () -> Unit,
    onEnterTrashSelectionMode: (Long?) -> Unit,
    onToggleTrashSelection: (Long) -> Unit,
    onSelectAllTrashedVideos: () -> Unit,
    onExitTrashSelectionMode: () -> Unit,
    onRestoreTrashedVideos: (List<TrashedVideoItem>) -> Unit,
    onDeleteTrashedVideosForever: (List<TrashedVideoItem>) -> Unit,
    onRenameNetworkStream: (String, String) -> Unit,
    onDeleteNetworkStream: (String) -> Unit,
    onClearNetworkStreams: () -> Unit,
    onShowVideoMessage: (String) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit,
    onPauseMusicPlayer: () -> Unit,
    onSaveVideoWatchProgress: suspend (Long, Long) -> Unit,
    onLoadVideoWatchProgress: suspend (Long) -> Long,
    onLoadVideoTrackPrefs: suspend (Long) -> VideoTrackPrefs?,
    onSaveVideoTrackPrefs: suspend (VideoTrackPrefs) -> Unit,
    onSetVideoDecoderMode: (VideoDecoderMode) -> Unit,
    onSetVideoAspectRatioMode: (VideoAspectRatioMode) -> Unit,
    onSetVideoOrientationMode: (VideoOrientationMode) -> Unit,
    onSetVideoRepeatMode: (VideoRepeatMode) -> Unit,
    onSetVideoNightModeEnabled: (Boolean) -> Unit,
    onSetVideoNightModeStrength: (Float) -> Unit,
    onSetVideoSavedBrightness: (Float) -> Unit,
    onSetVideoSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    recentCollectionVisits: List<RecentCollectionVisit> = emptyList(),
    onRecordCollectionVisit: (RecentCollectionVisit) -> Unit = {},
    onOpenRecents: () -> Unit = {}
) {
    val likedSongsLabel = stringResource(R.string.home_liked_songs_title)
    val playlistTypeLabel = stringResource(R.string.home_type_playlist)
    val albumTypeLabel = stringResource(R.string.home_type_album)
    val artistTypeLabel = stringResource(R.string.home_type_artist)
    val mixTypeLabel = stringResource(R.string.home_type_mix)

    val curatedFeed = remember(
        uiState.allSongs,
        uiState.allAlbums,
        uiState.allArtists,
        uiState.playlists,
        uiState.likedSongIds,
        uiState.recentPlays,
        uiState.listeningStats.mostPlayedSongs,
        recentCollectionVisits,
        likedSongsLabel,
        playlistTypeLabel,
        albumTypeLabel,
        artistTypeLabel,
        mixTypeLabel
    ) {
        HomeCuratedFeedBuilder.build(
            localSongs = uiState.allSongs,
            localAlbums = uiState.allAlbums,
            localArtists = uiState.allArtists,
            playlists = uiState.playlists,
            likedSongIds = uiState.likedSongIds,
            recentPlays = uiState.recentPlays,
            mostPlayedSongs = uiState.listeningStats.mostPlayedSongs,
            recentVisits = recentCollectionVisits,
            likedSongsLabel = likedSongsLabel,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            artistTypeLabel = artistTypeLabel,
            mixTypeLabel = mixTypeLabel
        )
    }

    val openHomeCollection: (
        kind: HomeCollectionKind,
        id: String,
        title: String,
        subtitle: String,
        artworkUris: List<String>,
        song: Song?,
        playlistId: Long?,
        albumKey: String?,
        artistKey: String?,
        mixId: String?
    ) -> Unit = { kind, _, title, subtitle, artworkUris, song, playlistId, albumKey, artistKey, mixId ->
        val now = System.currentTimeMillis()
        when (kind) {
            HomeCollectionKind.RECENT_TRACK -> {
                if (song != null) {
                    val queue = uiState.allSongs.ifEmpty { listOf(song) }
                    onSongClick(song, queue, "Recents")
                }
            }

            HomeCollectionKind.PLAYLIST -> {
                if (playlistId != null) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "playlist:$playlistId",
                            kind = HomeCollectionKind.PLAYLIST,
                            title = title,
                            subtitle = subtitle,
                            artworkUris = artworkUris,
                            visitedAtMs = now,
                            playlistId = playlistId
                        )
                    )
                    navController.navigate("playlist_detail/$playlistId")
                }
            }

            HomeCollectionKind.ALBUM -> {
                if (!albumKey.isNullOrBlank()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "album:$albumKey",
                            kind = HomeCollectionKind.ALBUM,
                            title = title,
                            subtitle = subtitle,
                            artworkUris = artworkUris,
                            visitedAtMs = now,
                            albumKey = albumKey
                        )
                    )
                    navController.navigate("album_detail/${encodeRouteArg(albumKey)}")
                }
            }

            HomeCollectionKind.ARTIST -> {
                if (!artistKey.isNullOrBlank()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "artist:$artistKey",
                            kind = HomeCollectionKind.ARTIST,
                            title = title,
                            subtitle = subtitle,
                            artworkUris = artworkUris,
                            visitedAtMs = now,
                            artistKey = artistKey
                        )
                    )
                    navController.navigate("artist_detail/${encodeRouteArg(artistKey)}")
                }
            }

            HomeCollectionKind.CURATED_MIX -> {
                if (!mixId.isNullOrBlank()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "mix:$mixId",
                            kind = HomeCollectionKind.CURATED_MIX,
                            title = title,
                            subtitle = subtitle,
                            artworkUris = artworkUris,
                            visitedAtMs = now,
                            mixId = mixId
                        )
                    )
                    navController.navigate("collection_detail/${encodeRouteArg(mixId)}")
                }
            }

            HomeCollectionKind.FAVORITES -> {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "favorites",
                        kind = HomeCollectionKind.FAVORITES,
                        title = title,
                        subtitle = subtitle,
                        artworkUris = artworkUris,
                        visitedAtMs = now
                    )
                )
                onSelectPill(LibraryFilterPill.FAVORITES)
            }
        }
    }

    val quickPlayShelfCard: (HomeShelfCard) -> Unit = { card ->
        val now = System.currentTimeMillis()
        when (card.kind) {
            HomeCollectionKind.CURATED_MIX -> {
                val mix = card.mixId?.let { curatedFeed.mixesById[it] }
                if (mix != null && mix.songs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "mix:${mix.id}",
                            kind = HomeCollectionKind.CURATED_MIX,
                            title = mix.title,
                            subtitle = card.subtitle,
                            artworkUris = mix.artworkUris,
                            visitedAtMs = now,
                            mixId = mix.id
                        )
                    )
                    onPlayAll(mix.songs, mix.title)
                }
            }

            HomeCollectionKind.PLAYLIST -> {
                val pl = card.playlistId?.let { uiState.findPlaylistById(it) }
                if (pl != null && pl.songs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "playlist:${pl.id}",
                            kind = HomeCollectionKind.PLAYLIST,
                            title = pl.name,
                            subtitle = card.subtitle,
                            artworkUris = card.artworkUris,
                            visitedAtMs = now,
                            playlistId = pl.id
                        )
                    )
                    onPlayPlaylist(pl, false)
                }
            }

            HomeCollectionKind.ALBUM -> {
                val album = card.albumKey?.let { key -> uiState.findAlbumByKey(key) }
                if (album != null && album.songs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "album:${album.key}",
                            kind = HomeCollectionKind.ALBUM,
                            title = album.name,
                            subtitle = card.subtitle,
                            artworkUris = card.artworkUris,
                            visitedAtMs = now,
                            albumKey = album.key
                        )
                    )
                    onPlayAll(album.songs, album.name)
                }
            }

            HomeCollectionKind.FAVORITES -> {
                if (allFavoriteSongs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "favorites",
                            kind = HomeCollectionKind.FAVORITES,
                            title = card.title,
                            subtitle = card.subtitle,
                            artworkUris = card.artworkUris,
                            visitedAtMs = now
                        )
                    )
                    onPlayAll(allFavoriteSongs, "Favorites")
                }
            }

            else -> openHomeCollection(
                card.kind,
                card.id,
                card.title,
                card.subtitle,
                card.artworkUris,
                card.song,
                card.playlistId,
                card.albumKey,
                card.artistKey,
                card.mixId
            )
        }
    }

    val handleShelfAction: (HomeShelfAction) -> Unit = { action ->
        when (action) {
            HomeShelfAction.OPEN_RECENTS -> onOpenRecents()
            HomeShelfAction.SHOW_ALL_SONGS -> onSelectPill(LibraryFilterPill.SONGS)
            HomeShelfAction.SHOW_ALL_ALBUMS -> onSelectPill(LibraryFilterPill.ALBUMS)
            HomeShelfAction.SHOW_ALL_ARTISTS -> onSelectPill(LibraryFilterPill.ARTISTS)
        }
    }
    NavHost(
        navController = navController,
        startDestination = ROUTE_LIBRARY,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
    ) {
        composable(ROUTE_LIBRARY) {
            val reduceMotion = PulseTheme.reduceMotion
            AnimatedContent(
                targetState = Pair(
                    selectedBottomTab,
                    if (selectedBottomTab == PulseBottomTab.HOME) selectedPill else null
                ),
                transitionSpec = {
                    fadeIn(PulseMotion.standardTween(reduceMotion)) togetherWith
                        fadeOut(PulseMotion.fastTween(reduceMotion))
                },
                label = "library_tab_crossfade"
            ) { (activeTab, activePill) ->
            when (activeTab) {
                PulseBottomTab.HOME -> {
                    when (activePill ?: selectedPill) {
                        LibraryFilterPill.ALL -> {
                            if (uiState.debouncedQuery.isNotBlank()) {
                                SongsTab(
                                    songs = uiState.songs,
                                    totalCachedSongsCount = uiState.totalCachedSongsCount,
                                    likedCount = uiState.likedCount,
                                    debouncedQuery = uiState.debouncedQuery,
                                    sortOption = uiState.sortOption,
                                    isRefreshing = uiState.isRefreshing,
                                    hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                    showQuickAccessGrid = false,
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
                                    onShuffleAll = onShuffleAll,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onSongInfo = onShowSongInfo,
                                    onShare = onShareSong,
                                    onAddToPlaylist = onOpenAddToPlaylistSheet,
                                    onDeleteSong = onRequestDeleteSong,
                                    alphabetIndexMap = uiState.alphabetIndexMap
                                )
                            } else {
                                HomeCuratedFeed(
                                    feedState = curatedFeed,
                                    isRefreshing = uiState.isRefreshing,
                                    hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                    currentSongId = activeSongId,
                                    isPlaying = isCurrentlyPlaying,
                                    listState = allListState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onRefresh = onRefresh,
                                    onQuickAccessClick = { item ->
                                        openHomeCollection(
                                            item.kind,
                                            item.id,
                                            item.title,
                                            item.subtitle,
                                            item.artworkUris,
                                            item.song,
                                            item.playlistId,
                                            item.albumKey,
                                            item.artistKey,
                                            item.mixId
                                        )
                                    },
                                    onShelfCardClick = { card ->
                                        openHomeCollection(
                                            card.kind,
                                            card.id,
                                            card.title,
                                            card.subtitle,
                                            card.artworkUris,
                                            card.song,
                                            card.playlistId,
                                            card.albumKey,
                                            card.artistKey,
                                            card.mixId
                                        )
                                    },
                                    onShelfCardQuickPlay = quickPlayShelfCard,
                                    onShelfActionClick = handleShelfAction
                                )
                            }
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
                                onShare = onShareSong,
                                onAddToPlaylist = onOpenAddToPlaylistSheet,
                                onDeleteSong = onRequestDeleteSong,
                                alphabetIndexMap = uiState.alphabetIndexMap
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
                                    onRecordCollectionVisit(
                                        RecentCollectionVisit(
                                            id = "album:${album.key}",
                                            kind = HomeCollectionKind.ALBUM,
                                            title = album.name,
                                            subtitle = "$albumTypeLabel · ${album.artist}",
                                            artworkUris = listOfNotNull(album.albumArtUri),
                                            visitedAtMs = System.currentTimeMillis(),
                                            albumKey = album.key
                                        )
                                    )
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

                        LibraryFilterPill.FAVORITES -> SongsTab(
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
                                onSelectPill(LibraryFilterPill.ALL)
                                onToggleFavoritesFilter(false)
                            },
                            onSongClick = { song -> onSongClick(song, filteredFavoriteSongs, "Favorites") },
                            onShuffleAll = onShuffleAll,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onSongInfo = onShowSongInfo,
                            onShare = onShareSong,
                            onAddToPlaylist = onOpenAddToPlaylistSheet,
                            onDeleteSong = onRequestDeleteSong
                        )
                    }
                }

                PulseBottomTab.SEARCH -> {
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
                        onShare = onShareSong,
                        onOpenDrawer = onOpenDrawer,
                        onAddToPlaylist = onOpenAddToPlaylistSheet,
                        onDeleteSong = onRequestDeleteSong
                    )
                }

                PulseBottomTab.LIBRARY -> YourLibraryScreen(
                    albums = uiState.allAlbums,
                    artists = uiState.allArtists,
                    favoriteSongs = allFavoriteSongs,
                    playlists = uiState.playlists,
                    currentSongId = activeSongId,
                    isPlaying = isCurrentlyPlaying,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onOpenDrawer = onOpenDrawer,
                    onPlaylistClick = { playlist ->
                        onRecordCollectionVisit(
                            RecentCollectionVisit(
                                id = "playlist:${playlist.id}",
                                kind = HomeCollectionKind.PLAYLIST,
                                title = playlist.name,
                                subtitle = "$playlistTypeLabel · ${playlist.songCount}",
                                artworkUris = playlist.songs.mapNotNull { it.albumArtUri }.distinct().take(4),
                                visitedAtMs = System.currentTimeMillis(),
                                playlistId = playlist.id
                            )
                        )
                        navController.navigate("playlist_detail/${playlist.id}")
                    },
                    onCreatePlaylist = onCreatePlaylist,
                    onRenamePlaylist = onRenamePlaylist,
                    onDeletePlaylist = onDeletePlaylist,
                    onAlbumClick = { album ->
                        onRecordCollectionVisit(
                            RecentCollectionVisit(
                                id = "album:${album.key}",
                                kind = HomeCollectionKind.ALBUM,
                                title = album.name,
                                subtitle = "$albumTypeLabel · ${album.artist}",
                                artworkUris = listOfNotNull(album.albumArtUri),
                                visitedAtMs = System.currentTimeMillis(),
                                albumKey = album.key
                            )
                        )
                        navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                    },
                    onArtistClick = { artist ->
                        navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                    },
                    onPlayFavoritesAll = { favs -> onPlayAll(favs, "Favorites") },
                    onFavoriteSongClick = { song, favs -> onSongClick(song, favs, "Favorites") },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = onOpenAddToPlaylistSheet,
                    onSongInfo = onShowSongInfo,
                    onShare = onShareSong,
                    onDeleteSong = onRequestDeleteSong
                )

                PulseBottomTab.VIDEOS -> VideosTabScreen(
                    uiState = videosUiState,
                    isTrashSupported = isVideoTrashSupported,
                    useTrashDeleteLabel = useTrashDelete,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onRequestVideoPermission = onRequestVideoPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onSelectPill = onSelectVideoPill,
                    onOpenSearch = onOpenVideoSearch,
                    onCloseSearch = onCloseVideoSearch,
                    onSearchQueryChange = onVideoSearchQueryChange,
                    onOpenSortDialog = onOpenVideoSortDialog,
                    onRefresh = onRefreshVideos,
                    onRefreshWithFeedback = onRefreshVideosWithFeedback,
                    onOpenSettings = onOpenSettingsOverlay,
                    onFolderClick = { folder ->
                        navController.navigate("video_folder_detail/${encodeRouteArg(folder.key)}")
                    },
                    onHideFolder = onHideVideoFolder,
                    onVideoClick = onOpenVideoPlayer,
                    onEnterSelectionMode = onEnterVideoSelectionMode,
                    onToggleVideoSelection = onToggleVideoSelection,
                    onSelectAll = onSelectAllVideos,
                    onExitSelectionMode = onExitVideoSelectionMode,
                    onToggleFavorite = { video -> onToggleFavoriteVideo(video.id) },
                    onAddSelectedToFavorites = onAddSelectedVideosToFavorites,
                    onRemoveFromHistory = onRemoveVideoFromHistory,
                    onClearWatchHistory = onClearVideoWatchHistory,
                    onEnterTrashSelectionMode = onEnterTrashSelectionMode,
                    onToggleTrashSelection = onToggleTrashSelection,
                    onSelectAllTrashed = onSelectAllTrashedVideos,
                    onExitTrashSelectionMode = onExitTrashSelectionMode,
                    onRestoreTrashedItems = onRestoreTrashedVideos,
                    onDeleteTrashedItemsForever = onDeleteTrashedVideosForever,
                    onPlayNetworkStream = onOpenNetworkStreamPlayer,
                    onRenameNetworkStream = onRenameNetworkStream,
                    onDeleteNetworkStream = onDeleteNetworkStream,
                    onClearNetworkStreams = onClearNetworkStreams,
                    onShowMessage = onShowVideoMessage,
                    onShowVideoInfo = onShowVideoInfo,
                    onShareVideos = onShareVideos,
                    onRequestRenameVideo = onRequestRenameVideo,
                    onRequestDeleteVideos = onRequestDeleteVideos
                )
            }
            }
        }

        composable(
            route = ROUTE_ALBUM_DETAIL,
            arguments = listOf(navArgument("albumKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val albumKey = decodeRouteArg(backStackEntry.arguments?.getString("albumKey").orEmpty())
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
                onShare = onShareSong,
                onAddToPlaylist = onOpenAddToPlaylistSheet,
                onDeleteSong = onRequestDeleteSong
            )
        }

        composable(
            route = ROUTE_ARTIST_DETAIL,
            arguments = listOf(navArgument("artistKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val artistKey = decodeRouteArg(backStackEntry.arguments?.getString("artistKey").orEmpty())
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
                onShare = onShareSong,
                onAddToPlaylist = onOpenAddToPlaylistSheet,
                onDeleteSong = onRequestDeleteSong
            )
        }

        composable(
            route = ROUTE_PLAYLIST_DETAIL,
            arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: -1L
            PlaylistDetailScreen(
                playlist = uiState.findPlaylistById(playlistId),
                currentSongId = activeSongId,
                isPlaying = isCurrentlyPlaying,
                bottomOverlayPadding = bottomOverlayPadding,
                onBack = { navController.popBackStack() },
                onPlayAll = { pl -> onPlayPlaylist(pl, false) },
                onShufflePlay = { pl -> onPlayPlaylist(pl, true) },
                onSongClick = { pl, song -> onPlayPlaylistSong(pl, song) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onOpenAddToPlaylistSheet,
                onSongInfo = onShowSongInfo,
                onShare = onShareSong,
                onRenamePlaylist = onRenamePlaylist,
                onDeletePlaylist = onDeletePlaylist,
                onReorderSongs = onReorderPlaylistSongs,
                onRemoveSong = onRemoveSongFromPlaylist,
                onRestoreSong = onRestoreSongToPlaylist,
                onDeleteSong = onRequestDeleteSong
            )
        }

        composable(
            route = ROUTE_COLLECTION_DETAIL,
            arguments = listOf(navArgument("collectionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val collectionId = decodeRouteArg(backStackEntry.arguments?.getString("collectionId").orEmpty())
            val collection = curatedFeed.mixesById[collectionId]
            CuratedCollectionDetailScreen(
                collection = collection,
                currentSongId = activeSongId,
                isPlaying = isCurrentlyPlaying,
                bottomOverlayPadding = bottomOverlayPadding,
                onBack = { navController.popBackStack() },
                onPlayAll = { songs, source -> onPlayAll(songs, source) },
                onShuffleAll = { songs, source ->
                    if (songs.isNotEmpty()) {
                        val shuffled = songs.shuffled()
                        onSongClick(shuffled.first(), shuffled, source)
                    }
                },
                onSongClick = { song, queue, source -> onSongClick(song, queue, source) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onSongInfo = onShowSongInfo,
                onShare = onShareSong,
                onAddToPlaylist = onOpenAddToPlaylistSheet,
                onDeleteSong = onRequestDeleteSong
            )
        }

        composable(
            route = ROUTE_VIDEO_FOLDER_DETAIL,
            arguments = listOf(navArgument("folderKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val folderKey = decodeRouteArg(backStackEntry.arguments?.getString("folderKey").orEmpty())
            VideoFolderDetailScreen(
                folder = videosUiState.findFolderByKey(folderKey),
                isRefreshing = videosUiState.isRefreshing,
                isSelectionMode = videosUiState.isSelectionMode,
                selectedVideoIds = videosUiState.selectedVideoIds,
                favoriteVideoIds = videosUiState.favoriteVideoIds,
                useTrashDeleteLabel = useTrashDelete,
                bottomOverlayPadding = bottomOverlayPadding,
                onBack = {
                    onExitVideoSelectionMode()
                    navController.popBackStack()
                },
                onMarkFolderSeen = onMarkVideoFolderSeen,
                onRefresh = onRefreshVideos,
                onOpenSortDialog = onOpenVideoSortDialog,
                onVideoClick = onOpenVideoPlayer,
                onEnterSelectionMode = { onEnterVideoSelectionMode(it) },
                onToggleVideoSelection = onToggleVideoSelection,
                onSelectAll = onSelectAllVideos,
                onExitSelectionMode = onExitVideoSelectionMode,
                onToggleFavorite = { video -> onToggleFavoriteVideo(video.id) },
                onAddSelectedToFavorites = onAddSelectedVideosToFavorites,
                onShowVideoInfo = onShowVideoInfo,
                onShareVideos = onShareVideos,
                onRequestRenameVideo = onRequestRenameVideo,
                onRequestDeleteVideos = onRequestDeleteVideos
            )
        }

        composable(
            route = ROUTE_VIDEO_PLAYER,
            arguments = listOf(navArgument("videoId") { type = NavType.LongType })
        ) { backStackEntry ->
            val videoId = backStackEntry.arguments?.getLong("videoId") ?: -1L
            val resolvedQueue = remember(activeVideoQueue, videosUiState.visibleVideos, videoId) {
                if (activeVideoQueue.isNotEmpty()) {
                    activeVideoQueue
                } else {
                    val fallback = videosUiState.visibleVideos
                    if (fallback.any { it.id == videoId }) fallback
                    else videosUiState.findVideoById(videoId)?.let { listOf(it) }.orEmpty()
                }
            }
            val availableVideoIds = remember(videosUiState.visibleVideos) {
                videosUiState.visibleVideos.mapTo(HashSet(videosUiState.visibleVideos.size)) { it.id }
            }
            VideoPlayerScreen(
                initialVideoId = videoId,
                initialQueue = resolvedQueue,
                availableVideoIds = availableVideoIds,
                favoriteVideoIds = videosUiState.favoriteVideoIds,
                videoPreferences = videosUiState.videoPreferences,
                appSettings = uiState.settings,
                onBack = { navController.popBackStack() },
                onPauseMusicPlayer = onPauseMusicPlayer,
                onSaveWatchProgress = onSaveVideoWatchProgress,
                onLoadWatchProgress = onLoadVideoWatchProgress,
                onLoadTrackPrefs = onLoadVideoTrackPrefs,
                onSaveTrackPrefs = onSaveVideoTrackPrefs,
                onToggleFavoriteVideo = onToggleFavoriteVideo,
                onSetDecoderMode = onSetVideoDecoderMode,
                onSetAspectRatioMode = onSetVideoAspectRatioMode,
                onSetOrientationMode = onSetVideoOrientationMode,
                onSetRepeatMode = onSetVideoRepeatMode,
                onSetNightModeEnabled = onSetVideoNightModeEnabled,
                onSetNightModeStrength = onSetVideoNightModeStrength,
                onSetSavedBrightness = onSetVideoSavedBrightness,
                onSetSubtitleStyle = onSetVideoSubtitleStyle,
                onSetEqualizerEnabled = onSetEqualizerEnabled,
                onSelectEqualizerPreset = onSelectEqualizerPreset,
                onSetEqualizerBandLevel = onSetEqualizerBandLevel,
                onSetBassBoostStrength = onSetBassBoostStrength,
                onMarkVideoSeen = onMarkVideoSeen,
                onRecordVideoPlayed = onRecordVideoPlayed,
                onShowVideoInfo = onShowVideoInfo,
                onShareVideo = { target -> onShareVideos(listOf(target)) },
                onRequestDeleteVideo = { target -> onRequestDeleteVideos(listOf(target)) },
                useTrashDeleteLabel = useTrashDelete
            )
        }
    }
}

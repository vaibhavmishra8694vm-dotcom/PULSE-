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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.pulse.player.domain.model.OnlinePlaylist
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
    onlineCatalogState: OnlineCatalogUiState = OnlineCatalogUiState(),
    onlineListState: LazyListState = rememberLazyListState(),
    onlineSongsListState: LazyListState = rememberLazyListState(),
    onlineAlbumsGridState: LazyGridState = rememberLazyGridState(),
    onlineArtistsListState: LazyListState = rememberLazyListState(),
    deviceListState: LazyListState = rememberLazyListState(),
    onRefreshOnline: () -> Unit = {},
    onRetryOnline: () -> Unit = {},
    onShuffleOnline: () -> Unit = {},
    recentCollectionVisits: List<RecentCollectionVisit> = emptyList(),
    onRecordCollectionVisit: (RecentCollectionVisit) -> Unit = {},
    onOpenRecents: () -> Unit = {},
    onPlayOnlinePlaylist: (OnlinePlaylist) -> Unit = {}
) {
    val likedSongsLabel = stringResource(R.string.home_liked_songs_title)
    val playlistTypeLabel = stringResource(R.string.home_type_playlist)
    val albumTypeLabel = stringResource(R.string.home_type_album)
    val artistTypeLabel = stringResource(R.string.home_type_artist)
    val mixTypeLabel = stringResource(R.string.home_type_mix)
    val onlineSourceLabel = stringResource(R.string.playback_source_online)

    val onlineCuratedFeed = remember(
        uiState.allSongs,
        uiState.allAlbums,
        uiState.allArtists,
        uiState.playlists,
        uiState.likedSongIds,
        uiState.recentPlays,
        uiState.listeningStats.mostPlayedSongs,
        recentCollectionVisits,
        onlineCatalogState.allOnlineTracks,
        onlineCatalogState.allOnlineSongs,
        onlineCatalogState.albums,
        onlineCatalogState.artists,
        onlineCatalogState.discoveryMixTracks,
        likedSongsLabel,
        playlistTypeLabel,
        albumTypeLabel,
        artistTypeLabel,
        mixTypeLabel
    ) {
        HomeCuratedFeedBuilder.build(
            mode = HomeCatalogMode.ONLINE_CATALOG,
            localSongs = uiState.allSongs,
            localAlbums = uiState.allAlbums,
            localArtists = uiState.allArtists,
            playlists = uiState.playlists,
            likedSongIds = uiState.likedSongIds,
            recentPlays = uiState.recentPlays,
            mostPlayedSongs = uiState.listeningStats.mostPlayedSongs,
            recentVisits = recentCollectionVisits,
            onlineTracks = onlineCatalogState.allOnlineTracks,
            onlineSongs = onlineCatalogState.allOnlineSongs,
            onlineAlbums = onlineCatalogState.albums,
            onlineArtists = onlineCatalogState.artists,
            discoveryMixTracks = onlineCatalogState.discoveryMixTracks,
            likedSongsLabel = likedSongsLabel,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            artistTypeLabel = artistTypeLabel,
            mixTypeLabel = mixTypeLabel
        )
    }

    val deviceCuratedFeed = remember(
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
            mode = HomeCatalogMode.DEVICE_USER_SELECTED,
            localSongs = uiState.allSongs,
            localAlbums = uiState.allAlbums,
            localArtists = uiState.allArtists,
            playlists = uiState.playlists,
            likedSongIds = uiState.likedSongIds,
            recentPlays = uiState.recentPlays,
            mostPlayedSongs = uiState.listeningStats.mostPlayedSongs,
            recentVisits = recentCollectionVisits,
            onlineTracks = emptyList(),
            onlineSongs = emptyList(),
            onlineAlbums = emptyList(),
            onlineArtists = emptyList(),
            discoveryMixTracks = emptyMap(),
            likedSongsLabel = likedSongsLabel,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            artistTypeLabel = artistTypeLabel,
            mixTypeLabel = mixTypeLabel
        )
    }

    val allCuratedMixesById = remember(onlineCuratedFeed.mixesById, deviceCuratedFeed.mixesById) {
        LinkedHashMap<String, HomeCuratedMix>(
            onlineCuratedFeed.mixesById.size + deviceCuratedFeed.mixesById.size
        ).apply {
            putAll(deviceCuratedFeed.mixesById)
            putAll(onlineCuratedFeed.mixesById)
        }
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
        mixId: String?,
        isOnline: Boolean
    ) -> Unit = { kind, id, title, subtitle, artworkUris, song, playlistId, albumKey, artistKey, mixId, isOnline ->
        val now = System.currentTimeMillis()
        when (kind) {
            HomeCollectionKind.RECENT_TRACK -> {
                if (song != null) {
                    val queue = if (song.isOnlineTrack) {
                        onlineCatalogState.allOnlineSongs.ifEmpty { listOf(song) }
                    } else {
                        uiState.allSongs.ifEmpty { listOf(song) }
                    }
                    val source = if (song.isOnlineTrack) onlineSourceLabel else "Recents"
                    onSongClick(song, queue, source)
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
                            playlistId = playlistId,
                            isOnline = false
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
                            albumKey = albumKey,
                            isOnline = isOnline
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
                            artistKey = artistKey,
                            isOnline = isOnline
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
                            mixId = mixId,
                            isOnline = isOnline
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
                        visitedAtMs = now,
                        isOnline = false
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
                val mix = card.mixId?.let { allCuratedMixesById[it] }
                if (mix != null && mix.songs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "mix:${mix.id}",
                            kind = HomeCollectionKind.CURATED_MIX,
                            title = mix.title,
                            subtitle = card.subtitle,
                            artworkUris = mix.artworkUris,
                            visitedAtMs = now,
                            mixId = mix.id,
                            isOnline = mix.isOnline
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
                            playlistId = pl.id,
                            isOnline = false
                        )
                    )
                    onPlayPlaylist(pl, false)
                }
            }

            HomeCollectionKind.ALBUM -> {
                val album = card.albumKey?.let { key ->
                    uiState.findAlbumByKey(key) ?: onlineCatalogState.findAlbumByKey(key)
                }
                if (album != null && album.songs.isNotEmpty()) {
                    onRecordCollectionVisit(
                        RecentCollectionVisit(
                            id = "album:${album.key}",
                            kind = HomeCollectionKind.ALBUM,
                            title = album.name,
                            subtitle = card.subtitle,
                            artworkUris = card.artworkUris,
                            visitedAtMs = now,
                            albumKey = album.key,
                            isOnline = album.songs.any { it.isOnlineTrack }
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
                            visitedAtMs = now,
                            isOnline = false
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
                card.mixId,
                card.isOnline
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
            val currentHomeMode = remember(selectedBottomTab, selectedPill, onlineCatalogState) {
                if (selectedBottomTab == PulseBottomTab.HOME) {
                    onlineCatalogState.resolveMode(selectedPill)
                } else {
                    null
                }
            }
            AnimatedContent(
                targetState = Triple(
                    selectedBottomTab,
                    if (selectedBottomTab == PulseBottomTab.HOME) selectedPill else null,
                    currentHomeMode
                ),
                transitionSpec = {
                    fadeIn(PulseMotion.standardTween(reduceMotion)) togetherWith
                        fadeOut(PulseMotion.fastTween(reduceMotion))
                },
                label = "library_tab_crossfade"
            ) { (activeTab, activePill, resolvedMode) ->
            when (activeTab) {
                PulseBottomTab.HOME -> {
                    val effectivePill = activePill ?: selectedPill
                    val effectiveMode = resolvedMode ?: onlineCatalogState.resolveMode(effectivePill)
                    val fallbackReason = onlineCatalogState.resolveFallbackReason(effectivePill)
                    val fallbackBanner: (@Composable () -> Unit)? = if (fallbackReason != OnlineFallbackReason.NONE) {
                        {
                            OnlineFallbackStatusBanner(
                                reason = fallbackReason,
                                error = onlineCatalogState.error,
                                onRetry = onRetryOnline
                            )
                        }
                    } else {
                        null
                    }
                    val onlineSearchBanner: (@Composable () -> Unit)? =
                        if (onlineCatalogState.debouncedQuery.isNotBlank() && onlineCatalogState.searchError != null) {
                            {
                                OnlineSearchErrorBanner(
                                    error = onlineCatalogState.searchError,
                                    onRetry = onRetryOnline
                                )
                            }
                        } else {
                            null
                        }
                    when (effectivePill) {
                        LibraryFilterPill.ALL -> {
                            if (effectiveMode == HomeCatalogMode.ONLINE_CATALOG) {
                                if (onlineCatalogState.debouncedQuery.isNotBlank()) {
                                    SongsTab(
                                        songs = onlineCatalogState.displayedSongs,
                                        totalCachedSongsCount = onlineCatalogState.allOnlineSongs.size,
                                        likedCount = 0,
                                        debouncedQuery = onlineCatalogState.debouncedQuery,
                                        sortOption = onlineCatalogState.sortOption,
                                        isRefreshing = onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote,
                                        hasCompletedInitialLoad = onlineCatalogState.hasCompletedInitialLoad && !onlineCatalogState.isLoading,
                                        showQuickAccessGrid = false,
                                        showAlphabetScroller = false,
                                        isFavoritesView = false,
                                        headerTitle = stringResource(R.string.online_music_header),
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        listState = onlineListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefreshOnline,
                                        onClearSearch = onCloseSearch,
                                        onSongClick = { song ->
                                            onSongClick(song, onlineCatalogState.displayedSongs, onlineSourceLabel)
                                        },
                                        onShuffleAll = onShuffleOnline,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSongInfo = onShowSongInfo,
                                        onShare = onShareSong,
                                        onAddToPlaylist = onOpenAddToPlaylistSheet,
                                        onDeleteSong = onRequestDeleteSong,
                                        alphabetIndexMap = onlineCatalogState.alphabetIndexMap,
                                        headerBanner = onlineSearchBanner
                                    )
                                } else {
                                    HomeCuratedFeed(
                                        feedState = onlineCuratedFeed,
                                        isRefreshing = onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote,
                                        hasCompletedInitialLoad = onlineCatalogState.hasCompletedInitialLoad && !onlineCatalogState.isLoading,
                                        currentSongId = activeSongId,
                                        isPlaying = isCurrentlyPlaying,
                                        listState = onlineListState,
                                        bottomOverlayPadding = bottomOverlayPadding,
                                        onRefresh = onRefreshOnline,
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
                                                item.mixId,
                                                item.isOnline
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
                                                card.mixId,
                                                card.isOnline
                                            )
                                        },
                                        onShelfCardQuickPlay = quickPlayShelfCard,
                                        onShelfActionClick = handleShelfAction
                                    )
                                }
                            } else {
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
                                        alphabetIndexMap = uiState.alphabetIndexMap,
                                        headerBanner = fallbackBanner
                                    )
                                } else {
                                    HomeCuratedFeed(
                                        feedState = deviceCuratedFeed,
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
                                                item.mixId,
                                                item.isOnline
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
                                                card.mixId,
                                                card.isOnline
                                            )
                                        },
                                        onShelfCardQuickPlay = quickPlayShelfCard,
                                        onShelfActionClick = handleShelfAction,
                                        headerBanner = fallbackBanner
                                    )
                                }
                            }
                        }

                        LibraryFilterPill.SONGS -> {
                            if (effectiveMode == HomeCatalogMode.ONLINE_CATALOG) {
                                SongsTab(
                                    songs = onlineCatalogState.displayedSongs,
                                    totalCachedSongsCount = onlineCatalogState.allOnlineSongs.size,
                                    likedCount = 0,
                                    debouncedQuery = onlineCatalogState.debouncedQuery,
                                    sortOption = onlineCatalogState.sortOption,
                                    isRefreshing = onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote,
                                    hasCompletedInitialLoad = onlineCatalogState.hasCompletedInitialLoad && !onlineCatalogState.isLoading,
                                    showQuickAccessGrid = false,
                                    showAlphabetScroller = true,
                                    isFavoritesView = false,
                                    headerTitle = stringResource(R.string.online_songs_header),
                                    currentSongId = activeSongId,
                                    isPlaying = isCurrentlyPlaying,
                                    listState = onlineSongsListState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onRefresh = onRefreshOnline,
                                    onClearSearch = onCloseSearch,
                                    onSongClick = { song ->
                                        onSongClick(song, onlineCatalogState.displayedSongs, onlineSourceLabel)
                                    },
                                    onShuffleAll = onShuffleOnline,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onSongInfo = onShowSongInfo,
                                    onShare = onShareSong,
                                    onAddToPlaylist = onOpenAddToPlaylistSheet,
                                    onDeleteSong = onRequestDeleteSong,
                                    alphabetIndexMap = onlineCatalogState.alphabetIndexMap,
                                    headerBanner = onlineSearchBanner
                                )
                            } else {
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
                                    alphabetIndexMap = uiState.alphabetIndexMap,
                                    headerBanner = if (fallbackReason == OnlineFallbackReason.REQUEST_FAILED) fallbackBanner else null
                                )
                            }
                        }

                        LibraryFilterPill.ALBUMS -> {
                            if (effectiveMode == HomeCatalogMode.ONLINE_CATALOG) {
                                AlbumsTab(
                                    albums = onlineCatalogState.albums,
                                    totalCachedSongsCount = onlineCatalogState.allOnlineSongs.size,
                                    debouncedQuery = onlineCatalogState.debouncedQuery,
                                    isRefreshing = onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote,
                                    hasCompletedInitialLoad = onlineCatalogState.hasCompletedInitialLoad && !onlineCatalogState.isLoading,
                                    gridState = onlineAlbumsGridState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onRefresh = onRefreshOnline,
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
                                                albumKey = album.key,
                                                isOnline = true
                                            )
                                        )
                                        navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                                    }
                                )
                            } else {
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
                                                albumKey = album.key,
                                                isOnline = false
                                            )
                                        )
                                        navController.navigate("album_detail/${encodeRouteArg(album.key)}")
                                    }
                                )
                            }
                        }

                        LibraryFilterPill.ARTISTS -> {
                            if (effectiveMode == HomeCatalogMode.ONLINE_CATALOG) {
                                ArtistsTab(
                                    artists = onlineCatalogState.artists,
                                    totalCachedSongsCount = onlineCatalogState.allOnlineSongs.size,
                                    debouncedQuery = onlineCatalogState.debouncedQuery,
                                    isRefreshing = onlineCatalogState.isRefreshing || onlineCatalogState.isSearchingRemote,
                                    hasCompletedInitialLoad = onlineCatalogState.hasCompletedInitialLoad && !onlineCatalogState.isLoading,
                                    listState = onlineArtistsListState,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onRefresh = onRefreshOnline,
                                    onClearSearch = onCloseSearch,
                                    onArtistClick = { artist ->
                                        navController.navigate("artist_detail/${encodeRouteArg(artist.key)}")
                                    }
                                )
                            } else {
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

                        LibraryFilterPill.DEVICE -> {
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
                                    headerTitle = stringResource(R.string.device_audio_header),
                                    currentSongId = activeSongId,
                                    isPlaying = isCurrentlyPlaying,
                                    listState = deviceListState,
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
                                    feedState = deviceCuratedFeed,
                                    isRefreshing = uiState.isRefreshing,
                                    hasCompletedInitialLoad = uiState.hasCompletedInitialLoad,
                                    currentSongId = activeSongId,
                                    isPlaying = isCurrentlyPlaying,
                                    listState = deviceListState,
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
                                            item.mixId,
                                            item.isOnline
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
                                            card.mixId,
                                            card.isOnline
                                        )
                                    },
                                    onShelfCardQuickPlay = quickPlayShelfCard,
                                    onShelfActionClick = handleShelfAction
                                )
                            }
                        }
                    }
                }

                PulseBottomTab.SEARCH -> {
                    val includeOnlineSearch = onlineCatalogState.isOnline &&
                        !onlineCatalogState.userSelectedDeviceMode
                    val mergedSearchSongs = remember(
                        includeOnlineSearch,
                        uiState.searchSongs,
                        onlineCatalogState.displayedSongs,
                        uiState.debouncedQuery
                    ) {
                        if (!includeOnlineSearch || uiState.debouncedQuery.isBlank()) {
                            uiState.searchSongs
                        } else {
                            val combined = LinkedHashMap<Long, Song>(
                                uiState.searchSongs.size + onlineCatalogState.displayedSongs.size
                            )
                            uiState.searchSongs.forEach { combined[it.id] = it }
                            onlineCatalogState.displayedSongs.forEach { combined.putIfAbsent(it.id, it) }
                            combined.values.toList()
                        }
                    }
                    val mergedSearchAlbums = remember(
                        includeOnlineSearch,
                        uiState.albums,
                        onlineCatalogState.albums,
                        uiState.debouncedQuery
                    ) {
                        if (!includeOnlineSearch || uiState.debouncedQuery.isBlank()) {
                            uiState.albums
                        } else {
                            val combined = LinkedHashMap<String, com.pulse.player.domain.model.Album>()
                            uiState.albums.forEach { combined[it.key] = it }
                            onlineCatalogState.albums.forEach { combined.putIfAbsent(it.key, it) }
                            combined.values.toList()
                        }
                    }
                    val mergedSearchArtists = remember(
                        includeOnlineSearch,
                        uiState.artists,
                        onlineCatalogState.artists,
                        uiState.debouncedQuery
                    ) {
                        if (!includeOnlineSearch || uiState.debouncedQuery.isBlank()) {
                            uiState.artists
                        } else {
                            val combined = LinkedHashMap<String, com.pulse.player.domain.model.Artist>()
                            uiState.artists.forEach { combined[it.key] = it }
                            onlineCatalogState.artists.forEach { combined.putIfAbsent(it.key, it) }
                            combined.values.toList()
                        }
                    }
                    SearchScreen(
                        searchQuery = uiState.searchQuery,
                        debouncedQuery = uiState.debouncedQuery,
                        recentSearches = uiState.recentSearches,
                        songs = mergedSearchSongs,
                        albums = mergedSearchAlbums,
                        artists = mergedSearchArtists,
                        currentSongId = activeSongId,
                        isPlaying = isCurrentlyPlaying,
                        bottomOverlayPadding = bottomOverlayPadding,
                        onSearchQueryChange = onSearchQueryChange,
                        onCommitRecentSearch = onCommitRecentSearch,
                        onRemoveRecentSearch = onRemoveRecentSearch,
                        onClearRecentSearches = onClearRecentSearches,
                        onSongClick = { song ->
                            val queue = mergedSearchSongs.ifEmpty { listOf(song) }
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
                        onDeleteSong = onRequestDeleteSong,
                        onlinePlaylists = if (includeOnlineSearch) onlineCatalogState.searchPlaylists else emptyList(),
                        isSearchingOnline = includeOnlineSearch && onlineCatalogState.isSearchingRemote,
                        onOnlinePlaylistClick = onPlayOnlinePlaylist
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
                                playlistId = playlist.id,
                                isOnline = false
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
                                albumKey = album.key,
                                isOnline = false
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
            val album = uiState.findAlbumByKey(albumKey) ?: onlineCatalogState.findAlbumByKey(albumKey)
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
            val artist = uiState.findArtistByKey(artistKey) ?: onlineCatalogState.findArtistByKey(artistKey)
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
            val collection = allCuratedMixesById[collectionId]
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

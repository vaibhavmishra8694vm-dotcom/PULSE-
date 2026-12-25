package com.pulse.player.ui.library

import android.util.Base64
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.ui.playlist.PlaylistDetailScreen
import com.pulse.player.ui.videos.VideoFolderDetailScreen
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

internal fun NavGraphBuilder.libraryDetailRoutes(
    navController: NavHostController,
    uiState: LibraryUiState,
    videosUiState: VideosUiState,
    curatedFeed: HomeCuratedFeedState,
    activeSongId: Long?,
    isCurrentlyPlaying: Boolean,
    bottomOverlayPadding: androidx.compose.ui.unit.Dp,
    useTrashDelete: Boolean,
    activeVideoQueue: List<Video>,
    onPlayAll: (List<Song>, String) -> Unit,
    onSongClick: (Song, List<Song>, String?) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onShareSong: (Song) -> Unit,
    onOpenAddToPlaylistSheet: (Song) -> Unit,
    onRequestDeleteSong: (Song) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onPlayPlaylistSong: (Playlist, Song) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onReorderPlaylistSongs: (Long, List<Long>) -> Unit,
    onRemoveSongFromPlaylist: suspend (Long, Song) -> RemovedPlaylistSong?,
    onRestoreSongToPlaylist: (RemovedPlaylistSong) -> Unit,
    onExitVideoSelectionMode: () -> Unit,
    onMarkVideoFolderSeen: (VideoFolder) -> Unit,
    onRefreshVideos: () -> Unit,
    onOpenVideoSortDialog: () -> Unit,
    onOpenVideoPlayer: (Video, List<Video>) -> Unit,
    onEnterVideoSelectionMode: (Long?) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onSelectAllVideos: (List<Video>) -> Unit,
    onToggleFavoriteVideo: (Long) -> Unit,
    onAddSelectedVideosToFavorites: (List<Video>) -> Unit,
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
    onMarkVideoSeen: (Long) -> Unit,
    onRecordVideoPlayed: (Long) -> Unit
) {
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

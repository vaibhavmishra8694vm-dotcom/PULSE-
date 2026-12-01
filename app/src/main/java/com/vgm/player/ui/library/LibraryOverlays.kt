package com.vgm.player.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.HiddenFolderItem
import com.vgm.player.domain.model.MostPlayedSongStat
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.RecentPlayRecord
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.ui.drawer.ListeningStatsScreen
import com.vgm.player.ui.drawer.RecentsScreen
import com.vgm.player.ui.equalizer.EqualizerScreen
import com.vgm.player.ui.player.NowPlayingScreen
import com.vgm.player.ui.player.QueueScreen
import com.vgm.player.ui.settings.SettingsScreen
import com.vgm.player.ui.videos.VideosUiState
import com.vgm.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.flow.StateFlow

internal enum class DrawerOverlayDestination {
    NONE,
    STATS,
    RECENTS,
    EQUALIZER,
    SETTINGS
}

@Composable
internal fun LibraryOverlays(
    uiState: LibraryUiState,
    videosUiState: VideosUiState,
    playerState: PlayerState,
    playbackPositionMsFlow: StateFlow<Long>?,
    isNowPlayingVisible: Boolean,
    isQueueVisible: Boolean,
    activeOverlay: DrawerOverlayDestination,
    isVideoTrashSupported: Boolean,
    onCloseNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
    onCloseQueue: () -> Unit,
    onSelectOverlay: (DrawerOverlayDestination) -> Unit,
    onOpenProfileEditor: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPreviousTrack: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleFavorite: (Song, (Boolean) -> Unit) -> Unit,
    onPlayQueueItem: (Long) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Long) -> RemovedQueueItem?,
    onRestoreQueueItem: (RemovedQueueItem) -> Unit,
    onClearQueue: () -> Unit,
    onLastSongExcluded: (RemovedQueueItem) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSelectAudioOutputDevice: (Int?) -> Unit,
    onLoadLyrics: suspend (Song) -> SongLyrics,
    onShowSongInfo: (Song) -> Unit,
    onShareSong: (Song) -> Unit,
    onGoToAlbum: (Song) -> Unit,
    onGoToArtist: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onClearStatusSnackbar: () -> Unit,
    onPlayStatSong: (MostPlayedSongStat) -> Unit,
    onPlayRecentRecord: (RecentPlayRecord) -> Unit,
    onClearListeningHistoryAndStats: () -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit,
    onSetAutoplaySimilarTracks: (Boolean) -> Unit,
    onSetAudioFocusAndHeadset: (Boolean) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetMinTrackDurationSeconds: (Int) -> Unit,
    onLoadDeviceFolders: () -> Unit,
    onToggleExcludedFolder: (String) -> Unit,
    onClearCacheAndRescan: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicSystemColors: (Boolean) -> Unit,
    onSetDynamicAlbumArtColors: (Boolean) -> Unit,
    onSetKeepScreenOnNowPlaying: (Boolean) -> Unit,
    onSetPrivateSession: (Boolean) -> Unit,
    onSetVideoAutoPlayNext: (Boolean) -> Unit,
    onSetVideoDecoderMode: (VideoDecoderMode) -> Unit,
    onSetVideoAspectRatioMode: (VideoAspectRatioMode) -> Unit,
    onSetVideoOrientationMode: (VideoOrientationMode) -> Unit,
    onSetVideoRememberBrightness: (Boolean) -> Unit,
    onSetVideoRememberPlaybackPosition: (Boolean) -> Unit,
    onClearAllVideoResumePositions: () -> Unit,
    onSetVideoDoubleTapSeekSeconds: (Int) -> Unit,
    onSetVideoLongPressSpeed: (Float) -> Unit,
    onSetVideoLongPressRampUp: (Boolean) -> Unit,
    onSetVideoSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onSetVideoBackgroundPlayEnabled: (Boolean) -> Unit,
    onSetVideoEnginePreference: (VideoEnginePreference) -> Unit,
    onSetVideoDeleteDirectlySkipTrash: (Boolean) -> Unit,
    onSetVideoShowNewBadgeOnFolders: (Boolean) -> Unit,
    onSetVideoAllowInsecureHttpStreams: (Boolean) -> Unit,
    onUnhideVideoFolder: (HiddenFolderItem) -> Unit
) {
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
            onClose = onCloseNowPlaying,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNextTrack,
            onPrevious = onPreviousTrack,
            onSeekTo = onSeekTo,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeatMode = onCycleRepeatMode,
            onToggleFavorite = onToggleFavorite,
            onExcludeCurrentTrack = onRemoveQueueItem,
            onRestoreQueueItem = onRestoreQueueItem,
            onLastSongExcluded = onLastSongExcluded,
            onSetSleepTimerMinutes = onSetSleepTimerMinutes,
            onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
            onCancelSleepTimer = onCancelSleepTimer,
            onSelectAudioOutputDevice = onSelectAudioOutputDevice,
            onLoadLyrics = onLoadLyrics,
            onOpenQueue = onOpenQueue,
            onShowSongInfo = onShowSongInfo,
            onShare = onShareSong,
            onGoToAlbum = onGoToAlbum,
            onGoToArtist = onGoToArtist,
            onAddToPlaylist = onAddToPlaylist,
            onDeleteSong = onDeleteSong,
            externalSnackbarMessage = if (isNowPlayingVisible && !isQueueVisible) {
                uiState.statusSnackbarMessage
            } else {
                null
            },
            onConsumeExternalSnackbar = onClearStatusSnackbar,
            dynamicAlbumArtColors = uiState.settings.dynamicAlbumArtColors,
            keepScreenOn = uiState.settings.keepScreenOnNowPlaying,
            playbackPositionMsFlow = playbackPositionMsFlow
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
            onClose = onCloseQueue,
            onPlayQueueItem = onPlayQueueItem,
            onMoveQueueItem = onMoveQueueItem,
            onRemoveQueueItem = onRemoveQueueItem,
            onRestoreQueueItem = onRestoreQueueItem,
            onClearQueue = onClearQueue,
            onAddToPlaylist = onAddToPlaylist,
            onShowSongInfo = onShowSongInfo,
            onShare = onShareSong,
            onDeleteSong = onDeleteSong,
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
            onBack = { onSelectOverlay(DrawerOverlayDestination.NONE) },
            onPlayMostPlayedSong = { stat ->
                onPlayStatSong(stat)
                onSelectOverlay(DrawerOverlayDestination.NONE)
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
            onBack = { onSelectOverlay(DrawerOverlayDestination.NONE) },
            onPlayRecent = { record ->
                onPlayRecentRecord(record)
                onSelectOverlay(DrawerOverlayDestination.NONE)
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
            onBack = { onSelectOverlay(DrawerOverlayDestination.NONE) },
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
            onBack = { onSelectOverlay(DrawerOverlayDestination.NONE) },
            onOpenProfileEditor = onOpenProfileEditor,
            onSetGaplessPlayback = onSetGaplessPlayback,
            onSetCrossfadeSeconds = onSetCrossfadeSeconds,
            onSetAutoplaySimilarTracks = onSetAutoplaySimilarTracks,
            onSetAudioFocusAndHeadset = onSetAudioFocusAndHeadset,
            onOpenEqualizer = { onSelectOverlay(DrawerOverlayDestination.EQUALIZER) },
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onSetMinTrackDurationSeconds = onSetMinTrackDurationSeconds,
            onLoadDeviceFolders = onLoadDeviceFolders,
            onToggleExcludedFolder = onToggleExcludedFolder,
            onClearCacheAndRescan = {
                onClearCacheAndRescan()
                onSelectOverlay(DrawerOverlayDestination.NONE)
            },
            onSetThemeMode = onSetThemeMode,
            onSetDynamicSystemColors = onSetDynamicSystemColors,
            onSetDynamicAlbumArtColors = onSetDynamicAlbumArtColors,
            onSetKeepScreenOnNowPlaying = onSetKeepScreenOnNowPlaying,
            onSetPrivateSession = onSetPrivateSession,
            onClearListeningHistoryAndStats = onClearListeningHistoryAndStats,
            videoPreferences = videosUiState.videoPreferences,
            hiddenVideoFolders = videosUiState.hiddenFolders,
            isVideoTrashSupported = isVideoTrashSupported,
            onSetVideoAutoPlayNext = onSetVideoAutoPlayNext,
            onToggleVideoDecoderMode = {
                onSetVideoDecoderMode(videosUiState.videoPreferences.decoderMode.toggled())
            },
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
            onUnhideVideoFolder = onUnhideVideoFolder
        )
    }
}

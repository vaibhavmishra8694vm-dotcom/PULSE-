package com.pulse.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulse.player.data.preferences.SearchHistoryRepository
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.data.preferences.SortPreferencesRepository
import com.pulse.player.data.preferences.VideoPreferencesRepository
import com.pulse.player.data.repository.ListeningHistoryRepository
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.domain.repository.PlaylistRepository
import com.pulse.player.domain.repository.SaveApiKeyResult
import com.pulse.player.domain.repository.SongRepository
import com.pulse.player.domain.repository.VideoRepository
import com.pulse.player.player.AudioPlaybackUrlGuard
import com.pulse.player.player.AudioStreamValidationOutcome
import com.pulse.player.player.PlayerController
import com.pulse.player.ui.library.LibraryScreen
import com.pulse.player.ui.library.LibraryViewModel
import com.pulse.player.ui.library.OnlineCatalogUiState
import com.pulse.player.ui.library.OnlineCatalogViewModel
import com.pulse.player.ui.library.PermissionState
import com.pulse.player.ui.library.isOnlineTrack
import com.pulse.player.ui.permission.AudioPermissionHelper
import com.pulse.player.ui.permission.PermissionDeniedScreen
import com.pulse.player.ui.permission.PermissionRationaleScreen
import com.pulse.player.ui.permission.VideoAccessLevel
import com.pulse.player.ui.permission.VideoPermissionHelper
import com.pulse.player.ui.settings.defaultOnlineProviderConfigs
import com.pulse.player.ui.theme.PulsePlayerTheme
import com.pulse.player.ui.videos.VideoPermissionState
import com.pulse.player.ui.videos.VideosUiState
import com.pulse.player.ui.videos.VideosViewModel
import com.pulse.player.ui.videos.rememberVideoFileActionController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun PulsePlayerRoot(
    songRepository: SongRepository,
    sortPreferencesRepository: SortPreferencesRepository,
    playerController: PlayerController,
    settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    listeningHistoryRepository: ListeningHistoryRepository? = null,
    searchHistoryRepository: SearchHistoryRepository? = null,
    playlistRepository: PlaylistRepository? = null,
    videoRepository: VideoRepository? = null,
    videoPreferencesRepository: VideoPreferencesRepository? = null,
    networkConnectivityRepository: NetworkConnectivityRepository? = null,
    onlineApiKeyRepository: OnlineApiKeyRepository? = null,
    onlineMusicRepository: OnlineMusicRepository? = null,
    resumeBackgroundVideoNonce: Int = 0,
    onInitialLoadCompleteChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val initialGranted = AudioPermissionHelper.hasAudioPermission(context)

    val viewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.provideFactory(
            songRepository = songRepository,
            sortPreferencesRepository = sortPreferencesRepository,
            playerController = playerController,
            settingsPreferencesRepository = settingsPreferencesRepository,
            listeningHistoryRepository = listeningHistoryRepository,
            searchHistoryRepository = searchHistoryRepository,
            playlistRepository = playlistRepository,
            initialPermissionGranted = initialGranted
        )
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    val videosViewModel: VideosViewModel? = if (videoRepository != null && videoPreferencesRepository != null) {
        viewModel(
            factory = VideosViewModel.provideFactory(
                videoRepository = videoRepository,
                videoPreferencesRepository = videoPreferencesRepository
            )
        )
    } else {
        null
    }
    val videosUiState by (videosViewModel?.uiState?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(VideosUiState()) })
    val onlineCatalogViewModel: OnlineCatalogViewModel? =
        if (onlineMusicRepository != null && networkConnectivityRepository != null) {
            viewModel(
                factory = OnlineCatalogViewModel.provideFactory(
                    onlineMusicRepository = onlineMusicRepository,
                    networkConnectivityRepository = networkConnectivityRepository,
                    onlineApiKeyRepository = onlineApiKeyRepository
                )
            )
        } else {
            null
        }
    val isOnline by (networkConnectivityRepository?.isOnline?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) })
    val onlineCatalogState by (onlineCatalogViewModel?.uiState?.collectAsStateWithLifecycle()
        ?: remember(isOnline) { mutableStateOf(OnlineCatalogUiState(isOnline = isOnline)) })
    val onlineProviderConfigs by (onlineApiKeyRepository?.providerConfigs?.collectAsStateWithLifecycle(
        initialValue = defaultOnlineProviderConfigs()
    ) ?: remember { mutableStateOf(defaultOnlineProviderConfigs()) })
    val rootScope = rememberCoroutineScope()
    var activeOnlinePlaybackJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            activeOnlinePlaybackJob?.cancel()
            activeOnlinePlaybackJob = null
        }
    }
    val onlineValidationErrorMessage: (Song?) -> String = { candidate ->
        val outcome = candidate?.let { AudioPlaybackUrlGuard.validateForPlayback(it) }
        val resId = if (outcome is AudioStreamValidationOutcome.Rejected) {
            AudioPlaybackUrlGuard.validationErrorMessageRes(outcome.reason)
        } else {
            R.string.online_stream_invalid_error
        }
        context.getString(resId)
    }

    LaunchedEffect(uiState.sortOption) {
        onlineCatalogViewModel?.onSortOptionChange(uiState.sortOption)
    }

    LaunchedEffect(uiState.hasCompletedInitialLoad, uiState.songs.isNotEmpty()) {
        onInitialLoadCompleteChanged(uiState.hasCompletedInitialLoad || uiState.songs.isNotEmpty())
    }

    var hasDrawnFirstFrame by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        hasDrawnFirstFrame = true
        viewModel.startDeferredStartupWorkIfNeeded()
    }

    var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onPermissionResult(isGranted)
    }

    val videoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val accessLevel = VideoPermissionHelper.getVideoAccessLevel(context)
        videosViewModel?.onPermissionResult(
            granted = accessLevel != VideoAccessLevel.NONE,
            isPartialAccess = accessLevel == VideoAccessLevel.PARTIAL
        )
    }

    val videoFileActionController = rememberVideoFileActionController(
        onVideosDeleted = { deletedIds, successMsg ->
            videosViewModel?.onVideosDeletedFromDevice(deletedIds, successMsg)
        },
        onVideosTrashed = { trashedIds, successMsg ->
            videosViewModel?.onVideosMovedToTrash(trashedIds, successMsg)
        },
        onTrashedVideosRestored = { restoredIds, successMsg ->
            videosViewModel?.onTrashedVideosRestored(restoredIds, successMsg)
        },
        onTrashedVideosDeletedPermanently = { deletedIds, successMsg ->
            videosViewModel?.onTrashedVideosDeletedPermanently(deletedIds, successMsg)
        },
        onVideoRenamed = { videoId, newTitle, newDisplayName, successMsg ->
            videosViewModel?.onVideoRenamedOnDevice(videoId, newTitle, newDisplayName, successMsg)
        },
        onActionFailed = { errorMsg ->
            videosViewModel?.onVideoActionMessage(errorMsg)
        }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Playback continues regardless of notification permission outcome
    }

    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasRequestedNotificationPermission &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            hasRequestedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val handleDeleteSongConfirmed = rememberAudioDeleteHandler(
        context = context,
        viewModel = viewModel
    )

    // Re-check audio & video permissions when returning from system Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val currentlyGranted = AudioPermissionHelper.hasAudioPermission(context)
        viewModel.syncPermissionStatus(currentlyGranted)
        val videoAccessLevel = VideoPermissionHelper.getVideoAccessLevel(context)
        videosViewModel?.syncPermissionStatus(
            currentlyGranted = videoAccessLevel != VideoAccessLevel.NONE,
            isPartialAccess = videoAccessLevel == VideoAccessLevel.PARTIAL
        )
    }

    // Persist playback index and position when app goes to background
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.persistPlaybackState()
    }

    PulsePlayerMediaStoreObservers(
        context = context,
        lifecycleOwner = lifecycleOwner,
        isAudioPermissionGranted = uiState.permissionState == PermissionState.GRANTED,
        isVideoPermissionGranted = videosUiState.permissionState == VideoPermissionState.GRANTED,
        hasDrawnFirstFrame = hasDrawnFirstFrame,
        viewModel = viewModel,
        videosViewModel = videosViewModel
    )

    // Lifecycle-aware 500ms position ticker: runs only while playing and UI is STARTED
    LaunchedEffect(lifecycleOwner, playerState.isPlaying) {
        if (playerState.isPlaying) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    viewModel.refreshPlaybackPosition()
                    delay(500L)
                }
            }
        }
    }

    PulsePlayerTheme(
        themeMode = uiState.settings.themeMode,
        dynamicColor = uiState.settings.dynamicSystemColors
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            when (uiState.permissionState) {
                PermissionState.RATIONALE -> {
                    PermissionRationaleScreen(
                        onRequestPermission = {
                            audioPermissionLauncher.launch(AudioPermissionHelper.getRequiredAudioPermission())
                        },
                        modifier = modifier.safeDrawingPadding()
                    )
                }

                PermissionState.DENIED -> {
                    PermissionDeniedScreen(
                        onOpenSettings = {
                            AudioPermissionHelper.openAppSettings(context)
                        },
                        onRetryPermission = {
                            audioPermissionLauncher.launch(AudioPermissionHelper.getRequiredAudioPermission())
                        },
                        modifier = modifier.safeDrawingPadding()
                    )
                }

                PermissionState.GRANTED -> {
                    LibraryScreen(
                        uiState = uiState,
                        playerState = playerState,
                        playbackPositionMsFlow = viewModel.playbackPositionMs,
                        onRefresh = {
                            viewModel.rescanLibrary(
                                showFeedbackSnackbar = false,
                                scanErrorMessage = context.getString(R.string.error_scan_audio_failed)
                            )
                        },
                        onRefreshWithFeedback = {
                            viewModel.rescanLibrary(
                                showFeedbackSnackbar = true,
                                scannedCountMessage = { count ->
                                    context.resources.getQuantityString(
                                        R.plurals.scanned_tracks_count,
                                        count,
                                        count
                                    )
                                },
                                scanErrorMessage = context.getString(R.string.error_scan_audio_failed)
                            )
                        },
                        onOpenSearch = viewModel::onOpenSearch,
                        onCloseSearch = {
                            viewModel.onCloseSearch()
                            onlineCatalogViewModel?.onSearchQueryChange("")
                        },
                        onSearchQueryChange = { query ->
                            viewModel.onSearchQueryChange(query)
                            onlineCatalogViewModel?.onSearchQueryChange(query)
                        },
                        onCommitRecentSearch = viewModel::onCommitRecentSearch,
                        onRemoveRecentSearch = viewModel::onRemoveRecentSearch,
                        onClearRecentSearches = viewModel::onClearRecentSearches,
                        onSortOptionChange = { option ->
                            viewModel.onSortOptionChange(option)
                            onlineCatalogViewModel?.onSortOptionChange(option)
                        },
                        onToggleFavoritesFilter = viewModel::onToggleFavoritesFilter,
                        onToggleFavorite = viewModel::onToggleFavorite,
                        onSongClick = { song, queue, source ->
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            if (!song.isOnlineTrack) {
                                viewModel.onSongClick(song, queue, source)
                            } else {
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val validatedSong = onlineCatalogViewModel?.resolveValidatedSongForPlayback(song)
                                        ?: (AudioPlaybackUrlGuard.validateForPlayback(song) as? AudioStreamValidationOutcome.Valid)?.song
                                    if (validatedSong == null) {
                                        viewModel.onShowStatusMessage(onlineValidationErrorMessage(song))
                                        return@launch
                                    }
                                    val safeQueue = (onlineCatalogViewModel?.filterSafePlaybackQueue(queue)
                                        ?: AudioPlaybackUrlGuard.filterPlayableQueue(queue))
                                        .map { if (it.id == validatedSong.id) validatedSong else it }
                                        .ifEmpty { listOf(validatedSong) }
                                    viewModel.onSongClick(validatedSong, safeQueue, source)
                                }
                            }
                        },
                        onPlayAll = { songs, source ->
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            val hasOnline = songs.any { it.isOnlineTrack }
                            if (!hasOnline) {
                                viewModel.onPlayAll(songs, source)
                            } else {
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val safeQueue = onlineCatalogViewModel?.filterSafePlaybackQueue(songs)
                                        ?: AudioPlaybackUrlGuard.filterPlayableQueue(songs)
                                    val first = safeQueue.firstOrNull()
                                    val validatedFirst = first?.let {
                                        onlineCatalogViewModel?.resolveValidatedSongForPlayback(it)
                                            ?: (AudioPlaybackUrlGuard.validateForPlayback(it) as? AudioStreamValidationOutcome.Valid)?.song
                                    }
                                    if (validatedFirst == null) {
                                        viewModel.onShowStatusMessage(onlineValidationErrorMessage(first ?: songs.firstOrNull()))
                                        return@launch
                                    }
                                    val finalQueue = safeQueue.map {
                                        if (it.id == validatedFirst.id) validatedFirst else it
                                    }
                                    viewModel.onPlayAll(finalQueue, source)
                                }
                            }
                        },
                        onShuffleAll = {
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            viewModel.onShuffleAll()
                        },
                        onPlayNext = { song ->
                            if (!song.isOnlineTrack) {
                                viewModel.onPlayNext(song)
                            } else {
                                activeOnlinePlaybackJob?.cancel()
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val validated = onlineCatalogViewModel?.resolveValidatedSongForPlayback(song)
                                        ?: (AudioPlaybackUrlGuard.validateForPlayback(song) as? AudioStreamValidationOutcome.Valid)?.song
                                    if (validated != null) {
                                        viewModel.onPlayNext(validated)
                                    } else {
                                        viewModel.onShowStatusMessage(onlineValidationErrorMessage(song))
                                    }
                                }
                            }
                        },
                        onAddToQueue = { song ->
                            if (!song.isOnlineTrack) {
                                viewModel.onAddToQueue(song)
                            } else {
                                activeOnlinePlaybackJob?.cancel()
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val validated = onlineCatalogViewModel?.resolveValidatedSongForPlayback(song)
                                        ?: (AudioPlaybackUrlGuard.validateForPlayback(song) as? AudioStreamValidationOutcome.Valid)?.song
                                    if (validated != null) {
                                        viewModel.onAddToQueue(validated)
                                    } else {
                                        viewModel.onShowStatusMessage(onlineValidationErrorMessage(song))
                                    }
                                }
                            }
                        },
                        onShowSongInfo = viewModel::onShowSongInfo,
                        onDismissSongInfo = viewModel::onDismissSongInfo,
                        onClearQueueFeedback = viewModel::onClearQueueFeedback,
                        onClearStatusSnackbar = viewModel::onClearStatusSnackbar,
                        onTogglePlayPause = viewModel::onTogglePlayPause,
                        onNextTrack = viewModel::onNextTrack,
                        onPreviousTrack = viewModel::onPreviousTrack,
                        onSeekTo = viewModel::onSeekTo,
                        onToggleShuffle = viewModel::onToggleShuffle,
                        onCycleRepeatMode = viewModel::onCycleRepeatMode,
                        onPlayQueueItem = viewModel::onPlayQueueItem,
                        onMoveQueueItem = viewModel::onMoveQueueItem,
                        onRemoveQueueItem = viewModel::onRemoveQueueItem,
                        onRestoreQueueItem = viewModel::onRestoreQueueItem,
                        onClearQueue = viewModel::onClearQueue,
                        onSetSleepTimerMinutes = viewModel::onSetSleepTimerMinutes,
                        onSetSleepTimerEndOfTrack = viewModel::onSetSleepTimerEndOfTrack,
                        onCancelSleepTimer = viewModel::onCancelSleepTimer,
                        onSelectAudioOutputDevice = viewModel::onSelectAudioOutputDevice,
                        onDismissPlaybackError = viewModel::clearPlaybackError,
                        onUpdateProfile = { name, accentIdx ->
                            viewModel.onUpdateDisplayName(name)
                            viewModel.onUpdateAvatarAccent(accentIdx)
                        },
                        onSetGaplessPlayback = viewModel::onSetGaplessPlayback,
                        onSetCrossfadeSeconds = viewModel::onSetCrossfadeSeconds,
                        onSetAutoplaySimilarTracks = viewModel::onSetAutoplaySimilarTracks,
                        onSetAudioFocusAndHeadset = viewModel::onSetAudioFocusAndHeadset,
                        onSetPlaybackSpeed = viewModel::onSetPlaybackSpeed,
                        onSetMinTrackDurationSeconds = viewModel::onSetMinTrackDurationSeconds,
                        onLoadDeviceFolders = viewModel::onLoadDeviceFolders,
                        onToggleExcludedFolder = viewModel::onToggleExcludedFolder,
                        onClearCacheAndRescan = {
                            viewModel.onClearCacheAndRescan(
                                foundCountMessage = { count ->
                                    context.resources.getQuantityString(
                                        R.plurals.cache_cleared_found_tracks,
                                        count,
                                        count
                                    )
                                },
                                rescanErrorMessage = context.getString(R.string.error_rescan_library_failed)
                            )
                        },
                        onSetThemeMode = viewModel::onSetThemeMode,
                        onSetDynamicSystemColors = viewModel::onSetDynamicSystemColors,
                        onSetDynamicAlbumArtColors = viewModel::onSetDynamicAlbumArtColors,
                        onSetKeepScreenOnNowPlaying = viewModel::onSetKeepScreenOnNowPlaying,
                        onSetPrivateSession = viewModel::onSetPrivateSession,
                        onSetEqualizerEnabled = viewModel::onSetEqualizerEnabled,
                        onSelectEqualizerPreset = viewModel::onSelectEqualizerPreset,
                        onSetEqualizerBandLevel = viewModel::onSetEqualizerBandLevel,
                        onSetBassBoostStrength = viewModel::onSetBassBoostStrength,
                        onClearListeningHistoryAndStats = {
                            viewModel.onClearListeningHistoryAndStats(
                                clearedMessage = context.getString(R.string.history_cleared_snackbar)
                            )
                        },
                        onResetAllSettings = {
                            viewModel.onResetAllSettings(
                                feedbackMessage = context.getString(R.string.settings_reset_done_snackbar)
                            )
                            videosViewModel?.onResetAllVideoSettings()
                        },
                        onPlayRecentRecord = { record ->
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            if (record.songId >= 0L) {
                                viewModel.onPlayRecentRecord(record)
                            } else {
                                val candidate = Song(
                                    id = record.songId,
                                    title = record.title,
                                    artist = record.artist,
                                    album = record.album,
                                    durationMs = record.durationMs,
                                    albumArtUri = record.albumArtUri,
                                    contentUri = record.contentUri
                                )
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val validated = onlineCatalogViewModel?.resolveValidatedSongForPlayback(candidate)
                                        ?: (AudioPlaybackUrlGuard.validateForPlayback(candidate) as? AudioStreamValidationOutcome.Valid)?.song
                                    if (validated != null) {
                                        val queue = onlineCatalogState.allOnlineSongs
                                            .ifEmpty { listOf(validated) }
                                            .let { q -> if (q.any { it.id == validated.id }) q else listOf(validated) + q }
                                        viewModel.onSongClick(validated, queue, "Recents")
                                    } else {
                                        viewModel.onShowStatusMessage(onlineValidationErrorMessage(candidate))
                                    }
                                }
                            }
                        },
                        onPlayStatSong = viewModel::onPlayStatSong,
                        onCreatePlaylist = { name ->
                            viewModel.onCreatePlaylist(name) { created ->
                                context.getString(R.string.playlist_created_snackbar, created)
                            }
                        },
                        onRenamePlaylist = { playlistId, newName ->
                            viewModel.onRenamePlaylist(playlistId, newName) { renamed ->
                                context.getString(R.string.playlist_renamed_snackbar, renamed)
                            }
                        },
                        onDeletePlaylist = { playlist ->
                            viewModel.onDeletePlaylist(playlist) { deleted ->
                                context.getString(R.string.playlist_deleted_snackbar, deleted)
                            }
                        },
                        onAddSongToPlaylist = { playlistId, song ->
                            viewModel.onAddSongToPlaylist(
                                playlistId = playlistId,
                                song = song,
                                addedMessage = { plName ->
                                    context.getString(R.string.playlist_added_snackbar, plName)
                                },
                                alreadyExistsMessage = { plName ->
                                    context.getString(R.string.playlist_already_exists_snackbar, plName)
                                }
                            )
                        },
                        onCreatePlaylistAndAddSong = { name, song ->
                            viewModel.onCreatePlaylistAndAddSong(name, song) { plName ->
                                context.getString(R.string.playlist_added_snackbar, plName)
                            }
                        },
                        onReorderPlaylistSongs = viewModel::onReorderPlaylistSongs,
                        onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                        onRestoreSongToPlaylist = viewModel::onRestoreSongToPlaylist,
                        onPlayPlaylist = { playlist, shuffle ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.onPlayPlaylist(playlist, shuffle)
                        },
                        onPlayPlaylistSong = { playlist, song ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.onPlayPlaylistSong(playlist, song)
                        },
                        onDeleteSongConfirmed = handleDeleteSongConfirmed,
                        videosUiState = videosUiState,
                        isVideoTrashSupported = videoFileActionController.isTrashSupported,
                        onVideosTabOpened = {
                            val videoAccessLevel = VideoPermissionHelper.getVideoAccessLevel(context)
                            videosViewModel?.onVideosTabOpened(
                                hasPermission = videoAccessLevel != VideoAccessLevel.NONE,
                                isPartialAccess = videoAccessLevel == VideoAccessLevel.PARTIAL
                            )
                        },
                        onRequestVideoPermission = {
                            videoPermissionLauncher.launch(VideoPermissionHelper.getRequiredVideoPermissions())
                        },
                        onOpenAppSettings = {
                            AudioPermissionHelper.openAppSettings(context)
                        },
                        onSelectVideoPill = { pill -> videosViewModel?.onSelectPill(pill) },
                        onOpenVideoSearch = { videosViewModel?.onOpenSearch() },
                        onCloseVideoSearch = { videosViewModel?.onCloseSearch() },
                        onVideoSearchQueryChange = { q -> videosViewModel?.onSearchQueryChange(q) },
                        onSetVideoSortPreference = { pref -> videosViewModel?.onSetSortPreference(pref) },
                        onRefreshVideos = { videosViewModel?.rescanVideos() },
                        onRefreshVideosWithFeedback = {
                            videosViewModel?.rescanVideos(
                                countFeedbackProvider = { count ->
                                    context.resources.getQuantityString(
                                        R.plurals.videos_refreshed_found_count,
                                        count,
                                        count
                                    )
                                }
                            )
                        },
                        onHideVideoFolder = { folder ->
                            videosViewModel?.onHideFolder(
                                folder = folder,
                                feedbackMessage = context.getString(R.string.videos_folder_hidden_snackbar, folder.name)
                            )
                        },
                        onUnhideVideoFolder = { hiddenFolder ->
                            videosViewModel?.onUnhideFolder(
                                folderKey = hiddenFolder.folderKey,
                                feedbackMessage = context.getString(
                                    R.string.settings_video_unhidden_snackbar,
                                    hiddenFolder.displayName
                                )
                            )
                        },
                        onMarkVideoFolderSeen = { folder -> videosViewModel?.onMarkFolderSeen(folder) },
                        onMarkVideoSeen = { id -> videosViewModel?.onMarkVideoSeen(id) },
                        onRecordVideoPlayed = { id -> videosViewModel?.onRecordVideoPlayed(id) },
                        onRemoveVideoFromHistory = { video ->
                            videosViewModel?.onRemoveFromHistory(
                                videoId = video.id,
                                feedbackMessage = context.getString(R.string.videos_recent_removed_history_snackbar)
                            )
                        },
                        onClearVideoWatchHistory = {
                            videosViewModel?.onClearWatchHistory(
                                feedbackMessage = context.getString(R.string.videos_recent_history_cleared_snackbar)
                            )
                        },
                        onEnterVideoSelectionMode = { id -> videosViewModel?.onEnterSelectionMode(id) },
                        onToggleVideoSelection = { id -> videosViewModel?.onToggleVideoSelection(id) },
                        onSelectAllVideos = { scopeVideos -> videosViewModel?.onSelectAllVideos(scopeVideos) },
                        onExitVideoSelectionMode = { videosViewModel?.onExitSelectionMode() },
                        onAddSelectedVideosToFavorites = { selectedVideos ->
                            val count = selectedVideos.size.coerceAtLeast(1)
                            val msg = context.resources.getQuantityString(
                                R.plurals.videos_selected_favorites_added,
                                count,
                                count
                            )
                            videosViewModel?.onAddVideosToFavorites(
                                videoIds = selectedVideos.map { it.id },
                                feedbackMessage = msg
                            )
                        },
                        onEnterTrashSelectionMode = { id -> videosViewModel?.onEnterTrashSelectionMode(id) },
                        onToggleTrashSelection = { id -> videosViewModel?.onToggleTrashedVideoSelection(id) },
                        onSelectAllTrashedVideos = { videosViewModel?.onSelectAllTrashedVideos() },
                        onExitTrashSelectionMode = { videosViewModel?.onExitTrashSelectionMode() },
                        onRestoreTrashedVideos = { items ->
                            videoFileActionController.restoreTrashedVideos(items)
                        },
                        onDeleteTrashedVideosForever = { items ->
                            videoFileActionController.deleteTrashedVideosPermanently(items)
                        },
                        onSaveNetworkStream = { url, title ->
                            videosViewModel?.onSaveNetworkStream(url = url, title = title)
                        },
                        onRenameNetworkStream = { url, newTitle ->
                            videosViewModel?.onRenameNetworkStream(
                                url = url,
                                newTitle = newTitle,
                                feedbackMessage = context.getString(R.string.videos_network_renamed_snackbar)
                            )
                        },
                        onDeleteNetworkStream = { url ->
                            videosViewModel?.onDeleteNetworkStream(
                                url = url,
                                feedbackMessage = context.getString(R.string.videos_network_deleted_snackbar)
                            )
                        },
                        onClearNetworkStreams = {
                            videosViewModel?.onClearNetworkStreams(
                                feedbackMessage = context.getString(R.string.videos_network_cleared_snackbar)
                            )
                        },
                        onShowVideoMessage = { msg -> videosViewModel?.onVideoActionMessage(msg) },
                        onRenameVideoConfirmed = { video, newName ->
                            videoFileActionController.renameVideo(video, newName)
                        },
                        onDeleteVideosConfirmed = { targets ->
                            videoFileActionController.deleteVideos(targets)
                        },
                        onTrashVideosRequested = { targets ->
                            videoFileActionController.trashVideos(targets)
                        },
                        onClearVideoSnackbar = { videosViewModel?.onClearSnackbarMessage() },
                        onPauseMusicPlayer = viewModel::pauseMusicPlayback,
                        onSaveVideoWatchProgress = { videoId, posMs ->
                            videosViewModel?.saveWatchProgress(videoId, posMs)
                        },
                        onLoadVideoWatchProgress = { videoId ->
                            videosViewModel?.loadWatchProgress(videoId) ?: 0L
                        },
                        onSetVideoDecoderMode = { mode -> videosViewModel?.onSetDecoderMode(mode) },
                        onSetVideoAspectRatioMode = { mode -> videosViewModel?.onSetAspectRatioMode(mode) },
                        onSetVideoOrientationMode = { mode -> videosViewModel?.onSetOrientationMode(mode) },
                        onSetVideoRepeatMode = { mode -> videosViewModel?.onSetRepeatMode(mode) },
                        onSetVideoAutoPlayNext = { enabled -> videosViewModel?.onSetAutoPlayNext(enabled) },
                        onSetVideoNightModeEnabled = { enabled -> videosViewModel?.onSetNightModeEnabled(enabled) },
                        onSetVideoNightModeStrength = { strength -> videosViewModel?.onSetNightModeStrength(strength) },
                        onSetVideoRememberBrightness = { enabled -> videosViewModel?.onSetRememberBrightness(enabled) },
                        onSetVideoRememberPlaybackPosition = { enabled ->
                            videosViewModel?.onSetRememberPlaybackPosition(enabled)
                        },
                        onClearAllVideoResumePositions = {
                            videosViewModel?.onClearAllResumePositions(
                                successMessage = context.getString(R.string.settings_video_clear_resume_done_snackbar)
                            )
                        },
                        onSetVideoSavedBrightness = { brightness -> videosViewModel?.onSetSavedBrightness(brightness) },
                        onSetVideoDoubleTapSeekSeconds = { sec -> videosViewModel?.onSetDoubleTapSeekSeconds(sec) },
                        onSetVideoLongPressSpeed = { speed -> videosViewModel?.onSetLongPressSpeed(speed) },
                        onSetVideoLongPressRampUp = { enabled -> videosViewModel?.onSetLongPressRampUp(enabled) },
                        onSetVideoBackgroundPlayEnabled = { enabled -> videosViewModel?.onSetBackgroundPlayEnabled(enabled) },
                        onSetVideoEnginePreference = { pref -> videosViewModel?.onSetEnginePreference(pref) },
                        onSetVideoSubtitleStyle = { style -> videosViewModel?.onSetSubtitleStyle(style) },
                        onSetVideoDeleteDirectlySkipTrash = { enabled ->
                            videosViewModel?.onSetDeleteDirectlySkipTrash(enabled)
                        },
                        onSetVideoShowNewBadgeOnFolders = { enabled ->
                            videosViewModel?.onSetShowNewBadgeOnFolders(enabled)
                        },
                        onSetVideoAllowInsecureHttpStreams = { enabled ->
                            videosViewModel?.onSetAllowInsecureHttpStreams(enabled)
                        },
                        onToggleFavoriteVideo = { vid -> videosViewModel?.onToggleFavoriteVideo(vid) },
                        onLoadVideoTrackPrefs = { vid -> videosViewModel?.loadTrackPrefs(vid) },
                        onSaveVideoTrackPrefs = { prefs -> videosViewModel?.saveTrackPrefs(prefs) },
                        resumeBackgroundVideoNonce = resumeBackgroundVideoNonce,
                        onlineProviderConfigs = onlineProviderConfigs,
                        isOnline = isOnline,
                        onSaveOnlineApiKey = { source, rawKey ->
                            onlineApiKeyRepository?.saveApiKey(source, rawKey) ?: SaveApiKeyResult.Saved
                        },
                        onClearOnlineApiKey = { source ->
                            onlineApiKeyRepository?.clearApiKey(source)
                        },
                        onTestOnlineProviderConnection = { source, rawBaseUrl ->
                            onlineMusicRepository?.testProviderConnection(source, rawBaseUrl)
                                ?: OnlineConnectionTestResult.Failure("Online repository unavailable")
                        },
                        onlineCatalogState = onlineCatalogState,
                        onSelectHomePill = { clickedPill ->
                            onlineCatalogViewModel?.onPillSelected(clickedPill) ?: clickedPill
                        },
                        onRefreshOnline = { onlineCatalogViewModel?.refresh() },
                        onRetryOnline = { onlineCatalogViewModel?.retry() },
                        onShuffleOnline = {
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            val sourceList = onlineCatalogState.displayedSongs
                                .ifEmpty { onlineCatalogState.allOnlineSongs }
                            if (sourceList.isNotEmpty()) {
                                activeOnlinePlaybackJob = rootScope.launch {
                                    val safeQueue = (onlineCatalogViewModel?.filterSafePlaybackQueue(sourceList)
                                        ?: AudioPlaybackUrlGuard.filterPlayableQueue(sourceList))
                                        .shuffled()
                                    val first = safeQueue.firstOrNull()
                                    val validatedFirst = first?.let {
                                        onlineCatalogViewModel?.resolveValidatedSongForPlayback(it)
                                            ?: (AudioPlaybackUrlGuard.validateForPlayback(it) as? AudioStreamValidationOutcome.Valid)?.song
                                    }
                                    if (validatedFirst == null) {
                                        viewModel.onShowStatusMessage(
                                            onlineValidationErrorMessage(first ?: sourceList.firstOrNull())
                                        )
                                        return@launch
                                    }
                                    val finalQueue = safeQueue.map {
                                        if (it.id == validatedFirst.id) validatedFirst else it
                                    }
                                    viewModel.onSongClick(
                                        song = validatedFirst,
                                        queue = finalQueue,
                                        playbackSource = context.getString(R.string.playback_source_online)
                                    )
                                }
                            }
                        },
                        onPlayOnlinePlaylist = { playlist ->
                            requestNotificationPermissionIfNeeded()
                            activeOnlinePlaybackJob?.cancel()
                            activeOnlinePlaybackJob = rootScope.launch {
                                val tracks = onlineCatalogViewModel?.loadPlaylistSongs(playlist).orEmpty()
                                val safeQueue = onlineCatalogViewModel?.filterSafePlaybackQueue(tracks)
                                    ?: AudioPlaybackUrlGuard.filterPlayableQueue(tracks)
                                val first = safeQueue.firstOrNull()
                                val validatedFirst = first?.let {
                                    onlineCatalogViewModel?.resolveValidatedSongForPlayback(it)
                                        ?: (AudioPlaybackUrlGuard.validateForPlayback(it) as? AudioStreamValidationOutcome.Valid)?.song
                                }
                                if (validatedFirst == null) {
                                    viewModel.onShowStatusMessage(
                                        context.getString(R.string.online_fallback_empty_message)
                                    )
                                    return@launch
                                }
                                val finalQueue = safeQueue.map {
                                    if (it.id == validatedFirst.id) validatedFirst else it
                                }
                                viewModel.onPlayAll(finalQueue, playlist.title)
                            }
                        },
                        modifier = modifier
                    )
                }
            }
        }
    }
}

package com.vgm.player

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vgm.player.data.lyrics.LocalLyricsLoader
import com.vgm.player.data.preferences.SearchHistoryRepository
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.preferences.SortPreferencesRepository
import com.vgm.player.data.preferences.VideoPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.data.scanner.DeleteAudioOutcome
import com.vgm.player.data.scanner.DeviceAudioDeleter
import com.vgm.player.data.scanner.MediaStoreAudioObserver
import com.vgm.player.data.scanner.MediaStoreVideoObserver
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.repository.PlaylistRepository
import com.vgm.player.domain.repository.SongRepository
import com.vgm.player.domain.repository.VideoRepository
import com.vgm.player.player.PlayerController
import com.vgm.player.player.VideoBackgroundSessionBridge
import com.vgm.player.ui.library.LibraryScreen
import com.vgm.player.ui.library.LibraryViewModel
import com.vgm.player.ui.library.PermissionState
import com.vgm.player.ui.permission.AudioPermissionHelper
import com.vgm.player.ui.permission.PermissionDeniedScreen
import com.vgm.player.ui.permission.PermissionRationaleScreen
import com.vgm.player.ui.permission.VideoAccessLevel
import com.vgm.player.ui.permission.VideoPermissionHelper
import com.vgm.player.ui.theme.VgmPlayerTheme
import com.vgm.player.ui.videos.VideoPermissionState
import com.vgm.player.ui.videos.VideosUiState
import com.vgm.player.ui.videos.VideosViewModel
import com.vgm.player.ui.videos.player.VideoPipController
import com.vgm.player.ui.videos.rememberVideoFileActionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SPLASH_SAFETY_TIMEOUT_MS = 1500L

class MainActivity : ComponentActivity() {

    private var resumeBackgroundVideoNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, false) == true) {
            resumeBackgroundVideoNonce++
        }

        var isInitialLoadComplete by mutableStateOf(false)
        var hasSplashTimedOut by mutableStateOf(false)
        val splashStartUptimeMs = SystemClock.uptimeMillis()

        splashScreen.setKeepOnScreenCondition {
            val timedOut = hasSplashTimedOut ||
                (SystemClock.uptimeMillis() - splashStartUptimeMs) >= SPLASH_SAFETY_TIMEOUT_MS
            !isInitialLoadComplete && !timedOut
        }

        lifecycleScope.launch {
            delay(SPLASH_SAFETY_TIMEOUT_MS)
            hasSplashTimedOut = true
        }

        val appContainer = (application as VgmPlayerApp).container

        setContent {
            VgmPlayerRoot(
                songRepository = appContainer.songRepository,
                sortPreferencesRepository = appContainer.sortPreferencesRepository,
                playerController = appContainer.playerController,
                lyricsLoader = appContainer.localLyricsLoader,
                settingsPreferencesRepository = appContainer.settingsPreferencesRepository,
                listeningHistoryRepository = appContainer.listeningHistoryRepository,
                searchHistoryRepository = appContainer.searchHistoryRepository,
                playlistRepository = appContainer.playlistRepository,
                videoRepository = appContainer.videoRepository,
                videoPreferencesRepository = appContainer.videoPreferencesRepository,
                resumeBackgroundVideoNonce = resumeBackgroundVideoNonce,
                onInitialLoadCompleteChanged = { complete ->
                    isInitialLoadComplete = complete
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, false)) {
            resumeBackgroundVideoNonce++
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        VideoPipController.onPipModeChanged(isInPictureInPictureMode)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        VideoPipController.onUserLeaveHint(this)
    }
}

@Composable
fun VgmPlayerRoot(
    songRepository: SongRepository,
    sortPreferencesRepository: SortPreferencesRepository,
    playerController: PlayerController,
    lyricsLoader: LocalLyricsLoader? = null,
    settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    listeningHistoryRepository: ListeningHistoryRepository? = null,
    searchHistoryRepository: SearchHistoryRepository? = null,
    playlistRepository: PlaylistRepository? = null,
    videoRepository: VideoRepository? = null,
    videoPreferencesRepository: VideoPreferencesRepository? = null,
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
            lyricsLoader = lyricsLoader,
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

    val deleteScope = rememberCoroutineScope()
    val deviceAudioDeleter = remember(context) { DeviceAudioDeleter(context.applicationContext) }
    var pendingConsentDeleteSong by remember { mutableStateOf<Song?>(null) }
    var retryDeleteAfterConsent by remember { mutableStateOf(false) }
    var pendingWritePermissionSong by remember { mutableStateOf<Song?>(null) }

    val deleteIntentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val targetSong = pendingConsentDeleteSong
        val shouldRetry = retryDeleteAfterConsent
        pendingConsentDeleteSong = null
        retryDeleteAfterConsent = false
        if (targetSong == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
            return@rememberLauncherForActivityResult
        }

        if (shouldRetry) {
            deleteScope.launch {
                val deleted = withContext(Dispatchers.IO) {
                    deviceAudioDeleter.retryDeleteAfterConsent(targetSong)
                }
                if (deleted) {
                    viewModel.onSongDeletedFromDevice(
                        song = targetSong,
                        successMessage = context.getString(R.string.song_deleted_snackbar)
                    )
                } else {
                    viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
                }
            }
        } else {
            viewModel.onSongDeletedFromDevice(
                song = targetSong,
                successMessage = context.getString(R.string.song_deleted_snackbar)
            )
        }
    }

    val writeStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val targetSong = pendingWritePermissionSong
        pendingWritePermissionSong = null
        if (targetSong == null) return@rememberLauncherForActivityResult

        if (!granted) {
            viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
            return@rememberLauncherForActivityResult
        }

        deleteScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                deviceAudioDeleter.attemptDelete(targetSong)
            }
            if (outcome is DeleteAudioOutcome.Deleted) {
                viewModel.onSongDeletedFromDevice(
                    song = targetSong,
                    successMessage = context.getString(R.string.song_deleted_snackbar)
                )
            } else {
                viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
            }
        }
    }

    val handleDeleteSongConfirmed: (Song) -> Unit = { song ->
        deleteScope.launch {
            when (val outcome = withContext(Dispatchers.IO) { deviceAudioDeleter.attemptDelete(song) }) {
                DeleteAudioOutcome.Deleted -> {
                    viewModel.onSongDeletedFromDevice(
                        song = song,
                        successMessage = context.getString(R.string.song_deleted_snackbar)
                    )
                }

                is DeleteAudioOutcome.RequiresUserConsent -> {
                    pendingConsentDeleteSong = song
                    retryDeleteAfterConsent = outcome.retryDeleteAfterConsent
                    runCatching {
                        deleteIntentSenderLauncher.launch(
                            IntentSenderRequest.Builder(outcome.intentSender).build()
                        )
                    }.onFailure {
                        pendingConsentDeleteSong = null
                        retryDeleteAfterConsent = false
                        viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
                    }
                }

                DeleteAudioOutcome.RequiresWritePermission -> {
                    pendingWritePermissionSong = song
                    writeStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }

                DeleteAudioOutcome.Failed -> {
                    viewModel.onSongDeleteFailed(context.getString(R.string.song_delete_failed_snackbar))
                }
            }
        }
    }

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

    // Permission-aware, debounced MediaStore ContentObserver registered after first frame
    val observerScope = rememberCoroutineScope()
    val isAudioPermissionGranted = uiState.permissionState == PermissionState.GRANTED
    DisposableEffect(lifecycleOwner, isAudioPermissionGranted, hasDrawnFirstFrame) {
        if (!isAudioPermissionGranted || !hasDrawnFirstFrame) {
            onDispose { }
        } else {
            val mediaObserver = MediaStoreAudioObserver(
                contentResolver = context.contentResolver,
                scope = observerScope,
                onMediaStoreChanged = {
                    viewModel.rescanLibrary(showFeedbackSnackbar = false)
                }
            )
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                mediaObserver.startObserving()
            }
            val lifecycleObserver = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> mediaObserver.startObserving()
                    Lifecycle.Event.ON_STOP -> mediaObserver.stopObserving()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                mediaObserver.stopObserving()
            }
        }
    }

    // Permission-aware, debounced MediaStore Video ContentObserver registered after first frame
    val isVideoPermissionGranted = videosUiState.permissionState == VideoPermissionState.GRANTED
    DisposableEffect(lifecycleOwner, isVideoPermissionGranted, videosViewModel, hasDrawnFirstFrame) {
        if (!isVideoPermissionGranted || videosViewModel == null || !hasDrawnFirstFrame) {
            onDispose { }
        } else {
            val videoObserver = MediaStoreVideoObserver(
                contentResolver = context.contentResolver,
                scope = observerScope,
                onMediaStoreChanged = {
                    videosViewModel.rescanVideos()
                }
            )
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                videoObserver.startObserving()
            }
            val lifecycleObserver = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> videoObserver.startObserving()
                    Lifecycle.Event.ON_STOP -> videoObserver.stopObserving()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                videoObserver.stopObserving()
            }
        }
    }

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

    VgmPlayerTheme(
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
                        onRefresh = { viewModel.rescanLibrary(showFeedbackSnackbar = false) },
                        onRefreshWithFeedback = { viewModel.rescanLibrary(showFeedbackSnackbar = true) },
                        onOpenSearch = viewModel::onOpenSearch,
                        onCloseSearch = viewModel::onCloseSearch,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onCommitRecentSearch = viewModel::onCommitRecentSearch,
                        onRemoveRecentSearch = viewModel::onRemoveRecentSearch,
                        onClearRecentSearches = viewModel::onClearRecentSearches,
                        onSortOptionChange = viewModel::onSortOptionChange,
                        onToggleFavoritesFilter = viewModel::onToggleFavoritesFilter,
                        onToggleFavorite = viewModel::onToggleFavorite,
                        onSongClick = { song, queue, source ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.onSongClick(song, queue, source)
                        },
                        onPlayAll = { songs, source ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.onPlayAll(songs, source)
                        },
                        onShuffleAll = {
                            requestNotificationPermissionIfNeeded()
                            viewModel.onShuffleAll()
                        },
                        onPlayNext = viewModel::onPlayNext,
                        onAddToQueue = viewModel::onAddToQueue,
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
                        onLoadLyrics = viewModel::loadLyrics,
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
                        onClearCacheAndRescan = viewModel::onClearCacheAndRescan,
                        onSetThemeMode = viewModel::onSetThemeMode,
                        onSetDynamicSystemColors = viewModel::onSetDynamicSystemColors,
                        onSetDynamicAlbumArtColors = viewModel::onSetDynamicAlbumArtColors,
                        onSetKeepScreenOnNowPlaying = viewModel::onSetKeepScreenOnNowPlaying,
                        onSetPrivateSession = viewModel::onSetPrivateSession,
                        onSetEqualizerEnabled = viewModel::onSetEqualizerEnabled,
                        onSelectEqualizerPreset = viewModel::onSelectEqualizerPreset,
                        onSetEqualizerBandLevel = viewModel::onSetEqualizerBandLevel,
                        onSetBassBoostStrength = viewModel::onSetBassBoostStrength,
                        onClearListeningHistoryAndStats = viewModel::onClearListeningHistoryAndStats,
                        onPlayRecentRecord = viewModel::onPlayRecentRecord,
                        onPlayStatSong = viewModel::onPlayStatSong,
                        onCreatePlaylist = viewModel::onCreatePlaylist,
                        onRenamePlaylist = viewModel::onRenamePlaylist,
                        onDeletePlaylist = viewModel::onDeletePlaylist,
                        onAddSongToPlaylist = viewModel::onAddSongToPlaylist,
                        onCreatePlaylistAndAddSong = viewModel::onCreatePlaylistAndAddSong,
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
                                    if (count == 1) {
                                        context.getString(R.string.videos_refreshed_count_single_snackbar)
                                    } else {
                                        context.getString(R.string.videos_refreshed_count_snackbar, count)
                                    }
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
                            val msg = if (selectedVideos.size <= 1) {
                                context.getString(R.string.videos_selected_favorite_added_single_snackbar)
                            } else {
                                context.getString(
                                    R.string.videos_selected_favorites_added_snackbar,
                                    selectedVideos.size
                                )
                            }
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
                        modifier = modifier
                    )
                }
            }
        }
    }
}

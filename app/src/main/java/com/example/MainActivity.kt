package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.lyrics.LocalLyricsLoader
import com.example.data.preferences.SettingsPreferencesRepository
import com.example.data.preferences.SortPreferencesRepository
import com.example.data.repository.ListeningHistoryRepository
import com.example.domain.repository.SongRepository
import com.example.player.PlayerController
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.PermissionState
import com.example.ui.permission.AudioPermissionHelper
import com.example.ui.permission.PermissionDeniedScreen
import com.example.ui.permission.PermissionRationaleScreen
import com.example.ui.theme.VgmPlayerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as VgmPlayerApp).container

        setContent {
            VgmPlayerRoot(
                songRepository = appContainer.songRepository,
                sortPreferencesRepository = appContainer.sortPreferencesRepository,
                playerController = appContainer.playerController,
                lyricsLoader = appContainer.localLyricsLoader,
                settingsPreferencesRepository = appContainer.settingsPreferencesRepository,
                listeningHistoryRepository = appContainer.listeningHistoryRepository
            )
        }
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
            initialPermissionGranted = initialGranted
        )
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onPermissionResult(isGranted)
    }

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

    // Re-check audio permission when returning from system Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val currentlyGranted = AudioPermissionHelper.hasAudioPermission(context)
        viewModel.syncPermissionStatus(currentlyGranted)
    }

    // Persist playback index and position when app goes to background
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.persistPlaybackState()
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
                        onRefresh = { viewModel.rescanLibrary(showFeedbackSnackbar = false) },
                        onRefreshWithFeedback = { viewModel.rescanLibrary(showFeedbackSnackbar = true) },
                        onOpenSearch = viewModel::onOpenSearch,
                        onCloseSearch = viewModel::onCloseSearch,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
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
                        onSetBlurIntensity = viewModel::onSetBlurIntensity,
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
                        modifier = modifier
                    )
                }
            }
        }
    }
}

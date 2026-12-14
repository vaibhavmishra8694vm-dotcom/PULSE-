package com.pulse.player

import android.Manifest
import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.pulse.player.data.scanner.DeleteAudioOutcome
import com.pulse.player.data.scanner.DeviceAudioDeleter
import com.pulse.player.data.scanner.MediaStoreAudioObserver
import com.pulse.player.data.scanner.MediaStoreVideoObserver
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.library.LibraryViewModel
import com.pulse.player.ui.videos.VideosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberAudioDeleteHandler(
    context: Context,
    viewModel: LibraryViewModel
): (Song) -> Unit {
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

        if (result.resultCode == Activity.RESULT_CANCELED) {
            return@rememberLauncherForActivityResult
        }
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

    return { song ->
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
}

@Composable
internal fun PulsePlayerMediaStoreObservers(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    isAudioPermissionGranted: Boolean,
    isVideoPermissionGranted: Boolean,
    hasDrawnFirstFrame: Boolean,
    viewModel: LibraryViewModel,
    videosViewModel: VideosViewModel?
) {
    val observerScope = rememberCoroutineScope()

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
}

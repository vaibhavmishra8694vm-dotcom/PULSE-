package com.vgm.player.ui.videos

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vgm.player.R
import com.vgm.player.data.scanner.DeviceVideoFileManager
import com.vgm.player.data.scanner.TrashedVideosActionOutcome
import com.vgm.player.data.scanner.VideoDeleteOutcome
import com.vgm.player.data.scanner.VideoRenameOutcome
import com.vgm.player.domain.model.TrashedVideoItem
import com.vgm.player.domain.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class VideoFileActionController(
    val isTrashSupported: Boolean,
    val deleteVideos: (List<Video>) -> Unit,
    val trashVideos: (List<Video>) -> Unit,
    val restoreTrashedVideos: (List<TrashedVideoItem>) -> Unit,
    val deleteTrashedVideosPermanently: (List<TrashedVideoItem>) -> Unit,
    val renameVideo: (Video, String) -> Unit
)

private data class PendingVideoDeleteConsent(
    val targetVideos: List<Video>,
    val retryDeleteAfterConsent: Boolean,
    val remainingVideos: List<Video>,
    val alreadyDeletedIds: List<Long>,
    val isTrashMove: Boolean
)

private data class PendingTrashedVideosConsent(
    val targetItems: List<TrashedVideoItem>,
    val isRestore: Boolean
)

private data class PendingVideoRenameConsent(
    val video: Video,
    val newTitle: String,
    val newDisplayName: String
)

private sealed interface PendingVideoWritePermission {
    data class Delete(val videos: List<Video>) : PendingVideoWritePermission
    data class Rename(val video: Video, val newTitle: String, val newDisplayName: String) : PendingVideoWritePermission
}

@Composable
fun rememberVideoFileActionController(
    onVideosDeleted: (deletedIds: List<Long>, successMessage: String) -> Unit,
    onVideosTrashed: (trashedIds: List<Long>, successMessage: String) -> Unit = { _, _ -> },
    onTrashedVideosRestored: (restoredIds: List<Long>, successMessage: String) -> Unit = { _, _ -> },
    onTrashedVideosDeletedPermanently: (deletedIds: List<Long>, successMessage: String) -> Unit = { _, _ -> },
    onVideoRenamed: (videoId: Long, newTitle: String, newDisplayName: String, successMessage: String) -> Unit,
    onActionFailed: (errorMessage: String) -> Unit
): VideoFileActionController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileManager = remember(context) { DeviceVideoFileManager(context.applicationContext) }

    var pendingDeleteConsent by remember { mutableStateOf<PendingVideoDeleteConsent?>(null) }
    var pendingTrashedConsent by remember { mutableStateOf<PendingTrashedVideosConsent?>(null) }
    var pendingRenameConsent by remember { mutableStateOf<PendingVideoRenameConsent?>(null) }
    var pendingWritePermission by remember { mutableStateOf<PendingVideoWritePermission?>(null) }

    fun formatDeletedMessage(count: Int): String = if (count <= 1) {
        context.getString(R.string.videos_deleted_snackbar)
    } else {
        context.getString(R.string.videos_deleted_multi_snackbar, count)
    }

    fun formatTrashedMessage(count: Int): String = if (count <= 1) {
        context.getString(R.string.videos_moved_to_trash_snackbar)
    } else {
        context.getString(R.string.videos_moved_to_trash_multi_snackbar, count)
    }

    fun formatRestoredMessage(count: Int): String = if (count <= 1) {
        context.getString(R.string.videos_trash_restored_snackbar)
    } else {
        context.getString(R.string.videos_trash_restored_multi_snackbar, count)
    }

    fun formatDeletedForeverMessage(count: Int): String = if (count <= 1) {
        context.getString(R.string.videos_trash_deleted_forever_snackbar)
    } else {
        context.getString(R.string.videos_trash_deleted_forever_multi_snackbar, count)
    }

    lateinit var launchDeleteConsent: (VideoDeleteOutcome.RequiresUserConsent) -> Unit

    val deleteIntentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingDeleteConsent
        pendingDeleteConsent = null
        if (pending == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            if (pending.alreadyDeletedIds.isNotEmpty()) {
                onVideosDeleted(pending.alreadyDeletedIds, formatDeletedMessage(pending.alreadyDeletedIds.size))
            } else {
                onActionFailed(context.getString(R.string.videos_action_cancelled_snackbar))
            }
            return@rememberLauncherForActivityResult
        }

        if (pending.isTrashMove) {
            val trashedIds = pending.targetVideos.map { it.id }
            onVideosTrashed(trashedIds, formatTrashedMessage(trashedIds.size))
            return@rememberLauncherForActivityResult
        }

        if (pending.retryDeleteAfterConsent && pending.targetVideos.isNotEmpty()) {
            scope.launch {
                val nextOutcome = withContext(Dispatchers.IO) {
                    fileManager.retryDeleteAfterConsentApi29(
                        targetVideo = pending.targetVideos.first(),
                        remainingVideos = pending.remainingVideos,
                        alreadyDeletedIds = pending.alreadyDeletedIds
                    )
                }
                when (nextOutcome) {
                    is VideoDeleteOutcome.Deleted -> {
                        onVideosDeleted(
                            nextOutcome.deletedVideoIds,
                            formatDeletedMessage(nextOutcome.deletedVideoIds.size)
                        )
                    }

                    is VideoDeleteOutcome.RequiresUserConsent -> {
                        launchDeleteConsent(nextOutcome)
                    }

                    else -> {
                        if (pending.alreadyDeletedIds.isNotEmpty()) {
                            onVideosDeleted(
                                pending.alreadyDeletedIds,
                                formatDeletedMessage(pending.alreadyDeletedIds.size)
                            )
                        } else {
                            onActionFailed(context.getString(R.string.videos_delete_failed_snackbar))
                        }
                    }
                }
            }
        } else {
            val allDeletedIds = pending.alreadyDeletedIds + pending.targetVideos.map { it.id }
            onVideosDeleted(allDeletedIds, formatDeletedMessage(allDeletedIds.size))
        }
    }

    launchDeleteConsent = { consent ->
        pendingDeleteConsent = PendingVideoDeleteConsent(
            targetVideos = consent.targetVideos,
            retryDeleteAfterConsent = consent.retryDeleteAfterConsent,
            remainingVideos = consent.remainingVideos,
            alreadyDeletedIds = consent.alreadyDeletedIds,
            isTrashMove = consent.isTrashMove
        )
        runCatching {
            deleteIntentSenderLauncher.launch(
                IntentSenderRequest.Builder(consent.intentSender).build()
            )
        }.onFailure {
            pendingDeleteConsent = null
            onActionFailed(context.getString(R.string.videos_delete_failed_snackbar))
        }
    }

    val trashedActionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingTrashedConsent
        pendingTrashedConsent = null
        if (pending == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            onActionFailed(context.getString(R.string.videos_action_cancelled_snackbar))
            return@rememberLauncherForActivityResult
        }

        val ids = pending.targetItems.map { it.id }
        if (pending.isRestore) {
            onTrashedVideosRestored(ids, formatRestoredMessage(ids.size))
        } else {
            onTrashedVideosDeletedPermanently(ids, formatDeletedForeverMessage(ids.size))
        }
    }

    val renameIntentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingRenameConsent
        pendingRenameConsent = null
        if (pending == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            onActionFailed(context.getString(R.string.videos_action_cancelled_snackbar))
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val renamed = withContext(Dispatchers.IO) {
                fileManager.retryRenameAfterConsent(
                    video = pending.video,
                    newTitle = pending.newTitle,
                    newDisplayName = pending.newDisplayName
                )
            }
            if (renamed) {
                onVideoRenamed(
                    pending.video.id,
                    pending.newTitle,
                    pending.newDisplayName,
                    context.getString(R.string.videos_renamed_snackbar)
                )
            } else {
                onActionFailed(context.getString(R.string.videos_rename_failed_snackbar))
            }
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingWritePermission
        pendingWritePermission = null
        if (pending == null) return@rememberLauncherForActivityResult

        if (!granted) {
            onActionFailed(context.getString(R.string.videos_action_cancelled_snackbar))
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            when (pending) {
                is PendingVideoWritePermission.Delete -> {
                    when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptDeleteVideos(pending.videos) }) {
                        is VideoDeleteOutcome.Deleted -> {
                            onVideosDeleted(
                                outcome.deletedVideoIds,
                                formatDeletedMessage(outcome.deletedVideoIds.size)
                            )
                        }

                        else -> onActionFailed(context.getString(R.string.videos_delete_failed_snackbar))
                    }
                }

                is PendingVideoWritePermission.Rename -> {
                    val renamed = withContext(Dispatchers.IO) {
                        fileManager.retryRenameAfterConsent(
                            video = pending.video,
                            newTitle = pending.newTitle,
                            newDisplayName = pending.newDisplayName
                        )
                    }
                    if (renamed) {
                        onVideoRenamed(
                            pending.video.id,
                            pending.newTitle,
                            pending.newDisplayName,
                            context.getString(R.string.videos_renamed_snackbar)
                        )
                    } else {
                        onActionFailed(context.getString(R.string.videos_rename_failed_snackbar))
                    }
                }
            }
        }
    }

    return remember(
        fileManager,
        scope,
        onVideosDeleted,
        onVideosTrashed,
        onTrashedVideosRestored,
        onTrashedVideosDeletedPermanently,
        onVideoRenamed,
        onActionFailed
    ) {
        VideoFileActionController(
            isTrashSupported = fileManager.isTrashSupported(),
            deleteVideos = { videos ->
                if (videos.isNotEmpty()) {
                    scope.launch {
                        when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptDeleteVideos(videos) }) {
                            is VideoDeleteOutcome.Deleted -> {
                                onVideosDeleted(
                                    outcome.deletedVideoIds,
                                    formatDeletedMessage(outcome.deletedVideoIds.size)
                                )
                            }

                            is VideoDeleteOutcome.RequiresUserConsent -> {
                                launchDeleteConsent(outcome)
                            }

                            is VideoDeleteOutcome.RequiresWritePermission -> {
                                pendingWritePermission = PendingVideoWritePermission.Delete(outcome.targetVideos)
                                writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }

                            VideoDeleteOutcome.Failed -> {
                                onActionFailed(context.getString(R.string.videos_delete_failed_snackbar))
                            }
                        }
                    }
                }
            },
            trashVideos = { videos ->
                if (videos.isNotEmpty()) {
                    scope.launch {
                        when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptTrashVideos(videos) }) {
                            is VideoDeleteOutcome.Deleted -> {
                                onVideosDeleted(
                                    outcome.deletedVideoIds,
                                    formatDeletedMessage(outcome.deletedVideoIds.size)
                                )
                            }

                            is VideoDeleteOutcome.RequiresUserConsent -> {
                                launchDeleteConsent(outcome)
                            }

                            is VideoDeleteOutcome.RequiresWritePermission -> {
                                pendingWritePermission = PendingVideoWritePermission.Delete(outcome.targetVideos)
                                writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }

                            VideoDeleteOutcome.Failed -> {
                                onActionFailed(context.getString(R.string.videos_delete_failed_snackbar))
                            }
                        }
                    }
                }
            },
            restoreTrashedVideos = { items ->
                if (items.isNotEmpty()) {
                    scope.launch {
                        when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptRestoreTrashedVideos(items) }) {
                            is TrashedVideosActionOutcome.RequiresUserConsent -> {
                                pendingTrashedConsent = PendingTrashedVideosConsent(
                                    targetItems = outcome.targetItems,
                                    isRestore = true
                                )
                                runCatching {
                                    trashedActionLauncher.launch(
                                        IntentSenderRequest.Builder(outcome.intentSender).build()
                                    )
                                }.onFailure {
                                    pendingTrashedConsent = null
                                    onActionFailed(context.getString(R.string.videos_trash_action_failed_snackbar))
                                }
                            }

                            TrashedVideosActionOutcome.Unsupported,
                            TrashedVideosActionOutcome.Failed -> {
                                onActionFailed(context.getString(R.string.videos_trash_action_failed_snackbar))
                            }
                        }
                    }
                }
            },
            deleteTrashedVideosPermanently = { items ->
                if (items.isNotEmpty()) {
                    scope.launch {
                        when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptDeleteTrashedVideosPermanently(items) }) {
                            is TrashedVideosActionOutcome.RequiresUserConsent -> {
                                pendingTrashedConsent = PendingTrashedVideosConsent(
                                    targetItems = outcome.targetItems,
                                    isRestore = false
                                )
                                runCatching {
                                    trashedActionLauncher.launch(
                                        IntentSenderRequest.Builder(outcome.intentSender).build()
                                    )
                                }.onFailure {
                                    pendingTrashedConsent = null
                                    onActionFailed(context.getString(R.string.videos_trash_action_failed_snackbar))
                                }
                            }

                            TrashedVideosActionOutcome.Unsupported,
                            TrashedVideosActionOutcome.Failed -> {
                                onActionFailed(context.getString(R.string.videos_trash_action_failed_snackbar))
                            }
                        }
                    }
                }
            },
            renameVideo = { video, rawNewName ->
                scope.launch {
                    when (val outcome = withContext(Dispatchers.IO) { fileManager.attemptRenameVideo(video, rawNewName) }) {
                        is VideoRenameOutcome.Renamed -> {
                            onVideoRenamed(
                                video.id,
                                outcome.newTitle,
                                outcome.newDisplayName,
                                context.getString(R.string.videos_renamed_snackbar)
                            )
                        }

                        is VideoRenameOutcome.RequiresUserConsent -> {
                            pendingRenameConsent = PendingVideoRenameConsent(
                                video = outcome.video,
                                newTitle = outcome.newTitle,
                                newDisplayName = outcome.newDisplayName
                            )
                            runCatching {
                                renameIntentSenderLauncher.launch(
                                    IntentSenderRequest.Builder(outcome.intentSender).build()
                                )
                            }.onFailure {
                                pendingRenameConsent = null
                                onActionFailed(context.getString(R.string.videos_rename_failed_snackbar))
                            }
                        }

                        is VideoRenameOutcome.RequiresWritePermission -> {
                            pendingWritePermission = PendingVideoWritePermission.Rename(
                                video = outcome.video,
                                newTitle = outcome.newTitle,
                                newDisplayName = outcome.newDisplayName
                            )
                            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }

                        VideoRenameOutcome.Failed -> {
                            onActionFailed(context.getString(R.string.videos_rename_failed_snackbar))
                        }
                    }
                }
            }
        )
    }
}

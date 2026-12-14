package com.pulse.player.ui.library

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.ui.components.SongInfoDialog
import com.pulse.player.ui.drawer.ProfileEditDialog
import com.pulse.player.ui.playlist.AddToPlaylistBottomSheet
import com.pulse.player.ui.playlist.PlaylistNameDialog
import com.pulse.player.ui.videos.VideoDeleteConfirmDialog
import com.pulse.player.ui.videos.VideoInfoDialog
import com.pulse.player.ui.videos.VideoRenameDialog
import com.pulse.player.ui.videos.VideoSortDialog
import com.pulse.player.ui.videos.VideosUiState

@Composable
internal fun LibraryDialogs(
    uiState: LibraryUiState,
    videosUiState: VideosUiState,
    showProfileEditDialog: Boolean,
    songForPlaylistSheet: Song?,
    showNewPlaylistDialogForSheet: Boolean,
    songPendingDelete: Song?,
    showVideoSortDialog: Boolean,
    videoForInfoDialog: Video?,
    videoForRenameDialog: Video?,
    videosPendingDelete: List<Video>,
    onDismissSongInfo: () -> Unit,
    onUpdateProfile: (String, Int) -> Unit,
    onDismissProfileEdit: () -> Unit,
    onAddSongToPlaylist: (Long, Song) -> Unit,
    onCreatePlaylistAndAddSong: (String, Song) -> Unit,
    onShowNewPlaylistDialogForSheet: (Boolean) -> Unit,
    onDismissPlaylistSheet: () -> Unit,
    onDeleteSongConfirmed: (Song) -> Unit,
    onDismissSongDelete: () -> Unit,
    onSetVideoSortPreference: (VideoSortPreference) -> Unit,
    onDismissVideoSortDialog: () -> Unit,
    onDismissVideoInfoDialog: () -> Unit,
    onRenameVideoConfirmed: (Video, String) -> Unit,
    onDismissVideoRenameDialog: () -> Unit,
    onDeleteVideosConfirmed: (List<Video>) -> Unit,
    onDismissVideosDeleteDialog: () -> Unit
) {
    uiState.songForInfoDialog?.let { infoSong ->
        SongInfoDialog(song = infoSong, onDismiss = onDismissSongInfo)
    }

    if (showProfileEditDialog) {
        ProfileEditDialog(
            currentName = uiState.settings.displayName,
            currentAccentIndex = uiState.settings.avatarAccentIndex,
            onSave = onUpdateProfile,
            onDismiss = onDismissProfileEdit
        )
    }

    songForPlaylistSheet?.let { targetSong ->
        if (!showNewPlaylistDialogForSheet) {
            AddToPlaylistBottomSheet(
                song = targetSong,
                playlists = uiState.playlists,
                onSelectPlaylist = { playlist ->
                    onDismissPlaylistSheet()
                    onAddSongToPlaylist(playlist.id, targetSong)
                },
                onNewPlaylistClick = { onShowNewPlaylistDialogForSheet(true) },
                onDismiss = onDismissPlaylistSheet
            )
        } else {
            PlaylistNameDialog(
                title = stringResource(R.string.playlist_create_title),
                confirmLabel = stringResource(R.string.create_button),
                onConfirm = { trimmed ->
                    onShowNewPlaylistDialogForSheet(false)
                    onDismissPlaylistSheet()
                    onCreatePlaylistAndAddSong(trimmed, targetSong)
                },
                onDismiss = { onShowNewPlaylistDialogForSheet(false) }
            )
        }
    }

    songPendingDelete?.let { targetSong ->
        val colors = com.pulse.player.ui.theme.PulseTheme.colors
        AlertDialog(
            onDismissRequest = onDismissSongDelete,
            shape = com.pulse.player.ui.theme.PulseShapes.Dialog,
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.delete_song_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_song_dialog_body, targetSong.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        onDismissSongDelete()
                        onDeleteSongConfirmed(targetSong)
                    },
                    shape = com.pulse.player.ui.theme.PulseShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.destructive,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.testTag("delete_song_confirm_button")
                ) {
                    Text(stringResource(R.string.delete_button))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSongDelete,
                    modifier = Modifier.testTag("delete_song_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
                }
            }
        )
    }

    if (showVideoSortDialog) {
        VideoSortDialog(
            currentPreference = videosUiState.sortPreference,
            onApply = onSetVideoSortPreference,
            onDismiss = onDismissVideoSortDialog
        )
    }

    videoForInfoDialog?.let { infoVideo ->
        VideoInfoDialog(video = infoVideo, onDismiss = onDismissVideoInfoDialog)
    }

    videoForRenameDialog?.let { renameVideo ->
        VideoRenameDialog(
            video = renameVideo,
            onConfirm = { newName ->
                onDismissVideoRenameDialog()
                onRenameVideoConfirmed(renameVideo, newName)
            },
            onDismiss = onDismissVideoRenameDialog
        )
    }

    if (videosPendingDelete.isNotEmpty()) {
        val targets = videosPendingDelete
        VideoDeleteConfirmDialog(
            videosToDelete = targets,
            onConfirm = {
                onDismissVideosDeleteDialog()
                onDeleteVideosConfirmed(targets)
            },
            onDismiss = onDismissVideosDeleteDialog
        )
    }
}

internal fun shareAudioFile(
    context: Context,
    song: Song,
    onFailure: () -> Unit
) {
    runCatching {
        val shareUri = Uri.parse(song.contentUri)
        if (song.isOnlineTrack && shareUri.scheme.equals("https", ignoreCase = true)) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, song.title)
                putExtra(Intent.EXTRA_TEXT, "${song.title} — ${song.artist}\n${song.contentUri}")
            }
            val chooser = Intent.createChooser(
                sendIntent,
                context.getString(R.string.share_song_title, song.title)
            )
            context.startActivity(chooser)
            return
        }
        if (shareUri.scheme != ContentResolver.SCHEME_CONTENT) {
            onFailure()
            return
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = song.mimeType ?: "audio/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            clipData = ClipData.newUri(context.contentResolver, song.title, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_song_title, song.title)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }.onFailure {
        onFailure()
    }
}

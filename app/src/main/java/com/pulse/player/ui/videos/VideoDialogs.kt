package com.pulse.player.ui.videos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoSortDirection
import com.pulse.player.domain.model.VideoSortField
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.security.FilenameSanitizer
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun VideoSortDialog(
    currentPreference: VideoSortPreference,
    onApply: (VideoSortPreference) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    var selectedField by remember(currentPreference) { mutableStateOf(currentPreference.field) }
    var selectedDirection by remember(currentPreference) { mutableStateOf(currentPreference.direction) }

    val fieldLabels = listOf(
        VideoSortField.NAME to stringResource(R.string.videos_sort_name),
        VideoSortField.DATE to stringResource(R.string.videos_sort_date),
        VideoSortField.SIZE to stringResource(R.string.videos_sort_size),
        VideoSortField.DURATION to stringResource(R.string.videos_sort_duration)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.videos_sort_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
            ) {
                fieldLabels.forEach { (field, label) ->
                    val isSelected = field == selectedField
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .clip(PulseShapes.Medium)
                            .clickable { selectedField = field }
                            .padding(horizontal = PulseSpacing.Md, vertical = 10.dp)
                            .testTag("video_sort_field_${field.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) colors.accent else colors.textPrimary
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(PulseSpacing.Md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                ) {
                    SortDirectionChip(
                        label = stringResource(R.string.videos_sort_ascending),
                        selected = selectedDirection == VideoSortDirection.ASC,
                        icon = Icons.Rounded.ArrowUpward,
                        onClick = { selectedDirection = VideoSortDirection.ASC },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_sort_dir_asc")
                    )
                    SortDirectionChip(
                        label = stringResource(R.string.videos_sort_descending),
                        selected = selectedDirection == VideoSortDirection.DESC,
                        icon = Icons.Rounded.ArrowDownward,
                        onClick = { selectedDirection = VideoSortDirection.DESC },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_sort_dir_desc")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(VideoSortPreference(selectedField, selectedDirection))
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("video_sort_apply_button")
            ) {
                Text(stringResource(R.string.save_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("video_sort_cancel_button")
            ) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun SortDirectionChip(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val bg = if (selected) colors.pillSelected else colors.pillUnselected
    val fg = if (selected) colors.pillSelectedContent else colors.pillUnselectedContent
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.Md, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun VideoInfoDialog(
    video: Video,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val unknown = stringResource(R.string.unknown_value)
    val formattedDate = remember(video.dateAddedSeconds) {
        if (video.dateAddedSeconds > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(video.dateAddedSeconds * 1000L))
        } else {
            unknown
        }
    }
    val displayPath = remember(video.filePath, video.folderPath, video.displayName) {
        video.filePath?.takeIf { it.isNotBlank() }
            ?: "${video.folderPath.trimEnd('/')}/${video.displayName}"
    }
    val resolutionText = video.detailedResolution.ifBlank { unknown }
    val formatText = video.mimeType?.takeIf { it.isNotBlank() } ?: unknown

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.videos_info_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
            ) {
                VideoInfoRow(stringResource(R.string.song_info_title_label), video.title)
                VideoInfoRow(stringResource(R.string.videos_info_path_label), displayPath)
                VideoInfoRow(stringResource(R.string.videos_info_size_label), video.formattedSize)
                VideoInfoRow(stringResource(R.string.videos_info_resolution_label), resolutionText)
                VideoInfoRow(stringResource(R.string.videos_info_duration_label), video.formattedDuration)
                VideoInfoRow(stringResource(R.string.videos_info_format_label), formatText)
                VideoInfoRow(stringResource(R.string.videos_info_date_added_label), formattedDate)
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("video_info_close_button")
            ) {
                Text(stringResource(R.string.close_button), color = colors.accent)
            }
        }
    )
}

@Composable
private fun VideoInfoRow(label: String, value: String) {
    val colors = PulseTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
fun VideoRenameDialog(
    video: Video,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val initialBaseName = remember(video.id, video.displayName, video.title) {
        video.displayName.substringBeforeLast('.').ifBlank { video.title }
    }
    var nameInput by remember(video.id) { mutableStateOf(initialBaseName) }
    var showError by remember(video.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.videos_rename_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        if (showError && it.trim().isNotEmpty()) showError = false
                    },
                    label = { Text(stringResource(R.string.videos_rename_label)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.videos_rename_empty_error)) }
                    } else {
                        null
                    },
                    shape = PulseShapes.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_rename_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = FilenameSanitizer.sanitize(nameInput)
                    if (sanitized == null) {
                        showError = true
                    } else {
                        onConfirm(sanitized)
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("video_rename_confirm_button")
            ) {
                Text(stringResource(R.string.rename_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("video_rename_cancel_button")
            ) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun VideoDeleteConfirmDialog(
    videosToDelete: List<Video>,
    isTrashMove: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (videosToDelete.isEmpty()) return
    val colors = PulseTheme.colors
    val titleText = if (isTrashMove) {
        stringResource(R.string.videos_trash_dialog_title)
    } else {
        stringResource(R.string.videos_delete_dialog_title)
    }
    val bodyText = when {
        isTrashMove && videosToDelete.size == 1 ->
            stringResource(R.string.videos_trash_single_body, videosToDelete.first().title)
        isTrashMove ->
            pluralStringResource(
                R.plurals.videos_trash_multi_body_plural,
                videosToDelete.size,
                videosToDelete.size
            )
        videosToDelete.size == 1 ->
            stringResource(R.string.videos_delete_single_body, videosToDelete.first().title)
        else ->
            pluralStringResource(
                R.plurals.videos_delete_multi_body_plural,
                videosToDelete.size,
                videosToDelete.size
            )
    }
    val confirmText = if (isTrashMove) {
        stringResource(R.string.videos_trash_confirm_button)
    } else {
        stringResource(R.string.delete_button)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.destructive,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("delete_video_confirm_button")
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("delete_video_cancel_button")
            ) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

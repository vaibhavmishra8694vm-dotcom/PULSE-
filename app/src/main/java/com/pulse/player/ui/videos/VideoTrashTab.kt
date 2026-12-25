package com.pulse.player.ui.videos

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.pulse.player.R
import com.pulse.player.domain.model.TrashedVideoItem
import java.util.Locale

@Composable
fun VideoTrashTabContent(
    isTrashSupported: Boolean,
    trashedVideos: List<TrashedVideoItem>,
    hasLoadedTrash: Boolean,
    isLoadingTrash: Boolean,
    isSelectionMode: Boolean,
    selectedIds: Set<Long>,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onRestoreItems: (List<TrashedVideoItem>) -> Unit,
    onDeleteForeverItems: (List<TrashedVideoItem>) -> Unit
) {
    if (!isTrashSupported) {
        VideoEmptyStateView(
            icon = Icons.Rounded.DeleteOutline,
            title = stringResource(R.string.videos_trash_unsupported_title),
            body = stringResource(R.string.videos_trash_unsupported_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    if (isLoadingTrash && !hasLoadedTrash) {
        VideoListSkeleton(bottomOverlayPadding = bottomOverlayPadding)
        return
    }

    if (trashedVideos.isEmpty()) {
        VideoEmptyStateView(
            icon = Icons.Rounded.DeleteOutline,
            title = stringResource(R.string.videos_trash_empty_title),
            body = stringResource(R.string.videos_trash_empty_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    var pendingDeleteForever by remember { mutableStateOf<List<TrashedVideoItem>>(emptyList()) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    val totalSizeBytes = remember(trashedVideos) { trashedVideos.sumOf { it.sizeBytes } }
    val formattedTotalSize = remember(totalSizeBytes) { formatTrashByteSize(totalSizeBytes) }
    val trashCountLabel = pluralStringResource(
        R.plurals.videos_trash_items_count,
        trashedVideos.size,
        trashedVideos.size
    )
    val summaryText = stringResource(
        R.string.videos_trash_summary_format,
        trashCountLabel,
        formattedTotalSize
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("videos_trash_list"),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            item(key = "trash_header", contentType = "trash_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isSelectionMode) {
                        TextButton(
                            onClick = { showEmptyTrashDialog = true },
                            modifier = Modifier.testTag("trash_empty_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.videos_trash_empty_action),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            items(
                items = trashedVideos,
                key = { "trash_${it.id}" },
                contentType = { "trash_row" }
            ) { item ->
                val isSelected = item.id in selectedIds
                TrashedVideoRow(
                    item = item,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelection(item.id)
                        } else {
                            onEnterSelectionMode(item.id)
                        }
                    },
                    onLongClick = {
                        if (isSelectionMode) {
                            onToggleSelection(item.id)
                        } else {
                            onEnterSelectionMode(item.id)
                        }
                    },
                    onRestore = { onRestoreItems(listOf(item)) },
                    onDeleteForever = { pendingDeleteForever = listOf(item) }
                )
            }
        }
    }

    if (pendingDeleteForever.isNotEmpty()) {
        TrashDeleteForeverDialog(
            items = pendingDeleteForever,
            onConfirm = {
                val targets = pendingDeleteForever
                pendingDeleteForever = emptyList()
                onDeleteForeverItems(targets)
            },
            onDismiss = { pendingDeleteForever = emptyList() }
        )
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.videos_trash_empty_confirm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = pluralStringResource(
                        R.plurals.videos_trash_empty_confirm_body_plural,
                        trashedVideos.size,
                        trashedVideos.size,
                        formattedTotalSize
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        onDeleteForeverItems(trashedVideos)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("trash_empty_confirm_button")
                ) {
                    Text(stringResource(R.string.videos_trash_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashedVideoRow(
    item: TrashedVideoItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val thumbnailRequest = remember(item.id, item.contentUri, item.durationMs) {
        val frameMs = if (item.durationMs > 2_000L) 1_000L else (item.durationMs / 2L).coerceAtLeast(0L)
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .videoFrameMillis(frameMs)
            .size(320, 180)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .build()
    }

    val daysLeftLabel = if (item.daysLeft <= 0) {
        stringResource(R.string.videos_trash_expires_today)
    } else {
        pluralStringResource(R.plurals.videos_trash_days_left, item.daysLeft, item.daysLeft)
    }
    val sizeLabel = remember(item.sizeBytes) { formatTrashByteSize(item.sizeBytes) }
    val rowBackground = if (isSelectionMode && isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .defaultMinSize(minHeight = 76.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("trash_video_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp)
            )
        }

        Box(
            modifier = Modifier
                .width(108.dp)
                .height(62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp)
            )
            AsyncImage(
                model = thumbnailRequest,
                contentDescription = stringResource(R.string.videos_thumbnail_desc, item.title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$sizeLabel • $daysLeftLabel",
                style = MaterialTheme.typography.bodySmall,
                color = if (item.daysLeft <= 3) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!isSelectionMode) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("trash_options_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.videos_options_desc, item.title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.videos_trash_restore)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRestore()
                        },
                        modifier = Modifier.testTag("trash_menu_restore_${item.id}")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.videos_trash_delete_forever),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteForever()
                        },
                        modifier = Modifier.testTag("trash_menu_delete_forever_${item.id}")
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
    }
}

@Composable
fun TrashDeleteForeverDialog(
    items: List<TrashedVideoItem>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return
    val body = if (items.size == 1) {
        stringResource(R.string.videos_trash_delete_forever_single_body, items.first().title)
    } else {
        pluralStringResource(
            R.plurals.videos_trash_delete_forever_multi_body_plural,
            items.size,
            items.size
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.videos_trash_delete_forever_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.testTag("trash_delete_forever_confirm_button")
            ) {
                Text(stringResource(R.string.videos_trash_delete_forever))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

internal fun formatTrashByteSize(sizeBytes: Long): String {
    val bytes = sizeBytes.coerceAtLeast(0L)
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

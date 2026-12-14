package com.pulse.player.ui.videos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.RecentPlayedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.formatRelativeTimeAgo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoRecentTabContent(
    recentPlayed: List<RecentPlayedVideoItem>,
    recentlyAdded: List<Video>,
    favoriteVideoIds: Set<Long>,
    isSelectionMode: Boolean,
    selectedVideoIds: Set<Long>,
    useTrashDeleteLabel: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onVideoClick: (Video, List<Video>) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onRemoveFromHistory: (Video) -> Unit,
    onRequestClearHistory: () -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit
) {
    if (recentPlayed.isEmpty() && recentlyAdded.isEmpty()) {
        VideoEmptyStateView(
            icon = Icons.Rounded.History,
            title = stringResource(R.string.videos_recent_empty_all_title),
            body = stringResource(R.string.videos_recent_empty_all_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    val playedQueue = remember(recentPlayed) { recentPlayed.map { it.video } }
    val nowMs = remember(recentPlayed.size, recentlyAdded.size) { System.currentTimeMillis() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("videos_recent_list"),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            if (recentPlayed.isNotEmpty()) {
                item(key = "recent_played_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.videos_recent_played_header),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!isSelectionMode) {
                            TextButton(
                                onClick = onRequestClearHistory,
                                modifier = Modifier.testTag("recent_clear_history_inline_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.videos_recent_clear_history),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                items(
                    items = recentPlayed,
                    key = { "recent_played_${it.video.id}" },
                    contentType = { "recent_played_row" }
                ) { entry ->
                    val video = entry.video
                    val isSelected = video.id in selectedVideoIds
                    val relTime = remember(entry.lastPlayedAtMs, nowMs) {
                        formatRelativeTimeAgo(entry.lastPlayedAtMs, nowMs)
                    }
                    val metaText = remember(video.folderName, relTime, video.subtitleMeta) {
                        val folder = video.folderName.trim().ifBlank { "Internal Storage" }
                        if (relTime.isNotEmpty()) "$folder • $relTime" else "$folder • ${video.subtitleMeta}"
                    }

                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart && !isSelectionMode) {
                                onRemoveFromHistory(video)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = !isSelectionMode,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f))
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = stringResource(R.string.videos_menu_remove_history),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    ) {
                        Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                            VideoListRow(
                                video = video,
                                isSelectionMode = isSelectionMode,
                                isSelected = isSelected,
                                isFavorite = video.id in favoriteVideoIds,
                                secondaryMetaText = metaText,
                                useTrashDeleteLabel = useTrashDeleteLabel,
                                onToggleFavorite = { onToggleFavorite(video) },
                                onRemoveFromHistory = { onRemoveFromHistory(video) },
                                onClick = {
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video.id)
                                    } else {
                                        onVideoClick(video, playedQueue)
                                    }
                                },
                                onLongClick = {
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video.id)
                                    } else {
                                        onEnterSelectionMode(video.id)
                                    }
                                },
                                onPlay = { onVideoClick(video, playedQueue) },
                                onInfo = { onShowVideoInfo(video) },
                                onShare = { onShareVideos(listOf(video)) },
                                onRename = { onRequestRenameVideo(video) },
                                onDelete = { onRequestDeleteVideos(listOf(video)) }
                            )
                        }
                    }
                }
            }

            if (recentlyAdded.isNotEmpty()) {
                item(key = "recent_added_header", contentType = "section_header") {
                    Text(
                        text = stringResource(R.string.videos_recent_added_header),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (recentPlayed.isNotEmpty()) 18.dp else 10.dp,
                            bottom = 6.dp
                        )
                    )
                }

                items(
                    items = recentlyAdded,
                    key = { "recent_added_${it.id}" },
                    contentType = { "recent_added_row" }
                ) { video ->
                    val isSelected = video.id in selectedVideoIds
                    VideoListRow(
                        video = video,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isFavorite = video.id in favoriteVideoIds,
                        useTrashDeleteLabel = useTrashDeleteLabel,
                        onToggleFavorite = { onToggleFavorite(video) },
                        onClick = {
                            if (isSelectionMode) {
                                onToggleVideoSelection(video.id)
                            } else {
                                onVideoClick(video, recentlyAdded)
                            }
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                onToggleVideoSelection(video.id)
                            } else {
                                onEnterSelectionMode(video.id)
                            }
                        },
                        onPlay = { onVideoClick(video, recentlyAdded) },
                        onInfo = { onShowVideoInfo(video) },
                        onShare = { onShareVideos(listOf(video)) },
                        onRename = { onRequestRenameVideo(video) },
                        onDelete = { onRequestDeleteVideos(listOf(video)) }
                    )
                }
            }
        }
    }
}

@Composable
fun ClearVideoHistoryConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.videos_recent_clear_history_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.videos_recent_clear_history_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.testTag("clear_video_history_confirm_button")
            ) {
                Text(stringResource(R.string.clear_confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

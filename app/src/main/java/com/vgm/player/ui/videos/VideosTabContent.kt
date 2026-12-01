package com.vgm.player.ui.videos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoFolder
import com.vgm.player.ui.components.VgmQuietEmptyState
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme

@Composable
internal fun VideoFoldersContent(
    folders: List<VideoFolder>,
    recentCount: Int,
    showNewBadge: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onOpenRecent: () -> Unit,
    onFolderClick: (VideoFolder) -> Unit,
    onHideFolder: (VideoFolder) -> Unit
) {
    val colors = VgmTheme.colors

    if (folders.isEmpty()) {
        VideoEmptyStateView(
            icon = Icons.Rounded.VideoLibrary,
            title = stringResource(R.string.videos_empty_title),
            body = stringResource(R.string.videos_empty_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("video_folders_list"),
            contentPadding = PaddingValues(top = VgmSpacing.Xs, bottom = bottomOverlayPadding + VgmSpacing.Lg)
        ) {
            item(key = "videos_recent_shortcut", contentType = "recent_row") {
                val recentSubtitle = when (recentCount) {
                    0 -> stringResource(R.string.videos_recent_added_zero)
                    1 -> stringResource(R.string.videos_recent_added_single)
                    else -> stringResource(R.string.videos_recent_added_count, recentCount)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .vgmQuietRowClickable(onClick = onOpenRecent)
                        .defaultMinSize(minHeight = 68.dp)
                        .padding(horizontal = VgmSpacing.ScreenHorizontal, vertical = VgmSpacing.Sm)
                        .testTag("videos_recent_shortcut_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(VgmShapes.Small)
                            .background(colors.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(VgmIconSize.Standard)
                        )
                    }
                    Spacer(modifier = Modifier.width(VgmSpacing.Md))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.videos_recent_row_title),
                            style = VgmTextStyles.SongTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = recentSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            items(
                items = folders,
                key = { it.key },
                contentType = { "folder_row" }
            ) { folder ->
                VideoFolderRow(
                    folder = folder,
                    showNewBadge = showNewBadge,
                    onClick = { onFolderClick(folder) },
                    onHideFolder = { onHideFolder(folder) }
                )
            }
        }
    }
}

@Composable
private fun VideoFolderRow(
    folder: VideoFolder,
    showNewBadge: Boolean,
    onClick: () -> Unit,
    onHideFolder: () -> Unit
) {
    val colors = VgmTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val countText = if (folder.videoCount == 1) {
        stringResource(R.string.videos_count_single)
    } else {
        stringResource(R.string.videos_count_plural, folder.videoCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vgmQuietRowClickable(onClick = onClick)
            .defaultMinSize(minHeight = 68.dp)
            .padding(start = VgmSpacing.ScreenHorizontal, end = VgmSpacing.Xs, top = VgmSpacing.Sm, bottom = VgmSpacing.Sm)
            .testTag("video_folder_row_${folder.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(VgmShapes.Small)
                .background(colors.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.width(VgmSpacing.Md))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
            ) {
                Text(
                    text = folder.name,
                    style = VgmTextStyles.SongTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showNewBadge && folder.hasNewVideos) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("video_folder_new_badge_${folder.key}")
                    ) {
                        Text(
                            text = stringResource(R.string.videos_badge_new),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.onAccent
                        )
                    }
                }
            }

            Text(
                text = countText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(VgmIconSize.TouchTarget)
                    .testTag("video_folder_options_${folder.key}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.videos_folder_options_desc, folder.name),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(VgmIconSize.Small)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = VgmShapes.Medium,
                containerColor = colors.surfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.videos_menu_hide_folder), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(VgmIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onHideFolder()
                    },
                    modifier = Modifier.testTag("video_folder_hide_${folder.key}")
                )
            }
        }
    }
}

@Composable
internal fun VideoListContent(
    videos: List<Video>,
    favoriteVideoIds: Set<Long>,
    isSelectionMode: Boolean,
    selectedVideoIds: Set<Long>,
    useTrashDeleteLabel: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyBody: String,
    onVideoClick: (Video) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit
) {
    if (videos.isEmpty()) {
        VideoEmptyStateView(
            icon = emptyIcon,
            title = emptyTitle,
            body = emptyBody,
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("videos_flat_list"),
            contentPadding = PaddingValues(top = VgmSpacing.Xs, bottom = bottomOverlayPadding + VgmSpacing.Lg)
        ) {
            items(
                items = videos,
                key = { it.id },
                contentType = { "video_row" }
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
                        if (isSelectionMode) onToggleVideoSelection(video.id) else onVideoClick(video)
                    },
                    onLongClick = {
                        if (isSelectionMode) onToggleVideoSelection(video.id) else onEnterSelectionMode(video.id)
                    },
                    onPlay = { onVideoClick(video) },
                    onInfo = { onShowVideoInfo(video) },
                    onShare = { onShareVideos(listOf(video)) },
                    onRename = { onRequestRenameVideo(video) },
                    onDelete = { onRequestDeleteVideos(listOf(video)) }
                )
            }
        }
    }
}

@Composable
internal fun VideoEmptyStateView(
    icon: ImageVector,
    title: String,
    body: String,
    bottomOverlayPadding: Dp
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomOverlayPadding),
        contentAlignment = Alignment.Center
    ) {
        VgmQuietEmptyState(
            icon = icon,
            message = title,
            supportingText = body
        )
    }
}

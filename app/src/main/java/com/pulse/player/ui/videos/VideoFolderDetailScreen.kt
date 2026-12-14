package com.pulse.player.ui.videos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoFolder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoFolderDetailScreen(
    folder: VideoFolder?,
    isRefreshing: Boolean,
    isSelectionMode: Boolean,
    selectedVideoIds: Set<Long>,
    favoriteVideoIds: Set<Long> = emptySet(),
    useTrashDeleteLabel: Boolean = false,
    bottomOverlayPadding: Dp,
    onBack: () -> Unit,
    onMarkFolderSeen: (VideoFolder) -> Unit,
    onRefresh: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onVideoClick: (Video, List<Video>) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onSelectAll: (List<Video>) -> Unit,
    onExitSelectionMode: () -> Unit,
    onToggleFavorite: (Video) -> Unit = {},
    onAddSelectedToFavorites: (List<Video>) -> Unit = {},
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit,
    modifier: Modifier = Modifier
) {
    val videos = folder?.videos.orEmpty()

    LaunchedEffect(folder?.key, videos.size) {
        if (folder != null && folder.hasNewVideos) {
            onMarkFolderSeen(folder)
        }
    }

    BackHandler(enabled = isSelectionMode) {
        onExitSelectionMode()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("video_folder_detail_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            if (isSelectionMode) {
                val selectedVideos = videos.filter { it.id in selectedVideoIds }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onExitSelectionMode,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_exit_selection_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.videos_clear_selection_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = pluralStringResource(
                            R.plurals.videos_selected_count,
                            selectedVideos.size,
                            selectedVideos.size
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    IconButton(
                        onClick = { onSelectAll(videos) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_select_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelectAll,
                            contentDescription = stringResource(R.string.videos_select_all_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = { if (selectedVideos.isNotEmpty()) onAddSelectedToFavorites(selectedVideos) },
                        enabled = selectedVideos.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_favorite_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(R.string.videos_add_favorites_selected_desc),
                            tint = if (selectedVideos.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }

                    IconButton(
                        onClick = { if (selectedVideos.isNotEmpty()) onShareVideos(selectedVideos) },
                        enabled = selectedVideos.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_share_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.videos_share_selected_desc),
                            tint = if (selectedVideos.isNotEmpty()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }

                    IconButton(
                        onClick = { if (selectedVideos.isNotEmpty()) onRequestDeleteVideos(selectedVideos) },
                        enabled = selectedVideos.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("folder_delete_selected_button")
                    ) {
                        Icon(
                            imageVector = if (useTrashDeleteLabel) Icons.Rounded.DeleteOutline else Icons.Rounded.Delete,
                            contentDescription = stringResource(
                                if (useTrashDeleteLabel) R.string.videos_menu_move_to_trash
                                else R.string.videos_delete_selected_desc
                            ),
                            tint = if (selectedVideos.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_folder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_button_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = folder?.name ?: stringResource(R.string.videos_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countLabel = pluralStringResource(
                            R.plurals.video_count,
                            videos.size,
                            videos.size
                        )
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = onOpenSortDialog,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_folder_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.videos_sort_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        val pullRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullRefreshState,
            modifier = Modifier.fillMaxSize()
        ) {
            if (videos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.videos_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = bottomOverlayPadding + 16.dp
                        )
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
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video.id)
                                    } else {
                                        onVideoClick(video, videos)
                                    }
                                },
                                onLongClick = {
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video.id)
                                    } else {
                                        onEnterSelectionMode(video.id)
                                    }
                                },
                                onPlay = { onVideoClick(video, videos) },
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
    }
}

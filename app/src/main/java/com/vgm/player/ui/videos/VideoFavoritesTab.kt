package com.vgm.player.ui.videos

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
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.Video

@Composable
fun VideoFavoritesTabContent(
    favoriteVideos: List<Video>,
    isSelectionMode: Boolean,
    selectedVideoIds: Set<Long>,
    useTrashDeleteLabel: Boolean,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onPlayAll: (List<Video>) -> Unit,
    onShufflePlay: (List<Video>) -> Unit,
    onVideoClick: (Video, List<Video>) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onToggleVideoSelection: (Long) -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onShowVideoInfo: (Video) -> Unit,
    onShareVideos: (List<Video>) -> Unit,
    onRequestRenameVideo: (Video) -> Unit,
    onRequestDeleteVideos: (List<Video>) -> Unit
) {
    if (favoriteVideos.isEmpty()) {
        VideoEmptyStateView(
            icon = Icons.Rounded.FavoriteBorder,
            title = stringResource(R.string.videos_favorites_empty_title),
            body = stringResource(R.string.videos_favorites_empty_body),
            bottomOverlayPadding = bottomOverlayPadding
        )
        return
    }

    val countLabel = if (favoriteVideos.size == 1) {
        stringResource(R.string.videos_favorites_count_single)
    } else {
        stringResource(R.string.videos_favorites_count_plural, favoriteVideos.size)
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
                .testTag("videos_favorites_list"),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            item(key = "favorites_header", contentType = "favorites_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onPlayAll(favoriteVideos) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("favorites_play_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.videos_favorites_play_all),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FilledTonalButton(
                            onClick = { onShufflePlay(favoriteVideos) },
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("favorites_shuffle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.videos_favorites_shuffle),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            items(
                items = favoriteVideos,
                key = { "fav_${it.id}" },
                contentType = { "video_row" }
            ) { video ->
                val isSelected = video.id in selectedVideoIds
                VideoListRow(
                    video = video,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    isFavorite = true,
                    useTrashDeleteLabel = useTrashDeleteLabel,
                    onToggleFavorite = { onToggleFavorite(video) },
                    onClick = {
                        if (isSelectionMode) {
                            onToggleVideoSelection(video.id)
                        } else {
                            onVideoClick(video, favoriteVideos)
                        }
                    },
                    onLongClick = {
                        if (isSelectionMode) {
                            onToggleVideoSelection(video.id)
                        } else {
                            onEnterSelectionMode(video.id)
                        }
                    },
                    onPlay = { onVideoClick(video, favoriteVideos) },
                    onInfo = { onShowVideoInfo(video) },
                    onShare = { onShareVideos(listOf(video)) },
                    onRename = { onRequestRenameVideo(video) },
                    onDelete = { onRequestDeleteVideos(listOf(video)) }
                )
            }
        }
    }
}

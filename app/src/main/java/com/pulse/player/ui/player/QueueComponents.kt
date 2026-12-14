package com.pulse.player.ui.player

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pulse.player.R
import com.pulse.player.domain.model.QueueItem
import com.pulse.player.ui.library.isOnlineTrack
import com.pulse.player.ui.components.GlassIconButton

internal const val SONG_KEY_PREFIX = "queue_song_"

internal data class DragSwapResult(
    val targetOrderedIndex: Int,
    val offsetAdjustment: Float
)

internal fun computeDragSwap(
    listState: LazyListState,
    localQueue: List<QueueItem>,
    draggingQueueId: Long,
    currentOrderedIndex: Int,
    dragOffsetY: Float
): DragSwapResult? {
    if (currentOrderedIndex !in localQueue.indices) return null
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val draggedInfo: LazyListItemInfo = visibleItems.firstOrNull {
        it.key == "$SONG_KEY_PREFIX$draggingQueueId"
    } ?: return null

    val draggedCenter = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY
    val queueIdToIndex = localQueue.withIndex().associate { (idx, item) ->
        "$SONG_KEY_PREFIX${item.queueId}" to idx
    }

    val candidate = visibleItems.firstOrNull { target ->
        val targetIndex = queueIdToIndex[target.key] ?: return@firstOrNull false
        if (targetIndex == currentOrderedIndex) return@firstOrNull false
        val targetTop = target.offset.toFloat()
        val targetBottom = (target.offset + target.size).toFloat()
        if (dragOffsetY > 0f && targetIndex > currentOrderedIndex) {
            draggedCenter > targetTop + target.size * 0.45f
        } else if (dragOffsetY < 0f && targetIndex < currentOrderedIndex) {
            draggedCenter < targetBottom - target.size * 0.45f
        } else {
            false
        }
    } ?: return null

    val targetOrderedIndex = queueIdToIndex[candidate.key] ?: return null
    val offsetAdjustment = (candidate.offset - draggedInfo.offset).toFloat()
    return DragSwapResult(
        targetOrderedIndex = targetOrderedIndex,
        offsetAdjustment = offsetAdjustment
    )
}

@Composable
internal fun QueueTopBar(
    summaryText: String,
    hasItems: Boolean,
    onClose: () -> Unit,
    onClearClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
        ) {}

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                onClick = onClose,
                size = 42.dp,
                modifier = Modifier.testTag("queue_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.queue_close_desc),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.queue_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("queue_summary_text")
                )
            }

            if (hasItems) {
                TextButton(
                    onClick = onClearClick,
                    modifier = Modifier.testTag("queue_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.queue_clear_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun QueueSectionHeader(
    title: String,
    accented: Boolean = false,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = if (accented) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DraggableSwipeableQueueRow(
    item: QueueItem,
    orderedIndex: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    gesturesEnabledForSwipe: Boolean,
    listState: LazyListState,
    onRowClick: () -> Unit,
    onSwipeRemove: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShowSongInfo: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDragStart: (Int) -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnSwipeRemove by rememberUpdatedState(onSwipeRemove)
    val latestOrderedIndex by rememberUpdatedState(orderedIndex)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    var menuExpanded by remember { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            if (targetValue == SwipeToDismissBoxValue.StartToEnd ||
                targetValue == SwipeToDismissBoxValue.EndToStart
            ) {
                latestOnSwipeRemove()
                true
            } else {
                false
            }
        }
    )

    val rowModifier = modifier
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            translationY = if (isDragging) dragOffsetY else 0f
            scaleX = if (isDragging) 1.02f else 1f
            scaleY = if (isDragging) 1.02f else 1f
        }

    SwipeToDismissBox(
        state = dismissState,
        gesturesEnabled = gesturesEnabledForSwipe,
        modifier = rowModifier,
        backgroundContent = {
            val bgColor by animateColorAsState(
                targetValue = if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                },
                label = "swipe_bg_color"
            )
            val alignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Alignment.CenterEnd
            } else {
                Alignment.CenterStart
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    ) {
        val context = LocalContext.current
        val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
        val imageRequest = remember(item.song.albumArtUri) {
            ImageRequest.Builder(context)
                .data(item.song.albumArtUri)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .crossfade(false)
                .size(144)
                .build()
        }
        val rowShape = RoundedCornerShape(12.dp)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .clickable(onClick = onRowClick)
                .testTag("queue_item_row_${item.queueId}"),
            shape = rowShape,
            color = if (isDragging || isCurrent) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                Color.Transparent
            },
            shadowElevation = if (isDragging) 6.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = stringResource(R.string.album_art_desc, item.song.title),
                        placeholder = placeholderPainter,
                        error = placeholderPainter,
                        fallback = placeholderPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = stringResource(R.string.now_playing_indicator_desc),
                                tint = if (isPlaying) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = item.song.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = item.song.formattedDuration,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .pointerInput(item.queueId, listState) {
                            detectDragGestures(
                                onDragStart = { latestOnDragStart(latestOrderedIndex) },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    latestOnDragDelta(dragAmount.y)
                                },
                                onDragEnd = { latestOnDragEnd() },
                                onDragCancel = { latestOnDragEnd() }
                            )
                        }
                        .testTag("queue_drag_handle_${item.queueId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DragHandle,
                        contentDescription = stringResource(R.string.queue_drag_handle_desc, item.song.title),
                        tint = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_song_menu_button_${item.song.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.song_options_desc, item.song.title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_remove_from_queue)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.RemoveCircleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuExpanded = false; onSwipeRemove() },
                            modifier = Modifier.testTag("queue_menu_remove_${item.song.id}")
                        )
                        if (!item.song.isOnlineTrack) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_add_to_playlist)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = { menuExpanded = false; onAddToPlaylist() },
                                modifier = Modifier.testTag("queue_menu_add_to_playlist_${item.song.id}")
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_song_info)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuExpanded = false; onShowSongInfo() },
                            modifier = Modifier.testTag("queue_menu_song_info_${item.song.id}")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_share)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuExpanded = false; onShare() },
                            modifier = Modifier.testTag("queue_menu_share_${item.song.id}")
                        )
                        if (!item.song.isOnlineTrack) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.menu_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = { menuExpanded = false; onDelete() },
                                modifier = Modifier.testTag("queue_menu_delete_${item.song.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

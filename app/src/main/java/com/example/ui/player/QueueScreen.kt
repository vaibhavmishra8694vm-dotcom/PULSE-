package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.R
import com.example.domain.model.PlayerState
import com.example.domain.model.QueueItem
import com.example.domain.model.RemovedQueueItem
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import kotlinx.coroutines.launch

private const val SONG_KEY_PREFIX = "queue_song_"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    playerState: PlayerState,
    onClose: () -> Unit,
    onPlayQueueItem: (Long) -> Unit,
    onMoveQueueItem: (fromOrderedIndex: Int, toOrderedIndex: Int) -> Unit,
    onRemoveQueueItem: (Long) -> RemovedQueueItem?,
    onRestoreQueueItem: (RemovedQueueItem) -> Unit,
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showClearDialog by remember { mutableStateOf(false) }

    var localQueue by remember { mutableStateOf(playerState.orderedQueue) }
    var draggingQueueId by remember { mutableStateOf<Long?>(null) }
    var dragStartOrderedIndex by remember { mutableIntStateOf(-1) }
    var currentDragOrderedIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playerState.orderedQueue, draggingQueueId) {
        if (draggingQueueId == null) {
            localQueue = playerState.orderedQueue
        }
    }

    LaunchedEffect(playerState.currentSong, playerState.orderedQueue.size) {
        if (playerState.currentSong == null || playerState.orderedQueue.isEmpty()) {
            onClose()
        }
    }

    BackHandler(onBack = onClose)

    val currentQueueId = playerState.orderedQueue
        .getOrNull(playerState.currentQueueIndex)
        ?.queueId
        ?: playerState.currentSong?.id

    val currentIndexInLocal = remember(localQueue, currentQueueId, playerState.currentQueueIndex) {
        val byQueueId = localQueue.indexOfFirst { it.queueId == currentQueueId }
        if (byQueueId >= 0) {
            byQueueId
        } else {
            playerState.currentQueueIndex.coerceIn(-1, localQueue.lastIndex)
        }
    }

    var hasAutoScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(localQueue.isNotEmpty(), currentIndexInLocal) {
        if (!hasAutoScrolled && localQueue.isNotEmpty() && currentIndexInLocal >= 0) {
            hasAutoScrolled = true
            val targetLazyIndex = if (currentIndexInLocal > 0) {
                1 + currentIndexInLocal
            } else {
                0
            }
            listState.scrollToItem(targetLazyIndex.coerceAtLeast(0))
        }
    }

    val summaryText = remember(localQueue) {
        PlayerState.formatQueueSummary(localQueue.map { it.song })
    }

    val previousItems = remember(localQueue, currentIndexInLocal) {
        if (currentIndexInLocal > 0) localQueue.subList(0, currentIndexInLocal) else emptyList()
    }
    val nowPlayingItem = remember(localQueue, currentIndexInLocal) {
        localQueue.getOrNull(currentIndexInLocal)
    }
    val upNextItems = remember(localQueue, currentIndexInLocal) {
        if (currentIndexInLocal >= 0 && currentIndexInLocal < localQueue.lastIndex) {
            localQueue.subList(currentIndexInLocal + 1, localQueue.size)
        } else if (currentIndexInLocal < 0) {
            localQueue
        } else {
            emptyList()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("queue_screen")
    ) {
        AmbientGlassBackground()

        // 28.dp top-rounded frosted glass sheet framing the queue
        GlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = VgmGlassBase,
            containerAlpha = 0.72f,
            enableBackdropBlur = true,
            blurRadiusDp = 18f
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(20.dp),
                            containerColor = VgmGlassElevated.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            actionColor = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                topBar = {
                    QueueTopBar(
                        summaryText = summaryText,
                        hasItems = localQueue.isNotEmpty(),
                        onClose = onClose,
                        onClearClick = { showClearDialog = true }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val handleSwipeRemove: (QueueItem) -> Unit = { item ->
                        val remainingCount = localQueue.size - 1
                        val removed = onRemoveQueueItem(item.queueId)
                        if (removed != null && remainingCount > 0) {
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = context.getString(R.string.queue_removed_snackbar, removed.song.title),
                                    actionLabel = context.getString(R.string.undo_action),
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    onRestoreQueueItem(removed)
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("queue_lazy_column")
                    ) {
                        if (previousItems.isNotEmpty()) {
                            item(key = "header_previous") {
                                QueueSectionHeader(
                                    title = stringResource(R.string.queue_section_previous),
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            }

                            itemsIndexed(
                                items = previousItems,
                                key = { _, item -> "$SONG_KEY_PREFIX${item.queueId}" }
                            ) { idx, item ->
                                DraggableSwipeableQueueRow(
                                    item = item,
                                    orderedIndex = idx,
                                    isCurrent = false,
                                    isPlaying = false,
                                    isDragging = draggingQueueId == item.queueId,
                                    dragOffsetY = if (draggingQueueId == item.queueId) dragOffsetY else 0f,
                                    gesturesEnabledForSwipe = draggingQueueId == null,
                                    listState = listState,
                                    onRowClick = { onPlayQueueItem(item.queueId) },
                                    onSwipeRemove = { handleSwipeRemove(item) },
                                    onDragStart = { startIdx ->
                                        draggingQueueId = item.queueId
                                        dragStartOrderedIndex = startIdx
                                        currentDragOrderedIndex = startIdx
                                        dragOffsetY = 0f
                                    },
                                    onDragDelta = { deltaY ->
                                        dragOffsetY += deltaY
                                        val moveResult = computeDragSwap(
                                            listState = listState,
                                            localQueue = localQueue,
                                            draggingQueueId = item.queueId,
                                            currentOrderedIndex = currentDragOrderedIndex,
                                            dragOffsetY = dragOffsetY
                                        )
                                        if (moveResult != null) {
                                            val mutable = localQueue.toMutableList()
                                            val moved = mutable.removeAt(currentDragOrderedIndex)
                                            mutable.add(moveResult.targetOrderedIndex, moved)
                                            localQueue = mutable
                                            currentDragOrderedIndex = moveResult.targetOrderedIndex
                                            dragOffsetY -= moveResult.offsetAdjustment
                                        }
                                    },
                                    onDragEnd = {
                                        val from = dragStartOrderedIndex
                                        val to = currentDragOrderedIndex
                                        draggingQueueId = null
                                        dragStartOrderedIndex = -1
                                        currentDragOrderedIndex = -1
                                        dragOffsetY = 0f
                                        if (from >= 0 && to >= 0 && from != to) {
                                            onMoveQueueItem(from, to)
                                        }
                                    },
                                    modifier = if (draggingQueueId == null) {
                                        Modifier.animateItem()
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }

                        if (nowPlayingItem != null) {
                            item(key = "header_now_playing") {
                                QueueSectionHeader(
                                    title = stringResource(R.string.queue_section_now_playing),
                                    accented = true,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }

                            item(key = "$SONG_KEY_PREFIX${nowPlayingItem.queueId}") {
                                DraggableSwipeableQueueRow(
                                    item = nowPlayingItem,
                                    orderedIndex = currentIndexInLocal,
                                    isCurrent = true,
                                    isPlaying = playerState.isPlaying,
                                    isDragging = draggingQueueId == nowPlayingItem.queueId,
                                    dragOffsetY = if (draggingQueueId == nowPlayingItem.queueId) dragOffsetY else 0f,
                                    gesturesEnabledForSwipe = draggingQueueId == null,
                                    listState = listState,
                                    onRowClick = { onPlayQueueItem(nowPlayingItem.queueId) },
                                    onSwipeRemove = { handleSwipeRemove(nowPlayingItem) },
                                    onDragStart = { startIdx ->
                                        draggingQueueId = nowPlayingItem.queueId
                                        dragStartOrderedIndex = startIdx
                                        currentDragOrderedIndex = startIdx
                                        dragOffsetY = 0f
                                    },
                                    onDragDelta = { deltaY ->
                                        dragOffsetY += deltaY
                                        val moveResult = computeDragSwap(
                                            listState = listState,
                                            localQueue = localQueue,
                                            draggingQueueId = nowPlayingItem.queueId,
                                            currentOrderedIndex = currentDragOrderedIndex,
                                            dragOffsetY = dragOffsetY
                                        )
                                        if (moveResult != null) {
                                            val mutable = localQueue.toMutableList()
                                            val moved = mutable.removeAt(currentDragOrderedIndex)
                                            mutable.add(moveResult.targetOrderedIndex, moved)
                                            localQueue = mutable
                                            currentDragOrderedIndex = moveResult.targetOrderedIndex
                                            dragOffsetY -= moveResult.offsetAdjustment
                                        }
                                    },
                                    onDragEnd = {
                                        val from = dragStartOrderedIndex
                                        val to = currentDragOrderedIndex
                                        draggingQueueId = null
                                        dragStartOrderedIndex = -1
                                        currentDragOrderedIndex = -1
                                        dragOffsetY = 0f
                                        if (from >= 0 && to >= 0 && from != to) {
                                            onMoveQueueItem(from, to)
                                        }
                                    },
                                    modifier = if (draggingQueueId == null) {
                                        Modifier.animateItem()
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }

                        item(key = "header_up_next") {
                            QueueSectionHeader(
                                title = stringResource(R.string.queue_section_up_next),
                                modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                            )
                        }

                        if (upNextItems.isEmpty()) {
                            item(key = "up_next_empty") {
                                Text(
                                    text = stringResource(R.string.queue_up_next_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 12.dp)
                                        .testTag("queue_up_next_empty")
                                )
                            }
                        } else {
                            val upNextBaseIndex = (currentIndexInLocal + 1).coerceAtLeast(0)
                            itemsIndexed(
                                items = upNextItems,
                                key = { _, item -> "$SONG_KEY_PREFIX${item.queueId}" }
                            ) { idx, item ->
                                val orderedIndex = upNextBaseIndex + idx
                                DraggableSwipeableQueueRow(
                                    item = item,
                                    orderedIndex = orderedIndex,
                                    isCurrent = false,
                                    isPlaying = false,
                                    isDragging = draggingQueueId == item.queueId,
                                    dragOffsetY = if (draggingQueueId == item.queueId) dragOffsetY else 0f,
                                    gesturesEnabledForSwipe = draggingQueueId == null,
                                    listState = listState,
                                    onRowClick = { onPlayQueueItem(item.queueId) },
                                    onSwipeRemove = { handleSwipeRemove(item) },
                                    onDragStart = { startIdx ->
                                        draggingQueueId = item.queueId
                                        dragStartOrderedIndex = startIdx
                                        currentDragOrderedIndex = startIdx
                                        dragOffsetY = 0f
                                    },
                                    onDragDelta = { deltaY ->
                                        dragOffsetY += deltaY
                                        val moveResult = computeDragSwap(
                                            listState = listState,
                                            localQueue = localQueue,
                                            draggingQueueId = item.queueId,
                                            currentOrderedIndex = currentDragOrderedIndex,
                                            dragOffsetY = dragOffsetY
                                        )
                                        if (moveResult != null) {
                                            val mutable = localQueue.toMutableList()
                                            val moved = mutable.removeAt(currentDragOrderedIndex)
                                            mutable.add(moveResult.targetOrderedIndex, moved)
                                            localQueue = mutable
                                            currentDragOrderedIndex = moveResult.targetOrderedIndex
                                            dragOffsetY -= moveResult.offsetAdjustment
                                        }
                                    },
                                    onDragEnd = {
                                        val from = dragStartOrderedIndex
                                        val to = currentDragOrderedIndex
                                        draggingQueueId = null
                                        dragStartOrderedIndex = -1
                                        currentDragOrderedIndex = -1
                                        dragOffsetY = 0f
                                        if (from >= 0 && to >= 0 && from != to) {
                                            onMoveQueueItem(from, to)
                                        }
                                    },
                                    modifier = if (draggingQueueId == null) {
                                        Modifier.animateItem()
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = VgmGlassElevated.copy(alpha = 0.96f),
            title = {
                Text(
                    text = stringResource(R.string.queue_clear_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.queue_clear_dialog_body, localQueue.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearQueue()
                        onClose()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("queue_clear_confirm_button")
                ) {
                    Text(stringResource(R.string.queue_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.testTag("queue_clear_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

private data class DragSwapResult(
    val targetOrderedIndex: Int,
    val offsetAdjustment: Float
)

private fun computeDragSwap(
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
private fun QueueTopBar(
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
        // Centered pill drag handle
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.24f),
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
                GlassSurface(
                    shape = CircleShape,
                    containerColor = VgmGlassElevated,
                    containerAlpha = 0.65f,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClearClick)
                        .testTag("queue_clear_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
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
}

@Composable
private fun QueueSectionHeader(
    title: String,
    accented: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        shape = CircleShape,
        containerColor = if (accented) MaterialTheme.colorScheme.primaryContainer else VgmGlassElevated,
        containerAlpha = if (accented) 0.55f else 0.45f,
        accentBorderColor = if (accented) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else null,
        modifier = modifier
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (accented) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DraggableSwipeableQueueRow(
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
        val rowShape = RoundedCornerShape(20.dp)

        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .clickable(onClick = onRowClick)
                .testTag("queue_item_row_${item.queueId}"),
            shape = rowShape,
            containerColor = if (isDragging || isCurrent) VgmGlassElevated else VgmGlassBase,
            containerAlpha = if (isDragging) 0.88f else if (isCurrent) 0.72f else 0.56f,
            tintColor = if (isCurrent) MaterialTheme.colorScheme.primary else null,
            accentBorderColor = when {
                isDragging || isCurrent -> MaterialTheme.colorScheme.primary
                else -> null
            },
            shadowElevation = if (isDragging) 12.dp else 0.dp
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
                        model = ImageRequest.Builder(context)
                            .data(item.song.albumArtUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(
                            R.string.album_art_desc,
                            item.song.title
                        ),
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
                                    MaterialTheme.colorScheme.onSurface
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
                                onDragStart = {
                                    latestOnDragStart(latestOrderedIndex)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    latestOnDragDelta(dragAmount.y)
                                },
                                onDragEnd = {
                                    latestOnDragEnd()
                                },
                                onDragCancel = {
                                    latestOnDragEnd()
                                }
                            )
                        }
                        .testTag("queue_drag_handle_${item.queueId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DragHandle,
                        contentDescription = stringResource(
                            R.string.queue_drag_handle_desc,
                            item.song.title
                        ),
                        tint = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

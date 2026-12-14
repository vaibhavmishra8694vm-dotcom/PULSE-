package com.pulse.player.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.QueueItem
import com.pulse.player.domain.model.RemovedQueueItem
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.launch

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
    onAddToPlaylist: (Song) -> Unit = {},
    onShowSongInfo: (Song) -> Unit = {},
    onShare: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    externalSnackbarMessage: String? = null,
    onConsumeExternalSnackbar: () -> Unit = {},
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

    LaunchedEffect(externalSnackbarMessage) {
        val msg = externalSnackbarMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Short
        )
        onConsumeExternalSnackbar()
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
            val targetLazyIndex = if (currentIndexInLocal > 0) 1 + currentIndexInLocal else 0
            listState.scrollToItem(targetLazyIndex.coerceAtLeast(0))
        }
    }

    val totalQueueDurationMs = remember(localQueue) {
        localQueue.sumOf { it.song.durationMs.coerceAtLeast(0L) }
    }
    val songCountLabel = pluralStringResource(R.plurals.song_count, localQueue.size, localQueue.size)
    val totalQueueMinutes = (totalQueueDurationMs / 60_000L).toInt()
    val durationSummaryLabel = when {
        totalQueueDurationMs <= 0L -> stringResource(R.string.duration_zero_min)
        totalQueueMinutes < 1 -> stringResource(R.string.duration_less_than_min)
        totalQueueMinutes >= 60 -> {
            val hours = totalQueueMinutes / 60
            val mins = totalQueueMinutes % 60
            if (mins == 0) {
                stringResource(R.string.duration_hr, hours)
            } else {
                stringResource(R.string.duration_hr_min, hours, mins)
            }
        }
        else -> stringResource(R.string.duration_min, totalQueueMinutes)
    }
    val summaryText = "$songCountLabel • $durationSummaryLabel"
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

    val handleDragStart: (Long, Int) -> Unit = { queueId, startIdx ->
        draggingQueueId = queueId
        dragStartOrderedIndex = startIdx
        currentDragOrderedIndex = startIdx
        dragOffsetY = 0f
    }
    val handleDragDelta: (Long, Float) -> Unit = { queueId, deltaY ->
        dragOffsetY += deltaY
        val moveResult = computeDragSwap(
            listState = listState,
            localQueue = localQueue,
            draggingQueueId = queueId,
            currentOrderedIndex = currentDragOrderedIndex,
            dragOffsetY = dragOffsetY
        )
        if (moveResult != null) {
            val mutable = localQueue.toMutableList()
            if (currentDragOrderedIndex in mutable.indices && moveResult.targetOrderedIndex in mutable.indices) {
                val moved = mutable.removeAt(currentDragOrderedIndex)
                mutable.add(moveResult.targetOrderedIndex, moved)
                localQueue = mutable
                currentDragOrderedIndex = moveResult.targetOrderedIndex
                dragOffsetY -= moveResult.offsetAdjustment
            }
        }
    }
    val handleDragEnd: () -> Unit = {
        val from = dragStartOrderedIndex
        val to = currentDragOrderedIndex
        draggingQueueId = null
        dragStartOrderedIndex = -1
        currentDragOrderedIndex = -1
        dragOffsetY = 0f
        if (from >= 0 && to >= 0 && from != to) {
            onMoveQueueItem(from, to)
        }
    }

    val colors = com.pulse.player.ui.theme.PulseTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("queue_screen")
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 8.dp),
            shape = com.pulse.player.ui.theme.PulseShapes.SheetTop,
            color = colors.surface
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = com.pulse.player.ui.theme.PulseShapes.Medium,
                            containerColor = colors.snackbarBackground,
                            contentColor = colors.snackbarContent,
                            actionColor = colors.accent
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
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("queue_lazy_column")
                    ) {
                        if (previousItems.isNotEmpty()) {
                            item(key = "header_previous", contentType = "queue_section_header") {
                                QueueSectionHeader(
                                    title = stringResource(R.string.queue_section_previous),
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            }

                            itemsIndexed(
                                items = previousItems,
                                key = { _, item -> "$SONG_KEY_PREFIX${item.queueId}" },
                                contentType = { _, _ -> "queue_song_row" }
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
                                    onAddToPlaylist = { onAddToPlaylist(item.song) },
                                    onShowSongInfo = { onShowSongInfo(item.song) },
                                    onShare = { onShare(item.song) },
                                    onDelete = { onDeleteSong(item.song) },
                                    onDragStart = { startIdx -> handleDragStart(item.queueId, startIdx) },
                                    onDragDelta = { deltaY -> handleDragDelta(item.queueId, deltaY) },
                                    onDragEnd = handleDragEnd,
                                    modifier = if (draggingQueueId == null) Modifier.animateItem() else Modifier
                                )
                            }
                        }

                        if (nowPlayingItem != null) {
                            item(key = "header_now_playing", contentType = "queue_section_header") {
                                QueueSectionHeader(
                                    title = stringResource(R.string.queue_section_now_playing),
                                    accented = true,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }

                            item(
                                key = "$SONG_KEY_PREFIX${nowPlayingItem.queueId}",
                                contentType = "queue_song_row"
                            ) {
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
                                    onAddToPlaylist = { onAddToPlaylist(nowPlayingItem.song) },
                                    onShowSongInfo = { onShowSongInfo(nowPlayingItem.song) },
                                    onShare = { onShare(nowPlayingItem.song) },
                                    onDelete = { onDeleteSong(nowPlayingItem.song) },
                                    onDragStart = { startIdx -> handleDragStart(nowPlayingItem.queueId, startIdx) },
                                    onDragDelta = { deltaY -> handleDragDelta(nowPlayingItem.queueId, deltaY) },
                                    onDragEnd = handleDragEnd,
                                    modifier = if (draggingQueueId == null) Modifier.animateItem() else Modifier
                                )
                            }
                        }

                        item(key = "header_up_next", contentType = "queue_section_header") {
                            QueueSectionHeader(
                                title = stringResource(R.string.queue_section_up_next),
                                modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                            )
                        }

                        if (upNextItems.isEmpty()) {
                            item(key = "up_next_empty", contentType = "queue_empty") {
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
                                key = { _, item -> "$SONG_KEY_PREFIX${item.queueId}" },
                                contentType = { _, _ -> "queue_song_row" }
                            ) { idx, item ->
                                DraggableSwipeableQueueRow(
                                    item = item,
                                    orderedIndex = upNextBaseIndex + idx,
                                    isCurrent = false,
                                    isPlaying = false,
                                    isDragging = draggingQueueId == item.queueId,
                                    dragOffsetY = if (draggingQueueId == item.queueId) dragOffsetY else 0f,
                                    gesturesEnabledForSwipe = draggingQueueId == null,
                                    listState = listState,
                                    onRowClick = { onPlayQueueItem(item.queueId) },
                                    onSwipeRemove = { handleSwipeRemove(item) },
                                    onAddToPlaylist = { onAddToPlaylist(item.song) },
                                    onShowSongInfo = { onShowSongInfo(item.song) },
                                    onShare = { onShare(item.song) },
                                    onDelete = { onDeleteSong(item.song) },
                                    onDragStart = { startIdx -> handleDragStart(item.queueId, startIdx) },
                                    onDragDelta = { deltaY -> handleDragDelta(item.queueId, deltaY) },
                                    onDragEnd = handleDragEnd,
                                    modifier = if (draggingQueueId == null) Modifier.animateItem() else Modifier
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
            shape = com.pulse.player.ui.theme.PulseShapes.Dialog,
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.queue_clear_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = pluralStringResource(
                        R.plurals.queue_clear_dialog_body,
                        localQueue.size,
                        localQueue.size
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showClearDialog = false
                        onClearQueue()
                        onClose()
                    },
                    shape = com.pulse.player.ui.theme.PulseShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.destructive,
                        contentColor = colors.onAccent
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
                    Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
                }
            }
        )
    }
}

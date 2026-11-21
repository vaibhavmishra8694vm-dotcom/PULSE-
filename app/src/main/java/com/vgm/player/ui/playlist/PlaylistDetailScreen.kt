package com.vgm.player.ui.playlist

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.RemovedPlaylistSong
import com.vgm.player.domain.model.Song
import kotlinx.coroutines.launch

private const val PLAYLIST_SONG_KEY_PREFIX = "playlist_song_"

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist?,
    currentSongId: Long?,
    isPlaying: Boolean,
    bottomOverlayPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: (Playlist) -> Unit,
    onShufflePlay: (Playlist) -> Unit,
    onSongClick: (Playlist, Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onReorderSongs: (Long, List<Long>) -> Unit,
    onRemoveSong: suspend (Long, Song) -> RemovedPlaylistSong?,
    onRestoreSong: (RemovedPlaylistSong) -> Unit,
    onDeleteSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var topMenuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    var localSongs by remember(playlist?.id) { mutableStateOf(playlist?.songs ?: emptyList()) }
    var draggingSongId by remember { mutableStateOf<Long?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var currentDragIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var restoreGeneration by remember { mutableIntStateOf(0) }

    LaunchedEffect(playlist?.songs, draggingSongId) {
        if (draggingSongId == null && playlist != null) {
            localSongs = playlist.songs
        }
    }

    val handleRemoveSong: (Song) -> Unit = { song ->
        val activePlaylist = playlist
        if (activePlaylist != null) {
            localSongs = localSongs.filterNot { it.id == song.id }
            coroutineScope.launch {
                val removed = onRemoveSong(activePlaylist.id, song)
                if (removed != null) {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.playlist_removed_song_snackbar,
                            removed.song.title,
                            removed.playlistName
                        ),
                        actionLabel = context.getString(R.string.undo_action),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        restoreGeneration++
                        onRestoreSong(removed)
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("playlist_detail_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("playlist_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_button_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = playlist?.name ?: stringResource(R.string.library_playlists_section),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (playlist != null) {
                        Box {
                            IconButton(
                                onClick = { topMenuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("playlist_detail_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(
                                        R.string.playlist_options_desc,
                                        playlist.name
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            DropdownMenu(
                                expanded = topMenuExpanded,
                                onDismissRequest = { topMenuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_rename_playlist)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        topMenuExpanded = false
                                        showRenameDialog = true
                                    },
                                    modifier = Modifier.testTag("playlist_menu_rename")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.menu_delete_playlist),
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
                                    onClick = {
                                        topMenuExpanded = false
                                        showDeleteDialog = true
                                    },
                                    modifier = Modifier.testTag("playlist_menu_delete")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            }

            if (playlist == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomOverlayPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.playlist_empty_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("playlist_detail_songs_list"),
                        contentPadding = PaddingValues(
                            start = 8.dp,
                            end = 8.dp,
                            top = 8.dp,
                            bottom = bottomOverlayPadding + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item(key = "playlist_header") {
                            PlaylistDetailHeader(
                                playlist = playlist,
                                songs = localSongs,
                                onPlayAll = { onPlayAll(playlist) },
                                onShufflePlay = { onShufflePlay(playlist) }
                            )
                        }

                        if (localSongs.isEmpty()) {
                            item(key = "playlist_empty_state") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 28.dp, vertical = 32.dp)
                                        .testTag("playlist_empty_state"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.playlist_empty_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.playlist_empty_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = localSongs,
                                key = { _, song -> "$PLAYLIST_SONG_KEY_PREFIX${song.id}" }
                            ) { index, song ->
                                val isCurrent = currentSongId == song.id
                                key(song.id, restoreGeneration) {
                                    PlaylistSongRow(
                                        song = song,
                                        songIndex = index,
                                        isCurrentSong = isCurrent,
                                        isPlaying = isCurrent && isPlaying,
                                        isDragging = draggingSongId == song.id,
                                        dragOffsetY = if (draggingSongId == song.id) dragOffsetY else 0f,
                                        gesturesEnabledForSwipe = draggingSongId == null,
                                        listState = listState,
                                        onClick = { onSongClick(playlist, song) },
                                        onPlayNext = { onPlayNext(song) },
                                        onAddToQueue = { onAddToQueue(song) },
                                        onAddToPlaylist = { onAddToPlaylist(song) },
                                        onRemoveFromPlaylist = { handleRemoveSong(song) },
                                        onSongInfo = { onSongInfo(song) },
                                        onShare = { onShare(song) },
                                        onDelete = { onDeleteSong(song) },
                                        onDragStart = { startIdx ->
                                            draggingSongId = song.id
                                            dragStartIndex = startIdx
                                            currentDragIndex = startIdx
                                            dragOffsetY = 0f
                                        },
                                        onDragDelta = { deltaY ->
                                            dragOffsetY += deltaY
                                            val moveResult = computePlaylistDragSwap(
                                                listState = listState,
                                                localSongs = localSongs,
                                                draggingSongId = song.id,
                                                currentIndex = currentDragIndex,
                                                dragOffsetY = dragOffsetY
                                            )
                                            if (moveResult != null) {
                                                val mutable = localSongs.toMutableList()
                                                val moved = mutable.removeAt(currentDragIndex)
                                                mutable.add(moveResult.targetIndex, moved)
                                                localSongs = mutable
                                                currentDragIndex = moveResult.targetIndex
                                                dragOffsetY -= moveResult.offsetAdjustment
                                            }
                                        },
                                        onDragEnd = {
                                            val from = dragStartIndex
                                            val to = currentDragIndex
                                            draggingSongId = null
                                            dragStartIndex = -1
                                            currentDragIndex = -1
                                            dragOffsetY = 0f
                                            if (from >= 0 && to >= 0 && from != to) {
                                                onReorderSongs(playlist.id, localSongs.map { it.id })
                                            }
                                        },
                                        modifier = if (draggingSongId == null) {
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

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = bottomOverlayPadding + 8.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                actionColor = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showRenameDialog && playlist != null) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_rename_title),
            confirmLabel = stringResource(R.string.rename_button),
            initialName = playlist.name,
            onConfirm = { trimmed ->
                showRenameDialog = false
                onRenamePlaylist(playlist.id, trimmed)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showDeleteDialog && playlist != null) {
        DeletePlaylistDialog(
            playlist = playlist,
            onConfirmDelete = {
                showDeleteDialog = false
                onDeletePlaylist(playlist)
                onBack()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun PlaylistDetailHeader(
    playlist: Playlist,
    songs: List<Song>,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit
) {
    val artUris = remember(songs) {
        songs.mapNotNull { it.albumArtUri?.takeIf { uri -> uri.isNotBlank() } }
            .distinct()
            .take(4)
    }
    val totalDurationFormatted = remember(songs) {
        Song.formatDuration(songs.sumOf { it.durationMs })
    }
    val countLabel = when (songs.size) {
        0 -> stringResource(R.string.song_count_zero)
        1 -> stringResource(R.string.song_count_single)
        else -> stringResource(R.string.song_count_header, songs.size)
    }
    val metaText = if (songs.isEmpty()) {
        countLabel
    } else {
        "$countLabel • $totalDurationFormatted"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlaylistCollageCover(
            artUris = artUris,
            contentDescription = stringResource(R.string.album_art_desc, playlist.name),
            cornerRadius = 14.dp,
            imageSizePx = 512,
            modifier = Modifier
                .size(180.dp)
                .testTag("playlist_detail_collage_cover")
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = playlist.name,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("playlist_detail_title")
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = metaText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("playlist_detail_meta")
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlayAll,
                enabled = songs.isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("playlist_play_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.playlist_play_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            OutlinedButton(
                onClick = onShufflePlay,
                enabled = songs.isNotEmpty(),
                shape = CircleShape,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onBackground
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("playlist_shuffle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.playlist_shuffle_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

private data class PlaylistDragSwapResult(
    val targetIndex: Int,
    val offsetAdjustment: Float
)

private fun computePlaylistDragSwap(
    listState: LazyListState,
    localSongs: List<Song>,
    draggingSongId: Long,
    currentIndex: Int,
    dragOffsetY: Float
): PlaylistDragSwapResult? {
    if (currentIndex !in localSongs.indices) return null
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val draggedInfo: LazyListItemInfo = visibleItems.firstOrNull {
        it.key == "$PLAYLIST_SONG_KEY_PREFIX$draggingSongId"
    } ?: return null

    val draggedCenter = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY
    val songIdToIndex = localSongs.withIndex().associate { (idx, item) ->
        "$PLAYLIST_SONG_KEY_PREFIX${item.id}" to idx
    }

    val candidate = visibleItems.firstOrNull { target ->
        val targetIndex = songIdToIndex[target.key] ?: return@firstOrNull false
        if (targetIndex == currentIndex) return@firstOrNull false
        val targetTop = target.offset.toFloat()
        val targetBottom = (target.offset + target.size).toFloat()
        if (dragOffsetY > 0f && targetIndex > currentIndex) {
            draggedCenter > targetTop + target.size * 0.45f
        } else if (dragOffsetY < 0f && targetIndex < currentIndex) {
            draggedCenter < targetBottom - target.size * 0.45f
        } else {
            false
        }
    } ?: return null

    val targetIndex = songIdToIndex[candidate.key] ?: return null
    val offsetAdjustment = (candidate.offset - draggedInfo.offset).toFloat()
    return PlaylistDragSwapResult(
        targetIndex = targetIndex,
        offsetAdjustment = offsetAdjustment
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistSongRow(
    song: Song,
    songIndex: Int,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    gesturesEnabledForSwipe: Boolean,
    listState: LazyListState,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onSongInfo: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDragStart: (Int) -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnRemove by rememberUpdatedState(onRemoveFromPlaylist)
    val latestSongIndex by rememberUpdatedState(songIndex)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    var menuExpanded by remember { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            if (targetValue == SwipeToDismissBoxValue.StartToEnd ||
                targetValue == SwipeToDismissBoxValue.EndToStart
            ) {
                latestOnRemove()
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
                label = "playlist_swipe_bg"
            )
            val alignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Alignment.CenterEnd
            } else {
                Alignment.CenterStart
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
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
        val imageRequest = remember(song.albumArtUri) {
            ImageRequest.Builder(context)
                .data(song.albumArtUri)
                .crossfade(true)
                .size(168)
                .build()
        }
        val rowShape = RoundedCornerShape(12.dp)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .clickable(onClick = onClick)
                .testTag("playlist_song_row_${song.id}"),
            shape = rowShape,
            color = if (isDragging) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.background
            },
            shadowElevation = if (isDragging) 6.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = stringResource(R.string.album_art_desc, song.title),
                        placeholder = placeholderPainter,
                        error = placeholderPainter,
                        fallback = placeholderPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isCurrentSong) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isCurrentSong) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isCurrentSong && isPlaying) {
                            "${song.artist} • ${song.formattedDuration}"
                        } else {
                            song.artist
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = song.formattedDuration,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .pointerInput(song.id, listState) {
                            detectDragGestures(
                                onDragStart = {
                                    latestOnDragStart(latestSongIndex)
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
                        .testTag("playlist_drag_handle_${song.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DragHandle,
                        contentDescription = stringResource(
                            R.string.playlist_drag_handle_desc,
                            song.title
                        ),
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
                            .testTag("playlist_song_menu_button_${song.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.song_options_desc, song.title),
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
                            text = { Text(stringResource(R.string.menu_play_next)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onPlayNext()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_add_to_queue)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_add_to_playlist)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.menu_remove_from_playlist),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.RemoveCircleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            },
                            modifier = Modifier.testTag("playlist_menu_remove_${song.id}")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_song_info)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSongInfo()
                            }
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
                            onClick = {
                                menuExpanded = false
                                onShare()
                            }
                        )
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
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("playlist_menu_delete_${song.id}")
                        )
                    }
                }
            }
        }
    }
}

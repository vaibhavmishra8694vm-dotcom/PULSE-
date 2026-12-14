package com.pulse.player.ui.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.components.PulseQuietEmptyState
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.launch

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
    val colors = PulseTheme.colors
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
                        .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(PulseIconSize.TouchTarget)
                            .testTag("playlist_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_button_desc),
                            tint = colors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(PulseSpacing.Xs))

                    Text(
                        text = playlist?.name ?: stringResource(R.string.library_playlists_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (playlist != null) {
                        Box {
                            IconButton(
                                onClick = { topMenuExpanded = true },
                                modifier = Modifier
                                    .size(PulseIconSize.TouchTarget)
                                    .testTag("playlist_detail_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(
                                        R.string.playlist_options_desc,
                                        playlist.name
                                    ),
                                    tint = colors.textPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = topMenuExpanded,
                                onDismissRequest = { topMenuExpanded = false },
                                shape = PulseShapes.Medium,
                                containerColor = colors.surfaceElevated
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.menu_rename_playlist),
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = colors.textSecondary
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
                                            color = colors.destructive
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = null,
                                            tint = colors.destructive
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
                        color = colors.textSecondary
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
                            start = PulseSpacing.Sm,
                            end = PulseSpacing.Sm,
                            top = PulseSpacing.Sm,
                            bottom = bottomOverlayPadding + PulseSpacing.Xl
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item(key = "playlist_header", contentType = "playlist_header") {
                            PlaylistDetailHeader(
                                playlist = playlist,
                                songs = localSongs,
                                onPlayAll = { onPlayAll(playlist) },
                                onShufflePlay = { onShufflePlay(playlist) }
                            )
                        }

                        if (localSongs.isEmpty()) {
                            item(key = "playlist_empty_state", contentType = "playlist_empty") {
                                PulseQuietEmptyState(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    message = stringResource(R.string.playlist_empty_title),
                                    supportingText = stringResource(R.string.playlist_empty_body),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("playlist_empty_state")
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = localSongs,
                                key = { _, song -> "$PLAYLIST_SONG_KEY_PREFIX${song.id}" },
                                contentType = { _, _ -> "playlist_song_row" }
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
                                                if (currentDragIndex in mutable.indices && moveResult.targetIndex in mutable.indices) {
                                                    val moved = mutable.removeAt(currentDragIndex)
                                                    mutable.add(moveResult.targetIndex, moved)
                                                    localSongs = mutable
                                                    currentDragIndex = moveResult.targetIndex
                                                    dragOffsetY -= moveResult.offsetAdjustment
                                                }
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
                .padding(start = PulseSpacing.Lg, end = PulseSpacing.Lg, bottom = bottomOverlayPadding + PulseSpacing.Sm)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = PulseShapes.Medium,
                containerColor = colors.snackbarBackground,
                contentColor = colors.snackbarContent,
                actionColor = colors.accent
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

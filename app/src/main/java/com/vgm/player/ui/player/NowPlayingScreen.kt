package com.vgm.player.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.player.AudioOutputCategory
import com.vgm.player.player.AudioOutputHelper
import com.vgm.player.ui.components.AmbientGlassBackground
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun NowPlayingScreen(
    playerState: PlayerState,
    likedSongIds: Set<Long>,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleFavorite: (Song, (Boolean) -> Unit) -> Unit,
    onExcludeCurrentTrack: (Long) -> RemovedQueueItem?,
    onRestoreQueueItem: (RemovedQueueItem) -> Unit,
    onLastSongExcluded: (RemovedQueueItem) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSelectAudioOutputDevice: (Int?) -> Unit,
    onLoadLyrics: suspend (Song) -> SongLyrics,
    onOpenQueue: () -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onGoToAlbum: (Song) -> Unit,
    onGoToArtist: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    externalSnackbarMessage: String? = null,
    onConsumeExternalSnackbar: () -> Unit = {},
    dynamicAlbumArtColors: Boolean = true,
    keepScreenOn: Boolean = false,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    val currentSong = playerState.currentSong

    LaunchedEffect(currentSong) {
        if (currentSong == null) {
            onClose()
        }
    }

    if (currentSong == null) return

    BackHandler(onBack = onClose)

    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        val previous = view.keepScreenOn
        view.keepScreenOn = keepScreenOn
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = rememberDynamicNowPlayingColors(
        albumArtUri = currentSong.albumArtUri,
        enabled = dynamicAlbumArtColors
    )
    var slideDirection by remember { mutableIntStateOf(1) }

    var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
    var showAudioOutputDialog by rememberSaveable { mutableStateOf(false) }
    var showFullLyrics by rememberSaveable { mutableStateOf(false) }
    var songLyrics by remember(currentSong.id) { mutableStateOf<SongLyrics>(SongLyrics.Loading) }

    LaunchedEffect(currentSong.id) {
        songLyrics = SongLyrics.Loading
        songLyrics = onLoadLyrics(currentSong)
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

    val isLiked = currentSong.id in likedSongIds

    val hasDynamicTint = dynamicAlbumArtColors && !currentSong.albumArtUri.isNullOrBlank()
    val verticalTintOverlay = if (hasDynamicTint) {
        Brush.verticalGradient(
            colors = listOf(
                colors.backgroundTop.copy(alpha = 0.55f),
                colors.backgroundMiddle.copy(alpha = 0.25f),
                Color.Transparent
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Transparent)
        )
    }

    val handleLikeClick: () -> Unit = {
        onToggleFavorite(currentSong) { nowLiked ->
            coroutineScope.launch {
                val msg = if (nowLiked) {
                    context.getString(R.string.liked_added_snackbar, currentSong.title)
                } else {
                    context.getString(R.string.liked_removed_snackbar, currentSong.title)
                }
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = msg,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    val handleExcludeClick: () -> Unit = {
        val currentQueueItem = playerState.orderedQueue.getOrNull(playerState.currentQueueIndex)
            ?: playerState.orderedQueue.firstOrNull { it.song.id == currentSong.id }
        if (currentQueueItem != null) {
            val isLastTrack = playerState.orderedQueue.size <= 1
            val removed = onExcludeCurrentTrack(currentQueueItem.queueId)
            if (removed != null) {
                if (isLastTrack) {
                    onLastSongExcluded(removed)
                } else {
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
        }
    }

    val activeOutputCategory = remember(context, playerState.activeAudioDeviceId) {
        val devices = AudioOutputHelper.getAvailableOutputDevices(context, playerState.activeAudioDeviceId)
        devices.firstOrNull { it.isSelected }?.category ?: AudioOutputCategory.DEFAULT
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("now_playing_screen")
    ) {
        AmbientGlassBackground(
            dynamicGlowColor = if (hasDynamicTint) colors.accent else null,
            glowIntensity = if (hasDynamicTint) 1.15f else 0f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(verticalTintOverlay)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
            ) {
                val isLandscape = maxWidth > maxHeight

                if (isLandscape) {
                    val maxArtSize = (maxHeight - 84.dp).coerceIn(140.dp, 290.dp)
                    Column(modifier = Modifier.fillMaxSize()) {
                        NowPlayingTopBar(
                            playbackSource = playerState.playbackSource,
                            repeatMode = playerState.repeatMode,
                            accentColor = colors.accent,
                            onClose = onClose,
                            onCycleRepeatMode = onCycleRepeatMode,
                            onShowSongInfo = { onShowSongInfo(currentSong) },
                            onGoToAlbum = { onGoToAlbum(currentSong) },
                            onGoToArtist = { onGoToArtist(currentSong) },
                            onAddToPlaylist = { onAddToPlaylist(currentSong) },
                            onDelete = { onDeleteSong(currentSong) }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(0.42f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center
                            ) {
                                NowPlayingArtwork(
                                    song = currentSong,
                                    accentColor = colors.accent,
                                    slideDirection = slideDirection,
                                    onSwipeNext = {
                                        slideDirection = 1
                                        onNext()
                                    },
                                    onSwipePrevious = {
                                        slideDirection = -1
                                        onPrevious()
                                    },
                                    onDoubleTapPlayPause = onTogglePlayPause,
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .aspectRatio(1f)
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NowPlayingTrackInfoRow(
                                    song = currentSong,
                                    isLiked = isLiked,
                                    accentColor = colors.accent,
                                    onToggleLike = handleLikeClick,
                                    onExcludeTrack = handleExcludeClick,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                NowPlayingControlDeck(
                                    song = currentSong,
                                    playerState = playerState,
                                    accentColor = colors.accent,
                                    onAccentColor = colors.onAccent,
                                    activeCategory = activeOutputCategory,
                                    playButtonSize = 62.dp,
                                    onSeekTo = onSeekTo,
                                    onToggleShuffle = onToggleShuffle,
                                    onOpenSleepTimer = { showSleepTimerSheet = true },
                                    onPrevious = {
                                        slideDirection = -1
                                        onPrevious()
                                    },
                                    onTogglePlayPause = onTogglePlayPause,
                                    onNext = {
                                        slideDirection = 1
                                        onNext()
                                    },
                                    onOpenAudioOutput = { showAudioOutputDialog = true },
                                    onShare = { onShare(currentSong) },
                                    onOpenQueue = onOpenQueue,
                                    playbackPositionMsFlow = playbackPositionMsFlow,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                LyricsPreviewCard(
                                    lyrics = songLyrics,
                                    fallbackPositionMs = playerState.positionMs,
                                    playbackPositionMsFlow = playbackPositionMsFlow,
                                    onClick = { showFullLyrics = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    val artworkSize = minOf(maxWidth - 24.dp, maxHeight * 0.37f, 340.dp)
                        .coerceAtLeast(156.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .align(Alignment.Center)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NowPlayingTopBar(
                            playbackSource = playerState.playbackSource,
                            repeatMode = playerState.repeatMode,
                            accentColor = colors.accent,
                            onClose = onClose,
                            onCycleRepeatMode = onCycleRepeatMode,
                            onShowSongInfo = { onShowSongInfo(currentSong) },
                            onGoToAlbum = { onGoToAlbum(currentSong) },
                            onGoToArtist = { onGoToArtist(currentSong) },
                            onAddToPlaylist = { onAddToPlaylist(currentSong) },
                            onDelete = { onDeleteSong(currentSong) }
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        NowPlayingArtwork(
                            song = currentSong,
                            accentColor = colors.accent,
                            slideDirection = slideDirection,
                            onSwipeNext = {
                                slideDirection = 1
                                onNext()
                            },
                            onSwipePrevious = {
                                slideDirection = -1
                                onPrevious()
                            },
                            onDoubleTapPlayPause = onTogglePlayPause,
                            modifier = Modifier
                                .size(artworkSize)
                                .aspectRatio(1f)
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        NowPlayingTrackInfoRow(
                            song = currentSong,
                            isLiked = isLiked,
                            accentColor = colors.accent,
                            onToggleLike = handleLikeClick,
                            onExcludeTrack = handleExcludeClick,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        NowPlayingControlDeck(
                            song = currentSong,
                            playerState = playerState,
                            accentColor = colors.accent,
                            onAccentColor = colors.onAccent,
                            activeCategory = activeOutputCategory,
                            playButtonSize = 68.dp,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onPrevious = {
                                slideDirection = -1
                                onPrevious()
                            },
                            onTogglePlayPause = onTogglePlayPause,
                            onNext = {
                                slideDirection = 1
                                onNext()
                            },
                            onOpenAudioOutput = { showAudioOutputDialog = true },
                            onShare = { onShare(currentSong) },
                            onOpenQueue = onOpenQueue,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        LyricsPreviewCard(
                            lyrics = songLyrics,
                            fallbackPositionMs = playerState.positionMs,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            onClick = { showFullLyrics = true },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = colors.accent
                )
            }

            AnimatedVisibility(
                visible = showFullLyrics,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 300),
                    initialOffsetY = { it }
                ) + fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 260),
                    targetOffsetY = { it }
                ) + fadeOut(animationSpec = tween(durationMillis = 180))
            ) {
                FullLyricsSheet(
                    song = currentSong,
                    playerState = playerState,
                    lyrics = songLyrics,
                    paletteColors = colors,
                    onClose = { showFullLyrics = false },
                    onSeekTo = onSeekTo,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = {
                        slideDirection = -1
                        onPrevious()
                    },
                    onNext = {
                        slideDirection = 1
                        onNext()
                    },
                    playbackPositionMsFlow = playbackPositionMsFlow
                )
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerSheet(
            sleepTimer = playerState.sleepTimer,
            accentColor = colors.accent,
            onSelectMinutes = onSetSleepTimerMinutes,
            onSelectEndOfTrack = onSetSleepTimerEndOfTrack,
            onCancelTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showAudioOutputDialog) {
        AudioOutputDialog(
            activeDeviceId = playerState.activeAudioDeviceId,
            accentColor = colors.accent,
            onSelectDevice = onSelectAudioOutputDevice,
            onDismiss = { showAudioOutputDialog = false }
        )
    }
}

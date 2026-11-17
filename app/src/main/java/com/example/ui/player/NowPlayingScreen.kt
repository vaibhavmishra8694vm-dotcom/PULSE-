package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.lyrics.LrcParser
import com.example.domain.model.PlayerState
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.RepeatMode
import com.example.domain.model.SleepTimerState
import com.example.domain.model.Song
import com.example.domain.model.SongLyrics
import com.example.player.AudioOutputCategory
import com.example.player.AudioOutputHelper
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmBackgroundDark
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmVioletSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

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
    dynamicAlbumArtColors: Boolean = true,
    keepScreenOn: Boolean = false,
    modifier: Modifier = Modifier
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

    val isLiked = currentSong.id in likedSongIds

    val verticalTintOverlay = Brush.verticalGradient(
        colors = listOf(
            colors.backgroundTop.copy(alpha = 0.55f),
            colors.backgroundMiddle.copy(alpha = 0.25f),
            Color.Transparent
        )
    )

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
            dynamicGlowColor = colors.accent,
            secondaryGlowColor = VgmVioletSecondary,
            glowIntensity = 1.35f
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
                            onGoToArtist = { onGoToArtist(currentSong) }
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
                                    modifier = Modifier.fillMaxWidth()
                                )

                                LyricsPreviewCard(
                                    lyrics = songLyrics,
                                    positionMs = playerState.positionMs,
                                    paletteColors = colors,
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
                            onGoToArtist = { onGoToArtist(currentSong) }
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
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        LyricsPreviewCard(
                            lyrics = songLyrics,
                            positionMs = playerState.positionMs,
                            paletteColors = colors,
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
                    containerColor = VgmGlassElevated.copy(alpha = 0.94f),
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
                    }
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

@Composable
private fun NowPlayingTopBar(
    playbackSource: String,
    repeatMode: RepeatMode,
    accentColor: Color,
    onClose: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onShowSongInfo: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val repeatActive = repeatMode != RepeatMode.OFF
    val repeatIcon = when (repeatMode) {
        RepeatMode.OFF -> Icons.Default.Repeat
        RepeatMode.ALL -> Icons.Default.RepeatOn
        RepeatMode.ONE -> Icons.Default.RepeatOne
    }
    val repeatDescRes = when (repeatMode) {
        RepeatMode.OFF -> R.string.now_playing_repeat_off_desc
        RepeatMode.ALL -> R.string.now_playing_repeat_all_desc
        RepeatMode.ONE -> R.string.now_playing_repeat_one_desc
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onClose,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_collapse_button")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.now_playing_collapse_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.playing_from_overline),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.2.sp,
                    fontSize = 10.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                maxLines = 1
            )
            Text(
                text = playbackSource.ifBlank { stringResource(R.string.playback_source_library) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("now_playing_header_title")
            )
        }

        GlassIconButton(
            onClick = onCycleRepeatMode,
            isActive = repeatActive,
            activeColor = accentColor,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_repeat_button")
        ) {
            Icon(
                imageVector = repeatIcon,
                contentDescription = stringResource(repeatDescRes),
                tint = if (repeatActive) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
        }

        Box {
            GlassIconButton(
                onClick = { menuExpanded = true },
                size = 42.dp,
                modifier = Modifier.testTag("now_playing_more_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.now_playing_menu_desc),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = VgmGlassElevated.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_song_info)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = accentColor
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onShowSongInfo()
                    },
                    modifier = Modifier.testTag("now_playing_menu_song_info")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_album)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Album,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToAlbum()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_album")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_artist)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToArtist()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_artist")
                )
            }
        }
    }
}

@Composable
private fun NowPlayingArtwork(
    song: Song,
    accentColor: Color,
    slideDirection: Int,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var dragOffsetX by remember(song.id) { mutableFloatStateOf(0f) }
    var isPressedOrPulsing by remember(song.id) { mutableStateOf(false) }

    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = tween(durationMillis = 160),
        label = "artwork_drag_x"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressedOrPulsing) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "artwork_press_scale"
    )
    val artShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = animatedDragX
                scaleX = pressScale
                scaleY = pressScale
                rotationZ = (animatedDragX / 36f).coerceIn(-4f, 4f)
                alpha = (1f - (abs(animatedDragX) / 420f)).coerceIn(0.65f, 1f)
            }
            .pointerInput(song.id) {
                detectTapGestures(
                    onPress = {
                        isPressedOrPulsing = true
                        tryAwaitRelease()
                        isPressedOrPulsing = false
                    },
                    onDoubleTap = { onDoubleTapPlayPause() }
                )
            }
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-220f, 220f)
                    },
                    onDragEnd = {
                        when {
                            dragOffsetX < -72f -> {
                                dragOffsetX = 0f
                                onSwipeNext()
                            }
                            dragOffsetX > 72f -> {
                                dragOffsetX = 0f
                                onSwipePrevious()
                            }
                            else -> {
                                dragOffsetX = 0f
                            }
                        }
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                    }
                )
            }
            .testTag("now_playing_artwork_container")
    ) {
        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = {
                val enterSlide = slideInHorizontally(
                    animationSpec = tween(durationMillis = 280),
                    initialOffsetX = { fullWidth ->
                        if (slideDirection >= 0) fullWidth / 3 else -fullWidth / 3
                    }
                ) + fadeIn(animationSpec = tween(240))

                val exitSlide = slideOutHorizontally(
                    animationSpec = tween(durationMillis = 240),
                    targetOffsetX = { fullWidth ->
                        if (slideDirection >= 0) -fullWidth / 3 else fullWidth / 3
                    }
                ) + fadeOut(animationSpec = tween(200))

                enterSlide.togetherWith(exitSlide)
            },
            label = "now_playing_artwork_transition",
            modifier = Modifier.fillMaxSize()
        ) { targetSong ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 28.dp,
                        shape = artShape,
                        ambientColor = accentColor.copy(alpha = 0.50f),
                        spotColor = accentColor.copy(alpha = 0.72f)
                    ),
                shape = artShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.25.dp,
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.28f),
                            accentColor.copy(alpha = 0.28f)
                        )
                    )
                )
            ) {
                if (targetSong.albumArtUri.isNullOrBlank()) {
                    DefaultAlbumArtwork(
                        accentColor = accentColor,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("now_playing_artwork_placeholder")
                    )
                } else {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(targetSong.albumArtUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(
                            R.string.album_art_desc,
                            targetSong.title
                        ),
                        contentScale = ContentScale.Crop,
                        loading = {
                            DefaultAlbumArtwork(accentColor = accentColor)
                        },
                        error = {
                            DefaultAlbumArtwork(accentColor = accentColor)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(artShape)
                            .testTag("now_playing_artwork_image")
                    )
                }
            }
        }
    }
}

@Composable
private fun DefaultAlbumArtwork(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            VgmGlassElevated,
            MaterialTheme.colorScheme.secondaryContainer,
            accentColor.copy(alpha = 0.30f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            modifier = Modifier.size(100.dp),
            shape = CircleShape,
            containerColor = VgmGlassBase,
            containerAlpha = 0.55f,
            accentBorderColor = accentColor
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}

@Composable
private fun NowPlayingTrackInfoRow(
    song: Song,
    isLiked: Boolean,
    accentColor: Color,
    onToggleLike: () -> Unit,
    onExcludeTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_title")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("now_playing_song_artist")
            )
        }

        GlassIconButton(
            onClick = onToggleLike,
            isActive = isLiked,
            activeColor = accentColor,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_like_button")
        ) {
            Icon(
                imageVector = if (isLiked) {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.Filled.AddCircleOutline
                },
                contentDescription = stringResource(
                    if (isLiked) R.string.unlike_song_desc else R.string.like_song_desc
                ),
                tint = if (isLiked) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(23.dp)
            )
        }

        GlassIconButton(
            onClick = onExcludeTrack,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_exclude_button")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.exclude_song_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun NowPlayingControlDeck(
    song: Song,
    playerState: PlayerState,
    accentColor: Color,
    onAccentColor: Color,
    activeCategory: AudioOutputCategory,
    playButtonSize: Dp,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onShare: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        containerColor = VgmGlassBase,
        containerAlpha = 0.56f,
        tintColor = accentColor,
        shadowElevation = 14.dp,
        enableBackdropBlur = true,
        blurRadiusDp = 18f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NowPlayingSeekBar(
                song = song,
                playerState = playerState,
                accentColor = accentColor,
                onSeekTo = onSeekTo,
                modifier = Modifier.fillMaxWidth()
            )

            NowPlayingControls(
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                shuffleEnabled = playerState.shuffleEnabled,
                sleepTimer = playerState.sleepTimer,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                playButtonSize = playButtonSize,
                onToggleShuffle = onToggleShuffle,
                onOpenSleepTimer = onOpenSleepTimer,
                onPrevious = onPrevious,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
                modifier = Modifier.fillMaxWidth()
            )

            NowPlayingUtilityRow(
                activeCategory = activeCategory,
                hasCustomDevice = playerState.activeAudioDeviceId != null,
                accentColor = accentColor,
                onOpenAudioOutput = onOpenAudioOutput,
                onShare = onShare,
                onOpenQueue = onOpenQueue,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NowPlayingSeekBar(
    song: Song,
    playerState: PlayerState,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val durationMs = remember(song.id, playerState.durationMs, song.durationMs) {
        maxOf(playerState.durationMs, song.durationMs, 1L)
    }
    var isDragging by remember(song.id) { mutableStateOf(false) }
    var dragPositionMs by remember(song.id) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(song.id) { mutableStateOf<Long?>(null) }

    LaunchedEffect(playerState.positionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(playerState.positionMs - target) <= 1_000L) {
            pendingSeekTargetMs = null
        }
    }

    LaunchedEffect(pendingSeekTargetMs) {
        if (pendingSeekTargetMs != null) {
            delay(750L)
            pendingSeekTargetMs = null
        }
    }

    val displayedPositionMs = when {
        isDragging -> dragPositionMs.roundToLong().coerceIn(0L, durationMs)
        pendingSeekTargetMs != null -> pendingSeekTargetMs!!.coerceIn(0L, durationMs)
        else -> playerState.positionMs.coerceIn(0L, durationMs)
    }

    Column(modifier = modifier) {
        Slider(
            value = displayedPositionMs.toFloat(),
            onValueChange = { newValue ->
                isDragging = true
                dragPositionMs = newValue
            },
            onValueChangeFinished = {
                val targetMs = dragPositionMs.roundToLong().coerceIn(0L, durationMs)
                pendingSeekTargetMs = targetMs
                isDragging = false
                onSeekTo(targetMs)
            },
            valueRange = 0f..durationMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.20f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_seek_slider")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Song.formatDuration(displayedPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (isDragging) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("now_playing_current_time")
            )
            Text(
                text = Song.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("now_playing_total_time")
            )
        }
    }
}

@Composable
private fun NowPlayingControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    shuffleEnabled: Boolean,
    sleepTimer: SleepTimerState,
    accentColor: Color,
    onAccentColor: Color,
    playButtonSize: Dp,
    onToggleShuffle: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onToggleShuffle,
            isActive = shuffleEnabled,
            activeColor = accentColor,
            size = 44.dp,
            modifier = Modifier.testTag("now_playing_shuffle_button")
        ) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = stringResource(
                    if (shuffleEnabled) {
                        R.string.now_playing_shuffle_on_desc
                    } else {
                        R.string.now_playing_shuffle_off_desc
                    }
                ),
                tint = if (shuffleEnabled) {
                    accentColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_previous_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.now_playing_previous_desc),
                tint = Color(0xFFF8FAFC),
                modifier = Modifier.size(36.dp)
            )
        }

        // Tactile GPay-style high-contrast pill/circle play-pause button
        Surface(
            modifier = Modifier
                .size(width = playButtonSize + 14.dp, height = playButtonSize)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.45f),
                    spotColor = accentColor.copy(alpha = 0.65f)
                ),
            shape = CircleShape,
            color = accentColor,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_play_pause_button")
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = onAccentColor
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.mini_player_pause_desc else R.string.mini_player_play_desc
                        ),
                        tint = onAccentColor,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .size(54.dp)
                .testTag("now_playing_next_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.mini_player_next_desc),
                tint = Color(0xFFF8FAFC),
                modifier = Modifier.size(36.dp)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            GlassIconButton(
                onClick = onOpenSleepTimer,
                isActive = sleepTimer.isActive,
                activeColor = accentColor,
                size = 44.dp,
                modifier = Modifier.testTag("now_playing_sleep_timer_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bedtime,
                    contentDescription = stringResource(
                        if (sleepTimer.isActive) {
                            R.string.sleep_timer_active_desc
                        } else {
                            R.string.sleep_timer_desc
                        }
                    ),
                    tint = if (sleepTimer.isActive) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            val badgeLabel = sleepTimer.formatBadge()
            if (sleepTimer.isActive && !badgeLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .testTag("now_playing_sleep_timer_badge")
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = VgmBackgroundDark,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingUtilityRow(
    activeCategory: AudioOutputCategory,
    hasCustomDevice: Boolean,
    accentColor: Color,
    onOpenAudioOutput: () -> Unit,
    onShare: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deviceIcon = when (activeCategory) {
        AudioOutputCategory.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputCategory.WIRED -> Icons.Default.Headphones
        else -> Icons.Default.SpeakerGroup
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onOpenAudioOutput,
            isActive = hasCustomDevice,
            activeColor = accentColor,
            size = 40.dp,
            modifier = Modifier.testTag("now_playing_audio_output_button")
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = stringResource(R.string.audio_output_desc),
                tint = if (hasCustomDevice) {
                    accentColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GlassIconButton(
                onClick = onShare,
                size = 40.dp,
                modifier = Modifier.testTag("now_playing_share_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.menu_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }

            GlassIconButton(
                onClick = onOpenQueue,
                size = 40.dp,
                modifier = Modifier.testTag("now_playing_queue_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(R.string.now_playing_queue_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun LyricsPreviewCard(
    lyrics: SongLyrics,
    positionMs: Long,
    paletteColors: NowPlayingColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(26.dp)

    GlassSurface(
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag("now_playing_lyrics_preview_card"),
        shape = cardShape,
        containerColor = VgmGlassElevated,
        containerAlpha = 0.64f,
        tintColor = paletteColors.accent,
        accentBorderColor = paletteColors.accent.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lyrics_preview_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )

                GlassSurface(
                    shape = CircleShape,
                    containerColor = VgmGlassBase,
                    containerAlpha = 0.65f,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = stringResource(R.string.lyrics_expand_desc),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            when (lyrics) {
                SongLyrics.Loading -> {
                    Text(
                        text = "…",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }

                SongLyrics.None -> {
                    Text(
                        text = stringResource(R.string.lyrics_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.testTag("now_playing_lyrics_unavailable")
                    )
                }

                is SongLyrics.Plain -> {
                    Text(
                        text = lyrics.text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp
                        ),
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("now_playing_lyrics_plain_preview")
                    )
                }

                is SongLyrics.Synced -> {
                    val activeIndex = LrcParser.findActiveLineIndex(lyrics.lines, positionMs)
                    val primaryIndex = if (activeIndex >= 0) activeIndex else 0
                    val primaryLine = lyrics.lines.getOrNull(primaryIndex)?.text.orEmpty()
                    val nextLine = lyrics.lines.getOrNull(primaryIndex + 1)?.text

                    Text(
                        text = primaryLine,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("now_playing_lyrics_active_line")
                    )

                    if (!nextLine.isNullOrBlank()) {
                        Text(
                            text = nextLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

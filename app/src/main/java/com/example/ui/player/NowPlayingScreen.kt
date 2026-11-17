package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.PlayerState
import com.example.domain.model.RepeatMode
import com.example.domain.model.Song
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun NowPlayingScreen(
    playerState: PlayerState,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onOpenQueue: () -> Unit,
    onShowSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onGoToAlbum: (Song) -> Unit,
    onGoToArtist: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentSong = playerState.currentSong

    // Automatically close Now Playing if playback stops or queue empties
    LaunchedEffect(currentSong) {
        if (currentSong == null) {
            onClose()
        }
    }

    if (currentSong == null) return

    BackHandler(onBack = onClose)

    val colors = rememberDynamicNowPlayingColors(albumArtUri = currentSong.albumArtUri)
    var slideDirection by remember { mutableIntStateOf(1) }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            colors.backgroundTop,
            colors.backgroundMiddle,
            colors.backgroundBottom
        )
    )

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("now_playing_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                val isLandscape = maxWidth > maxHeight

                if (isLandscape) {
                    val maxArtSize = (maxHeight - 80.dp).coerceIn(140.dp, 300.dp)
                    Column(modifier = Modifier.fillMaxSize()) {
                        NowPlayingTopBar(
                            onClose = onClose,
                            onOpenQueue = onOpenQueue,
                            onShowSongInfo = { onShowSongInfo(currentSong) },
                            onShare = { onShare(currentSong) },
                            onGoToAlbum = { onGoToAlbum(currentSong) },
                            onGoToArtist = { onGoToArtist(currentSong) }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(0.45f)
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
                                    .weight(0.55f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NowPlayingTrackInfo(
                                    song = currentSong,
                                    centered = false,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                NowPlayingSeekBar(
                                    song = currentSong,
                                    playerState = playerState,
                                    accentColor = colors.accent,
                                    onSeekTo = onSeekTo,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                NowPlayingControls(
                                    isPlaying = playerState.isPlaying,
                                    isBuffering = playerState.isBuffering,
                                    shuffleEnabled = playerState.shuffleEnabled,
                                    repeatMode = playerState.repeatMode,
                                    accentColor = colors.accent,
                                    onAccentColor = colors.onAccent,
                                    playButtonSize = 64.dp,
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeatMode = onCycleRepeatMode,
                                    onPrevious = {
                                        slideDirection = -1
                                        onPrevious()
                                    },
                                    onTogglePlayPause = onTogglePlayPause,
                                    onNext = {
                                        slideDirection = 1
                                        onNext()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    val artworkSize = minOf(maxWidth - 16.dp, maxHeight * 0.44f, 380.dp)
                        .coerceAtLeast(160.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NowPlayingTopBar(
                            onClose = onClose,
                            onOpenQueue = onOpenQueue,
                            onShowSongInfo = { onShowSongInfo(currentSong) },
                            onShare = { onShare(currentSong) },
                            onGoToAlbum = { onGoToAlbum(currentSong) },
                            onGoToArtist = { onGoToArtist(currentSong) }
                        )

                        Spacer(modifier = Modifier.weight(0.6f))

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

                        Spacer(modifier = Modifier.weight(0.8f))

                        NowPlayingTrackInfo(
                            song = currentSong,
                            centered = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        NowPlayingSeekBar(
                            song = currentSong,
                            playerState = playerState,
                            accentColor = colors.accent,
                            onSeekTo = onSeekTo,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        NowPlayingControls(
                            isPlaying = playerState.isPlaying,
                            isBuffering = playerState.isBuffering,
                            shuffleEnabled = playerState.shuffleEnabled,
                            repeatMode = playerState.repeatMode,
                            accentColor = colors.accent,
                            onAccentColor = colors.onAccent,
                            playButtonSize = 72.dp,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeatMode = onCycleRepeatMode,
                            onPrevious = {
                                slideDirection = -1
                                onPrevious()
                            },
                            onTogglePlayPause = onTogglePlayPause,
                            onNext = {
                                slideDirection = 1
                                onNext()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.weight(0.7f))
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingTopBar(
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onShowSongInfo: () -> Unit,
    onShare: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp)
                .testTag("now_playing_collapse_button")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.now_playing_collapse_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(30.dp)
            )
        }

        Text(
            text = stringResource(R.string.now_playing_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("now_playing_header_title")
        )

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("now_playing_queue_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(R.string.now_playing_queue_desc),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("now_playing_more_button")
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
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_song_info)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onShowSongInfo()
                    },
                    modifier = Modifier.testTag("now_playing_menu_song_info")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_share)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onShare()
                    },
                    modifier = Modifier.testTag("now_playing_menu_share")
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
    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = tween(durationMillis = 160),
        label = "artwork_drag_x"
    )
    val artShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = animatedDragX
                rotationZ = (animatedDragX / 36f).coerceIn(-4f, 4f)
                alpha = (1f - (abs(animatedDragX) / 420f)).coerceIn(0.65f, 1f)
            }
            .pointerInput(song.id) {
                detectTapGestures(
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
                        elevation = 24.dp,
                        shape = artShape,
                        ambientColor = accentColor.copy(alpha = 0.45f),
                        spotColor = accentColor.copy(alpha = 0.65f)
                    ),
                shape = artShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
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
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.secondaryContainer,
            accentColor.copy(alpha = 0.28f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(96.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.45f))
        ) {
            Box(contentAlignment = Alignment.Center) {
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
private fun NowPlayingTrackInfo(
    song: Song,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Text(
            text = song.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee()
                .testTag("now_playing_song_title")
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee()
                .testTag("now_playing_song_artist")
        )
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
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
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
    repeatMode: RepeatMode,
    accentColor: Color,
    onAccentColor: Color,
    playButtonSize: Dp,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = if (shuffleEnabled) accentColor.copy(alpha = 0.16f) else Color.Transparent,
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_shuffle_button")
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
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .size(56.dp)
                .testTag("now_playing_previous_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.now_playing_previous_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(36.dp)
            )
        }

        Surface(
            modifier = Modifier
                .size(playButtonSize)
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.5f),
                    spotColor = accentColor.copy(alpha = 0.7f)
                ),
            shape = CircleShape,
            color = accentColor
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
                .size(56.dp)
                .testTag("now_playing_next_button")
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.mini_player_next_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(36.dp)
            )
        }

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

        Surface(
            shape = CircleShape,
            color = if (repeatActive) accentColor.copy(alpha = 0.16f) else Color.Transparent,
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onCycleRepeatMode,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_repeat_button")
            ) {
                Icon(
                    imageVector = repeatIcon,
                    contentDescription = stringResource(repeatDescRes),
                    tint = if (repeatActive) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

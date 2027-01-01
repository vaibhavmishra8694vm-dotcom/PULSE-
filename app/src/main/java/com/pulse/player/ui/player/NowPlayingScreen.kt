package com.pulse.player.ui.player

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.RemovedQueueItem
import com.pulse.player.domain.model.Song
import com.pulse.player.player.AudioOutputCategory
import com.pulse.player.player.AudioOutputHelper
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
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
    val themeColors = PulseTheme.colors
    val colors = rememberDynamicNowPlayingColors(
        albumArtUri = currentSong.albumArtUri,
        enabled = dynamicAlbumArtColors
    )
    var slideDirection by remember { mutableIntStateOf(1) }

    var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
    var showAudioOutputDialog by rememberSaveable { mutableStateOf(false) }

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

    val backdropBrush = Brush.verticalGradient(
        0.0f to colors.backgroundTop,
        0.52f to colors.backgroundMiddle,
        1.0f to colors.backgroundBottom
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
            .background(backdropBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("now_playing_screen")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Xs)
        ) {
            val isLandscape = maxWidth > maxHeight

            if (isLandscape) {
                val maxArtSize = (maxHeight - 84.dp).coerceIn(140.dp, 290.dp)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 960.dp)
                        .align(Alignment.Center)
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

                    Spacer(modifier = Modifier.height(PulseSpacing.Sm))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Xl)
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
                                glowColor = colors.glowColor,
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
                            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md),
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
                                playButtonSize = 60.dp,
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
                        }
                    }
                }
            } else {
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                // Estimate natural heights of fixed sections so the flexible artwork box
                // absorbs the remaining height cleanly across phone sizes and font scales.
                val topBarEst = 52.dp
                val trackInfoEst = (52f * fontScale).dp.coerceAtLeast(48.dp)
                val seekBarEst = 36.dp + (16f * fontScale).dp
                val mainControlsEst = 66.dp
                val utilityRowEst = 48.dp
                val controlsEst = topBarEst + trackInfoEst + seekBarEst + mainControlsEst + utilityRowEst
                // BoxWithConstraints already applies 4.dp bottom padding; adding 24.dp places
                // the utility row 28.dp above the navigation bar inset.
                val bottomSpacerHeight = PulseSpacing.Xl
                val maxArtByWidth = (maxWidth - 16.dp).coerceAtLeast(0.dp)
                val minArtSize = 200.dp

                val normalTopToArt = 8.dp
                val normalArtToInfo = 12.dp
                val normalInfoToSeek = 10.dp
                val normalSeekToMain = 16.dp
                val normalMainToUtil = 8.dp
                val normalMinGaps = normalTopToArt + normalArtToInfo + normalInfoToSeek + normalSeekToMain + normalMainToUtil

                val compactTopToArt = 4.dp
                val compactArtToInfo = 8.dp
                val compactInfoToSeek = 6.dp
                val compactSeekToMain = 8.dp
                val compactMainToUtil = 4.dp
                val compactMinGaps = compactTopToArt + compactArtToInfo + compactInfoToSeek + compactSeekToMain + compactMainToUtil

                val availableNormal = maxHeight - controlsEst - bottomSpacerHeight - normalMinGaps
                val availableCompact = maxHeight - controlsEst - bottomSpacerHeight - compactMinGaps
                val useCompactGaps = availableNormal < minArtSize
                val needsControlsScroll = availableCompact < minArtSize

                val extraPool = (availableNormal - maxArtByWidth).coerceAtLeast(0.dp)
                // Share extra vertical space between the flexible artwork area (1.5f) and
                // weighted control gaps (0.5f : 1f : 1f) so controls anchor to the lower half
                // while artwork stays large on tall phones.
                val totalWeight = 4.0f
                val topToArtGap = if (useCompactGaps) compactTopToArt else normalTopToArt
                val artToInfoGap = if (useCompactGaps) compactArtToInfo else normalArtToInfo
                val infoToSeekGap = if (useCompactGaps) compactInfoToSeek else normalInfoToSeek + extraPool * (0.5f / totalWeight)
                val seekToMainGap = if (useCompactGaps) compactSeekToMain else normalSeekToMain + extraPool * (1.0f / totalWeight)
                val mainToUtilGap = if (useCompactGaps) compactMainToUtil else normalMainToUtil + extraPool * (1.0f / totalWeight)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 560.dp)
                        .align(Alignment.Center),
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

                    Spacer(modifier = Modifier.height(topToArtGap))

                    val lowerControls: @Composable (
                        infoToSeek: androidx.compose.ui.unit.Dp,
                        seekToMain: androidx.compose.ui.unit.Dp,
                        mainToUtil: androidx.compose.ui.unit.Dp
                    ) -> Unit = { infoToSeek, seekToMain, mainToUtil ->
                        NowPlayingTrackInfoRow(
                            song = currentSong,
                            isLiked = isLiked,
                            accentColor = colors.accent,
                            onToggleLike = handleLikeClick,
                            onExcludeTrack = handleExcludeClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("now_playing_track_info_row")
                        )

                        Spacer(modifier = Modifier.height(infoToSeek))

                        NowPlayingSeekBar(
                            song = currentSong,
                            durationMsInput = playerState.durationMs,
                            fallbackPositionMs = playerState.positionMs,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            accentColor = colors.accent,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("now_playing_seek_section")
                        )

                        Spacer(modifier = Modifier.height(seekToMain))

                        NowPlayingControls(
                            isPlaying = playerState.isPlaying,
                            isBuffering = playerState.isBuffering,
                            shuffleEnabled = playerState.shuffleEnabled,
                            sleepTimer = playerState.sleepTimer,
                            accentColor = colors.accent,
                            onAccentColor = colors.onAccent,
                            playButtonSize = 66.dp,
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("now_playing_controls_row")
                        )

                        Spacer(modifier = Modifier.height(mainToUtil))

                        NowPlayingUtilityRow(
                            activeCategory = activeOutputCategory,
                            hasCustomDevice = playerState.activeAudioDeviceId != null,
                            accentColor = colors.accent,
                            onOpenAudioOutput = { showAudioOutputDialog = true },
                            onShare = { onShare(currentSong) },
                            onOpenQueue = onOpenQueue,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(bottomSpacerHeight))
                    }

                    if (needsControlsScroll) {
                        val fallbackArtSize = minOf(maxArtByWidth, minArtSize)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PulseSpacing.Sm),
                            contentAlignment = Alignment.Center
                        ) {
                            NowPlayingArtwork(
                                song = currentSong,
                                accentColor = colors.accent,
                                glowColor = colors.glowColor,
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
                                    .size(fallbackArtSize)
                                    .aspectRatio(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(compactArtToInfo))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            lowerControls(compactInfoToSeek, compactSeekToMain, compactMainToUtil)
                        }
                    } else {
                        // Outer padding is 16.dp each side; adding 8.dp here yields 24.dp total
                        // horizontal padding from the screen edges for the square artwork.
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = PulseSpacing.Sm),
                            contentAlignment = Alignment.Center
                        ) {
                            val artSize = minOf(maxWidth, maxHeight).coerceAtLeast(0.dp)
                            NowPlayingArtwork(
                                song = currentSong,
                                accentColor = colors.accent,
                                glowColor = colors.glowColor,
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
                                    .size(artSize)
                                    .aspectRatio(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(artToInfoGap))

                        lowerControls(infoToSeekGap, seekToMainGap, mainToUtilGap)
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Md)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = PulseShapes.Medium,
                containerColor = themeColors.snackbarBackground,
                contentColor = themeColors.snackbarContent,
                actionColor = colors.accent
            )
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

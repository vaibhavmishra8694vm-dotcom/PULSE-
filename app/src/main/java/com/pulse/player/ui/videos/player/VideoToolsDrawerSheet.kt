package com.pulse.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.formatVideoSpeed
import com.pulse.player.domain.model.formatVideoTimestamp
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulsePrimaryDark
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.videos.player.engine.EngineType

/**
 * Minimalist right-side overlay tools drawer for VideoPlayerScreen.
 * Zero dividers, transparent icon+label tiles in compact 4-column grids over a dark gradient panel,
 * and accent green strictly for active toggles.
 */
@Composable
fun VideoToolsDrawerSheet(
    isFavorite: Boolean,
    abRepeatState: AbRepeatState,
    equalizerEnabled: Boolean,
    nightModeEnabled: Boolean,
    isMirrored: Boolean,
    orientationMode: VideoOrientationMode,
    isMuted: Boolean,
    playbackSpeed: Float,
    sleepTimerState: SleepTimerState,
    repeatMode: VideoRepeatMode,
    decoderMode: VideoDecoderMode,
    activeEngineType: EngineType = EngineType.EXO,
    supportsEqualizer: Boolean = true,
    brightnessFraction: Float,
    volumeFraction: Float,
    backgroundPlayEnabled: Boolean,
    useTrashDeleteLabel: Boolean = false,
    isNetworkStream: Boolean = false,
    isLiveStream: Boolean = false,
    onOpenAudioTrack: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onBackgroundPlay: () -> Unit,
    onPopupPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenNightMode: () -> Unit,
    onToggleMirror: () -> Unit,
    onCycleOrientation: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSpeed: () -> Unit,
    onSelectRepeatMode: (VideoRepeatMode) -> Unit,
    onOpenRepeatMode: (() -> Unit)? = null,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSelectDecoder: (VideoDecoderMode) -> Unit,
    onSwitchEngine: () -> Unit = {},
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val view = LocalView.current
    val activeGreen = PulsePrimaryDark
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    val transparentEdgeGradient = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.18f to Color.Black.copy(alpha = 0.24f),
                1.0f to Color.Black.copy(alpha = 0.56f)
            )
        )
    }

    val topTools = buildList {
        add(
            VideoToolTile(
                icon = Icons.Rounded.Audiotrack,
                label = stringResource(R.string.video_audio_track_title),
                testTag = "video_tools_audio_track",
                onClick = onOpenAudioTrack
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.ClosedCaption,
                label = stringResource(R.string.video_subtitles_title),
                testTag = "video_tools_subtitles",
                onClick = onOpenSubtitles
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.Headphones,
                label = stringResource(R.string.video_quick_background),
                dimmed = !backgroundPlayEnabled,
                testTag = "video_tools_background",
                onClick = onBackgroundPlay
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.PictureInPictureAlt,
                label = stringResource(R.string.video_quick_popup),
                testTag = "video_tools_popup",
                onClick = onPopupPlay
            )
        )
        if (!isNetworkStream) {
            add(
                VideoToolTile(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(
                        if (useTrashDeleteLabel) R.string.videos_menu_move_to_trash else R.string.menu_delete
                    ),
                    testTag = "video_tools_delete",
                    onClick = {
                        onDismiss()
                        onDelete()
                    }
                )
            )
            add(
                VideoToolTile(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = stringResource(
                        if (isFavorite) R.string.video_tools_favorited else R.string.video_tools_favorites
                    ),
                    active = isFavorite,
                    testTag = "video_tools_favorite",
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onToggleFavorite()
                    }
                )
            )
            add(
                VideoToolTile(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.menu_share),
                    testTag = "video_tools_share",
                    onClick = {
                        onDismiss()
                        onShare()
                    }
                )
            )
            add(
                VideoToolTile(
                    icon = Icons.Rounded.Info,
                    label = stringResource(R.string.videos_menu_info),
                    testTag = "video_tools_info",
                    onClick = {
                        onDismiss()
                        onInfo()
                    }
                )
            )
        }
    }

    val orientationIcon = when (orientationMode) {
        VideoOrientationMode.LANDSCAPE -> Icons.Rounded.StayCurrentLandscape
        VideoOrientationMode.PORTRAIT -> Icons.Rounded.StayCurrentPortrait
        VideoOrientationMode.AUTO -> Icons.Rounded.ScreenRotation
    }
    val orientationLabel = when (orientationMode) {
        VideoOrientationMode.LANDSCAPE -> stringResource(R.string.video_quick_landscape)
        VideoOrientationMode.PORTRAIT -> stringResource(R.string.video_player_orientation_portrait)
        VideoOrientationMode.AUTO -> stringResource(R.string.video_player_orientation_auto)
    }
    val timerLabel = when (sleepTimerState.mode) {
        SleepTimerMode.DURATION -> formatVideoTimestamp(sleepTimerState.remainingMs)
        SleepTimerMode.END_OF_TRACK -> stringResource(R.string.video_timer_end_chip)
        SleepTimerMode.OFF -> stringResource(R.string.video_tools_timer)
    }
    val speedLabel = if (playbackSpeed != 1.0f) {
        formatVideoSpeed(playbackSpeed)
    } else {
        stringResource(R.string.video_quick_speed)
    }
    val abLabel = when {
        abRepeatState.isLooping -> stringResource(R.string.video_quick_ab_repeat)
        abRepeatState.hasPointA -> stringResource(
            R.string.video_ab_status_a,
            formatVideoTimestamp(abRepeatState.pointAMs ?: 0L)
        )
        else -> stringResource(R.string.video_quick_ab_repeat)
    }

    val playOptionTools = buildList {
        if (!isLiveStream) {
            add(
                VideoToolTile(
                    icon = Icons.Rounded.Repeat,
                    label = abLabel,
                    active = abRepeatState.hasPointA,
                    testTag = "video_tools_ab_repeat",
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onAbRepeatClick()
                    }
                )
            )
        }
        if (supportsEqualizer) {
            add(
                VideoToolTile(
                    icon = Icons.Rounded.Equalizer,
                    label = stringResource(R.string.video_quick_equalizer),
                    active = equalizerEnabled,
                    testTag = "video_tools_equalizer",
                    onClick = onOpenEqualizer
                )
            )
        }
        add(
            VideoToolTile(
                icon = Icons.Rounded.Timer,
                label = timerLabel,
                active = sleepTimerState.isActive,
                testTag = "video_tools_timer",
                onClick = onOpenTimer
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.Bedtime,
                label = stringResource(R.string.video_quick_night_mode),
                active = nightModeEnabled,
                testTag = "video_tools_night_mode",
                onClick = onOpenNightMode
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.Flip,
                label = stringResource(R.string.video_quick_mirror),
                active = isMirrored,
                testTag = "video_tools_mirror",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onToggleMirror()
                }
            )
        )
        add(
            VideoToolTile(
                icon = orientationIcon,
                label = orientationLabel,
                active = orientationMode != VideoOrientationMode.AUTO,
                testTag = "video_tools_orientation",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCycleOrientation()
                }
            )
        )
        add(
            VideoToolTile(
                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                label = stringResource(R.string.video_quick_mute),
                active = isMuted,
                testTag = "video_tools_mute",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onToggleMute()
                }
            )
        )
        add(
            VideoToolTile(
                icon = Icons.Rounded.Speed,
                label = speedLabel,
                active = playbackSpeed != 1.0f,
                testTag = "video_tools_speed",
                onClick = onOpenSpeed
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismiss
            )
            .testTag("video_tools_drawer_sheet")
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .widthIn(min = 296.dp, max = 380.dp)
                .fillMaxWidth(0.88f)
                .background(transparentEdgeGradient)
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {}
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)
        ) {
            FourColumnTileGrid(
                items = topTools,
                activeGreen = activeGreen
            )

            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)) {
                Text(
                    text = stringResource(R.string.video_tools_section_play_option),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = VideoControlTextShadow),
                    color = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.padding(horizontal = PulseSpacing.Xs)
                )
                FourColumnTileGrid(
                    items = playOptionTools,
                    activeGreen = activeGreen
                )
            }

            // Repeat mode row (transparent with ripple)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                    .clip(PulseShapes.Medium)
                    .pulsePressClickable(pressedScale = 0.98f) {
                        if (onOpenRepeatMode != null) {
                            onOpenRepeatMode()
                        } else {
                            val entries = VideoRepeatMode.entries
                            val nextIdx = (entries.indexOf(repeatMode) + 1) % entries.size
                            onSelectRepeatMode(entries[nextIdx])
                        }
                    }
                    .padding(horizontal = PulseSpacing.Xs, vertical = PulseSpacing.Sm)
                    .testTag("video_tools_repeat_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.video_tools_section_repeat),
                    style = MaterialTheme.typography.bodyMedium.copy(shadow = VideoControlTextShadow),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
                ) {
                    Text(
                        text = stringResource(repeatModeLabelRes(repeatMode)),
                        style = MaterialTheme.typography.labelLarge.copy(shadow = VideoControlTextShadow),
                        color = if (repeatMode != VideoRepeatMode.ORDER) activeGreen else Color.White,
                        modifier = Modifier.testTag("video_tools_repeat_${repeatMode.key}")
                    )
                    ShadowedVideoIcon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(PulseIconSize.Compact)
                    )
                }
            }

            VideoToolsBrightnessVolumeGroup(
                brightnessFraction = brightnessFraction,
                volumeFraction = volumeFraction,
                activeGreen = activeGreen,
                onBrightnessChange = onBrightnessChange,
                onVolumeChange = onVolumeChange
            )

            VideoToolsDecoderEngineGroup(
                decoderMode = decoderMode,
                activeEngineType = activeEngineType,
                activeGreen = activeGreen,
                onSelectDecoder = onSelectDecoder,
                onSwitchEngine = onSwitchEngine,
                onDismiss = onDismiss
            )
        }
    }
}

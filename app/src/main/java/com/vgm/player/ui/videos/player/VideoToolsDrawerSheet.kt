package com.vgm.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brightness6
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmPrimaryDark
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.videos.player.engine.EngineType
import kotlin.math.roundToInt

private data class VideoToolTile(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit
)

private val TileSurfaceColor = Color(0xD9161616)

/**
 * Minimalist transparent right-side overlay tools drawer for VideoPlayerScreen.
 * Zero dividers, clean 12 dp #161616 tiles in compact 4-column grids, 70% white labels,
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
    val activeGreen = VgmPrimaryDark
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
                enabled = backgroundPlayEnabled,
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
                .padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Lg)
        ) {
            FourColumnTileGrid(
                items = topTools,
                activeGreen = activeGreen
            )

            Column(verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)) {
                Text(
                    text = stringResource(R.string.video_tools_section_play_option),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.70f),
                    modifier = Modifier.padding(horizontal = VgmSpacing.Xs)
                )
                FourColumnTileGrid(
                    items = playOptionTools,
                    activeGreen = activeGreen
                )
            }

            // Repeat mode tile row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                    .clip(VgmShapes.Medium)
                    .background(TileSurfaceColor)
                    .vgmPressClickable(pressedScale = 0.98f) {
                        if (onOpenRepeatMode != null) {
                            onOpenRepeatMode()
                        } else {
                            val entries = VideoRepeatMode.entries
                            val nextIdx = (entries.indexOf(repeatMode) + 1) % entries.size
                            onSelectRepeatMode(entries[nextIdx])
                        }
                    }
                    .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm)
                    .testTag("video_tools_repeat_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.video_tools_section_repeat),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Xs)
                ) {
                    Text(
                        text = stringResource(repeatModeLabelRes(repeatMode)),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (repeatMode != VideoRepeatMode.ORDER) activeGreen else Color.White.copy(alpha = 0.70f),
                        modifier = Modifier.testTag("video_tools_repeat_${repeatMode.key}")
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.60f),
                        modifier = Modifier.size(VgmIconSize.Compact)
                    )
                }
            }

            // Brightness & Volume tile group
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VgmShapes.Medium)
                    .background(TileSurfaceColor)
                    .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Brightness6,
                        contentDescription = stringResource(R.string.video_tools_brightness),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(VgmIconSize.Compact)
                    )
                    Slider(
                        value = brightnessFraction.coerceIn(0.01f, 1f),
                        onValueChange = onBrightnessChange,
                        valueRange = 0.01f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_brightness_slider")
                    )
                    Text(
                        text = "${(brightnessFraction * 100f).roundToInt().coerceIn(1, 100)}%",
                        style = VgmTextStyles.TabularBadge,
                        color = Color.White.copy(alpha = 0.70f),
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.video_tools_volume),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(VgmIconSize.Compact)
                    )
                    Slider(
                        value = volumeFraction.coerceIn(0f, 1f),
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_volume_slider")
                    )
                    Text(
                        text = "${(volumeFraction * 100f).roundToInt().coerceIn(0, 100)}%",
                        style = VgmTextStyles.TabularBadge,
                        color = Color.White.copy(alpha = 0.70f),
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            // Decoder & Engine group tile
            val currentEngineLabel = stringResource(
                if (activeEngineType == EngineType.VLC) R.string.video_engine_name_vlc
                else R.string.video_engine_name_exo
            )
            val otherEngineLabel = stringResource(
                if (activeEngineType == EngineType.VLC) R.string.video_engine_name_exo
                else R.string.video_engine_name_vlc
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VgmShapes.Medium)
                    .background(TileSurfaceColor)
                    .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(VgmSpacing.Xs)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = VgmIconSize.TouchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.video_player_decoder_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)) {
                        VideoDecoderMode.entries.forEach { mode ->
                            val selected = mode == decoderMode
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) activeGreen else Color.White.copy(alpha = 0.12f)
                                    )
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onSelectDecoder(mode)
                                    }
                                    .padding(horizontal = VgmSpacing.Md, vertical = 6.dp)
                                    .testTag("video_tools_decoder_${mode.key}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(decoderShortLabelRes(mode)),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color(0xFF001A08) else Color.White.copy(alpha = 0.78f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                        .clickable {
                            onDismiss()
                            onSwitchEngine()
                        }
                        .testTag("video_tools_switch_engine"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.video_tools_play_with_other_engine),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stringResource(R.string.video_tools_engine_label)}: $currentEngineLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = activeGreen,
                            modifier = Modifier.size(VgmIconSize.Compact)
                        )
                        Text(
                            text = otherEngineLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = activeGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FourColumnTileGrid(
    items: List<VideoToolTile>,
    activeGreen: Color
) {
    val rows = items.chunked(4)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm),
                verticalAlignment = Alignment.Top
            ) {
                rowItems.forEach { item ->
                    ToolTileButton(
                        item = item,
                        activeGreen = activeGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(4 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolTileButton(
    item: VideoToolTile,
    activeGreen: Color,
    modifier: Modifier = Modifier
) {
    val tileBackground = if (item.active) {
        activeGreen.copy(alpha = 0.22f)
    } else {
        TileSurfaceColor
    }
    val iconTint = when {
        item.active -> activeGreen
        item.enabled -> Color.White
        else -> Color.White.copy(alpha = 0.36f)
    }
    val labelTint = when {
        item.active -> activeGreen
        item.enabled -> Color.White.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.36f)
    }

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = VgmIconSize.TouchTarget, minHeight = 72.dp)
            .clip(VgmShapes.Medium)
            .background(tileBackground)
            .vgmPressClickable(enabled = item.enabled, pressedScale = 0.96f, onClick = item.onClick)
            .padding(horizontal = VgmSpacing.Xs, vertical = 10.dp)
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (item.active) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = labelTint,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

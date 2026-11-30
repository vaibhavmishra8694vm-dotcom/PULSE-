package com.vgm.player.ui.videos.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.vgm.player.ui.theme.VgmPrimaryDark
import com.vgm.player.ui.videos.player.engine.EngineType
import kotlin.math.roundToInt

private data class CircularToolItem(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Minimalist, 100% transparent right-side overlay menu for VideoPlayerScreen.
 * Uses clean circular thin-outline icon buttons arranged in compact 4-column grids
 * with a feather-light right-edge gradient scrim so the playing video stays clearly visible.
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

    val activeGreen = VgmPrimaryDark
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    val subtleLabelShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.72f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    }

    // Subtle right-edge-only transparency gradient so white icons/text remain crisp over bright video
    val transparentEdgeGradient = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.20f to Color.Black.copy(alpha = 0.16f),
                1.0f to Color.Black.copy(alpha = 0.34f)
            )
        )
    }

    val topTools = buildList {
        add(
            CircularToolItem(
                icon = Icons.Rounded.Audiotrack,
                label = stringResource(R.string.video_audio_track_title),
                testTag = "video_tools_audio_track",
                onClick = onOpenAudioTrack
            )
        )
        add(
            CircularToolItem(
                icon = Icons.Rounded.ClosedCaption,
                label = stringResource(R.string.video_subtitles_title),
                testTag = "video_tools_subtitles",
                onClick = onOpenSubtitles
            )
        )
        add(
            CircularToolItem(
                icon = Icons.Rounded.Headphones,
                label = stringResource(R.string.video_quick_background),
                enabled = backgroundPlayEnabled,
                testTag = "video_tools_background",
                onClick = onBackgroundPlay
            )
        )
        add(
            CircularToolItem(
                icon = Icons.Rounded.PictureInPictureAlt,
                label = stringResource(R.string.video_quick_popup),
                testTag = "video_tools_popup",
                onClick = onPopupPlay
            )
        )
        if (!isNetworkStream) {
            add(
                CircularToolItem(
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
                CircularToolItem(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = stringResource(
                        if (isFavorite) R.string.video_tools_favorited else R.string.video_tools_favorites
                    ),
                    active = isFavorite,
                    testTag = "video_tools_favorite",
                    onClick = onToggleFavorite
                )
            )
            add(
                CircularToolItem(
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
                CircularToolItem(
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
                CircularToolItem(
                    icon = Icons.Rounded.Repeat,
                    label = abLabel,
                    active = abRepeatState.hasPointA,
                    testTag = "video_tools_ab_repeat",
                    onClick = onAbRepeatClick
                )
            )
        }
        if (supportsEqualizer) {
            add(
                CircularToolItem(
                    icon = Icons.Rounded.Equalizer,
                    label = stringResource(R.string.video_quick_equalizer),
                    active = equalizerEnabled,
                    testTag = "video_tools_equalizer",
                    onClick = onOpenEqualizer
                )
            )
        }
        add(
            CircularToolItem(
                icon = Icons.Rounded.Timer,
                label = timerLabel,
                active = sleepTimerState.isActive,
                testTag = "video_tools_timer",
                onClick = onOpenTimer
            )
        )
        add(
            CircularToolItem(
                icon = Icons.Rounded.Bedtime,
                label = stringResource(R.string.video_quick_night_mode),
                active = nightModeEnabled,
                testTag = "video_tools_night_mode",
                onClick = onOpenNightMode
            )
        )
        add(
            CircularToolItem(
                icon = Icons.Rounded.Flip,
                label = stringResource(R.string.video_quick_mirror),
                active = isMirrored,
                testTag = "video_tools_mirror",
                onClick = onToggleMirror
            )
        )
        add(
            CircularToolItem(
                icon = orientationIcon,
                label = orientationLabel,
                active = orientationMode != VideoOrientationMode.AUTO,
                testTag = "video_tools_orientation",
                onClick = onCycleOrientation
            )
        )
        add(
            CircularToolItem(
                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                label = stringResource(R.string.video_quick_mute),
                active = isMuted,
                testTag = "video_tools_mute",
                onClick = onToggleMute
            )
        )
        add(
            CircularToolItem(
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Top 4-column grid: Audio Track, Subtitle, Background, Pop-up, Delete, Favorites, Share, Info
            FourColumnCircularGrid(
                items = topTools,
                activeGreen = activeGreen,
                textShadow = subtleLabelShadow
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.16f), thickness = 0.5.dp)

            // 2. "Play option" section header + compact 4-column grid
            Text(
                text = stringResource(R.string.video_tools_section_play_option),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = subtleLabelShadow
                ),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            FourColumnCircularGrid(
                items = playOptionTools,
                activeGreen = activeGreen,
                textShadow = subtleLabelShadow
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.16f), thickness = 0.5.dp)

            // 3. Repeat Mode row: label on left, current mode value on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable {
                        if (onOpenRepeatMode != null) {
                            onOpenRepeatMode()
                        } else {
                            val entries = VideoRepeatMode.entries
                            val nextIdx = (entries.indexOf(repeatMode) + 1) % entries.size
                            onSelectRepeatMode(entries[nextIdx])
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("video_tools_repeat_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.video_tools_section_repeat),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = subtleLabelShadow
                    ),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(repeatModeLabelRes(repeatMode)),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = subtleLabelShadow
                        ),
                        color = if (repeatMode != VideoRepeatMode.ORDER) activeGreen else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.testTag("video_tools_repeat_${repeatMode.key}")
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.5.dp)

            // 4. Compact Brightness & Volume controls (clean, transparent, zero card background)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Brightness6,
                        contentDescription = stringResource(R.string.video_tools_brightness),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Slider(
                        value = brightnessFraction.coerceIn(0.01f, 1f),
                        onValueChange = onBrightnessChange,
                        valueRange = 0.01f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_brightness_slider")
                    )
                    Text(
                        text = "${(brightnessFraction * 100f).roundToInt().coerceIn(1, 100)}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = subtleLabelShadow
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.video_tools_volume),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Slider(
                        value = volumeFraction.coerceIn(0f, 1f),
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_volume_slider")
                    )
                    Text(
                        text = "${(volumeFraction * 100f).roundToInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = subtleLabelShadow
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.5.dp)

            // 5. Decoder (HW / SW) minimalist row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.video_player_decoder_label),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = subtleLabelShadow
                    ),
                    color = Color.White
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VideoDecoderMode.entries.forEach { mode ->
                        val selected = mode == decoderMode
                        MinimalOutlineChip(
                            label = stringResource(decoderShortLabelRes(mode)),
                            active = selected,
                            activeGreen = activeGreen,
                            textShadow = subtleLabelShadow,
                            onClick = { onSelectDecoder(mode) },
                            testTag = "video_tools_decoder_${mode.key}"
                        )
                    }
                }
            }

            // 6. Per-video Playback Engine switcher row (minimalist, zero card box)
            val currentEngineLabel = stringResource(
                if (activeEngineType == EngineType.VLC) {
                    R.string.video_engine_name_vlc
                } else {
                    R.string.video_engine_name_exo
                }
            )
            val otherEngineLabel = stringResource(
                if (activeEngineType == EngineType.VLC) {
                    R.string.video_engine_name_exo
                } else {
                    R.string.video_engine_name_vlc
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable {
                        onDismiss()
                        onSwitchEngine()
                    }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("video_tools_switch_engine"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_tools_play_with_other_engine),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            shadow = subtleLabelShadow
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${stringResource(R.string.video_tools_engine_label)}: $currentEngineLabel",
                        style = MaterialTheme.typography.labelSmall.copy(shadow = subtleLabelShadow),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = activeGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = otherEngineLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = subtleLabelShadow
                        ),
                        color = activeGreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun FourColumnCircularGrid(
    items: List<CircularToolItem>,
    activeGreen: Color,
    textShadow: Shadow
) {
    val rows = items.chunked(4)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                rowItems.forEach { item ->
                    CircularToolButton(
                        item = item,
                        activeGreen = activeGreen,
                        textShadow = textShadow,
                        modifier = Modifier.weight(1f)
                    )
                }
                val emptySlots = 4 - rowItems.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CircularToolButton(
    item: CircularToolItem,
    activeGreen: Color,
    textShadow: Shadow,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        item.active -> activeGreen
        item.enabled -> Color.White.copy(alpha = 0.52f)
        else -> Color.White.copy(alpha = 0.25f)
    }
    val fillColor = if (item.active) activeGreen.copy(alpha = 0.16f) else Color.Transparent
    val contentColor = when {
        item.active -> activeGreen
        item.enabled -> Color.White
        else -> Color.White.copy(alpha = 0.42f)
    }

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = item.onClick)
            .padding(vertical = 2.dp)
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(fillColor)
                .border(
                    width = if (item.active) 1.25.dp else 1.dp,
                    color = borderColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = item.label,
            style = TextStyle(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (item.active) FontWeight.SemiBold else FontWeight.Normal,
                shadow = textShadow
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MinimalOutlineChip(
    label: String,
    active: Boolean,
    activeGreen: Color,
    textShadow: Shadow,
    onClick: () -> Unit,
    testTag: String
) {
    val borderColor = if (active) activeGreen else Color.White.copy(alpha = 0.48f)
    val contentColor = if (active) activeGreen else Color.White
    val fillColor = if (active) activeGreen.copy(alpha = 0.16f) else Color.Transparent

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(fillColor)
                .border(width = 1.dp, color = borderColor, shape = CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = textShadow
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

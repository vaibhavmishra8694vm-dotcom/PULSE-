package com.vgm.player.ui.videos.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.rounded.Memory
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.vgm.player.ui.theme.VgmSurfaceDark
import com.vgm.player.ui.theme.VgmSurfaceHighestDark
import com.vgm.player.ui.videos.player.engine.EngineType
import kotlin.math.roundToInt

/**
 * Right-docked scrollable tools side panel for VideoPlayerScreen (opened from the top-right 3-dot menu).
 * Houses all video tools, playback toggles (Night Mode, Mirror, Orientation, Mute, AB Repeat, Equalizer,
 * Timer, Speed), Repeat Mode selector, Brightness & Volume sliders, Decoder, Info & Share.
 * Closes on tapping outside the panel (on the video scrim) or pressing Back.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val panelSurface = VgmSurfaceDark.copy(alpha = 0.94f)
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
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
                .widthIn(min = 280.dp, max = 360.dp)
                .fillMaxWidth(0.84f)
                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                .background(panelSurface)
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {}
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header row with title + Info + Share quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.video_tools_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactToolPill(
                        icon = Icons.Rounded.Info,
                        label = stringResource(R.string.videos_menu_info),
                        active = false,
                        activeGreen = activeGreen,
                        onClick = {
                            onDismiss()
                            onInfo()
                        },
                        testTag = "video_tools_info"
                    )
                    CompactToolPill(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.menu_share),
                        active = false,
                        activeGreen = activeGreen,
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        testTag = "video_tools_share"
                    )
                }
            }

            // Section 1: Tools
            SectionHeader(stringResource(R.string.video_tools_section_tools), activeGreen)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ToolTile(
                    icon = Icons.Rounded.Audiotrack,
                    label = stringResource(R.string.video_audio_track_title),
                    active = false,
                    activeGreen = activeGreen,
                    onClick = onOpenAudioTrack,
                    testTag = "video_tools_audio_track"
                )
                ToolTile(
                    icon = Icons.Rounded.ClosedCaption,
                    label = stringResource(R.string.video_subtitles_title),
                    active = false,
                    activeGreen = activeGreen,
                    onClick = onOpenSubtitles,
                    testTag = "video_tools_subtitles"
                )
                ToolTile(
                    icon = Icons.Rounded.Headphones,
                    label = stringResource(R.string.video_quick_background),
                    active = false,
                    activeGreen = activeGreen,
                    enabled = backgroundPlayEnabled,
                    onClick = onBackgroundPlay,
                    testTag = "video_tools_background"
                )
                ToolTile(
                    icon = Icons.Rounded.PictureInPictureAlt,
                    label = stringResource(R.string.video_quick_popup),
                    active = false,
                    activeGreen = activeGreen,
                    onClick = onPopupPlay,
                    testTag = "video_tools_popup"
                )
                ToolTile(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = stringResource(
                        if (isFavorite) R.string.video_tools_favorited else R.string.video_tools_favorites
                    ),
                    active = isFavorite,
                    activeGreen = activeGreen,
                    onClick = onToggleFavorite,
                    testTag = "video_tools_favorite"
                )
                ToolTile(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.menu_delete),
                    active = false,
                    activeGreen = activeGreen,
                    isDestructive = true,
                    onClick = {
                        onDismiss()
                        onDelete()
                    },
                    testTag = "video_tools_delete"
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Section 2: Play option (includes moved toggles: Night Mode, Mirror, Orientation, Mute, Speed)
            SectionHeader(stringResource(R.string.video_tools_section_play_option), activeGreen)
            val abSubtitle = when {
                abRepeatState.isLooping -> stringResource(
                    R.string.video_ab_status_ab,
                    formatVideoTimestamp(abRepeatState.pointAMs ?: 0L),
                    formatVideoTimestamp(abRepeatState.pointBMs ?: 0L)
                )
                abRepeatState.hasPointA -> stringResource(
                    R.string.video_ab_status_a,
                    formatVideoTimestamp(abRepeatState.pointAMs ?: 0L)
                )
                else -> stringResource(R.string.video_ab_status_off)
            }
            val timerSubtitle = when (sleepTimerState.mode) {
                SleepTimerMode.DURATION -> formatVideoTimestamp(sleepTimerState.remainingMs)
                SleepTimerMode.END_OF_TRACK -> stringResource(R.string.video_timer_end_chip)
                SleepTimerMode.OFF -> stringResource(R.string.sleep_timer_off)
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

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ToolTile(
                    icon = Icons.Rounded.Bedtime,
                    label = stringResource(R.string.video_quick_night_mode),
                    subtitle = stringResource(if (nightModeEnabled) R.string.settings_on else R.string.settings_off),
                    active = nightModeEnabled,
                    activeGreen = activeGreen,
                    onClick = onOpenNightMode,
                    testTag = "video_tools_night_mode"
                )
                ToolTile(
                    icon = Icons.Rounded.Flip,
                    label = stringResource(R.string.video_quick_mirror),
                    subtitle = stringResource(if (isMirrored) R.string.settings_on else R.string.settings_off),
                    active = isMirrored,
                    activeGreen = activeGreen,
                    onClick = onToggleMirror,
                    testTag = "video_tools_mirror"
                )
                ToolTile(
                    icon = orientationIcon,
                    label = orientationLabel,
                    subtitle = stringResource(orientationModeLabelRes(orientationMode)),
                    active = orientationMode != VideoOrientationMode.AUTO,
                    activeGreen = activeGreen,
                    onClick = onCycleOrientation,
                    testTag = "video_tools_orientation"
                )
                ToolTile(
                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    label = stringResource(R.string.video_quick_mute),
                    subtitle = stringResource(if (isMuted) R.string.settings_on else R.string.settings_off),
                    active = isMuted,
                    activeGreen = activeGreen,
                    onClick = onToggleMute,
                    testTag = "video_tools_mute"
                )
                ToolTile(
                    icon = Icons.Rounded.Repeat,
                    label = stringResource(R.string.video_quick_ab_repeat),
                    subtitle = abSubtitle,
                    active = abRepeatState.hasPointA,
                    activeGreen = activeGreen,
                    onClick = onAbRepeatClick,
                    testTag = "video_tools_ab_repeat"
                )
                if (supportsEqualizer) {
                    ToolTile(
                        icon = Icons.Rounded.Equalizer,
                        label = stringResource(R.string.video_quick_equalizer),
                        subtitle = stringResource(if (equalizerEnabled) R.string.settings_on else R.string.settings_off),
                        active = equalizerEnabled,
                        activeGreen = activeGreen,
                        onClick = onOpenEqualizer,
                        testTag = "video_tools_equalizer"
                    )
                }
                ToolTile(
                    icon = Icons.Rounded.Timer,
                    label = stringResource(R.string.video_tools_timer),
                    subtitle = timerSubtitle,
                    active = sleepTimerState.isActive,
                    activeGreen = activeGreen,
                    onClick = onOpenTimer,
                    testTag = "video_tools_timer"
                )
                ToolTile(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.video_quick_speed),
                    subtitle = formatVideoSpeed(playbackSpeed),
                    active = playbackSpeed != 1.0f,
                    activeGreen = activeGreen,
                    onClick = onOpenSpeed,
                    testTag = "video_tools_speed"
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Section 3: Repeat Mode selector
            SectionHeader(stringResource(R.string.video_tools_section_repeat), activeGreen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoRepeatMode.entries.forEach { mode ->
                    val selected = mode == repeatMode
                    CompactToolPill(
                        icon = repeatModeIcon(mode),
                        label = stringResource(repeatModeLabelRes(mode)),
                        active = selected,
                        activeGreen = activeGreen,
                        onClick = { onSelectRepeatMode(mode) },
                        testTag = "video_tools_repeat_${mode.key}"
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Section 4: Brightness & Volume sliders
            SectionHeader(stringResource(R.string.video_tools_section_display_audio), activeGreen)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Brightness6,
                        contentDescription = stringResource(R.string.video_tools_brightness),
                        tint = activeGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_tools_brightness),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.width(74.dp)
                    )
                    Slider(
                        value = brightnessFraction.coerceIn(0.01f, 1f),
                        onValueChange = onBrightnessChange,
                        valueRange = 0.01f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_brightness_slider")
                    )
                    Text(
                        text = "${(brightnessFraction * 100f).roundToInt().coerceIn(1, 100)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.width(38.dp),
                        textAlign = TextAlign.End
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.video_tools_volume),
                        tint = activeGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_tools_volume),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.width(74.dp)
                    )
                    Slider(
                        value = volumeFraction.coerceIn(0f, 1f),
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeGreen,
                            activeTrackColor = activeGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tools_volume_slider")
                    )
                    Text(
                        text = "${(volumeFraction * 100f).roundToInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.width(38.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Section 5: Decoder (HW / SW)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = activeGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_player_decoder_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoDecoderMode.entries.forEach { mode ->
                        val selected = mode == decoderMode
                        CompactToolPill(
                            icon = Icons.Rounded.Memory,
                            label = stringResource(decoderShortLabelRes(mode)),
                            active = selected,
                            activeGreen = activeGreen,
                            onClick = { onSelectDecoder(mode) },
                            testTag = "video_tools_decoder_${mode.key}"
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Section 6: Per-video Playback Engine switcher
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.video_tools_engine_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = currentEngineLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = activeGreen
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(VgmSurfaceHighestDark.copy(alpha = 0.85f))
                        .border(
                            width = 1.dp,
                            color = activeGreen.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onDismiss()
                            onSwitchEngine()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("video_tools_switch_engine"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = activeGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.video_tools_play_with_other_engine),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.video_tools_play_with_engine, otherEngineLabel),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String, accentColor: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = accentColor
    )
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeGreen: Color,
    onClick: () -> Unit,
    testTag: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    val bgColor = when {
        active -> activeGreen.copy(alpha = 0.22f)
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
        else -> VgmSurfaceHighestDark.copy(alpha = 0.85f)
    }
    val borderColor = when {
        active -> activeGreen
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.50f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val contentColor = when {
        isDestructive -> MaterialTheme.colorScheme.error
        active -> activeGreen
        enabled -> Color.White
        else -> Color.White.copy(alpha = 0.40f)
    }

    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 92.dp, minHeight = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeGreen else Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactToolPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeGreen: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (active) activeGreen else VgmSurfaceHighestDark
    val contentColor = if (active) Color.Black else Color.White

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(bgColor)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

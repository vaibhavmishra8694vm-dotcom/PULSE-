package com.vgm.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.videos.player.engine.EngineType
import kotlin.math.roundToInt

internal data class VideoToolTile(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit
)

internal val TileSurfaceColor = Color(0xD9161616)

@Composable
internal fun VideoToolsBrightnessVolumeGroup(
    brightnessFraction: Float,
    volumeFraction: Float,
    activeGreen: Color,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit
) {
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
}

@Composable
internal fun VideoToolsDecoderEngineGroup(
    decoderMode: VideoDecoderMode,
    activeEngineType: EngineType,
    activeGreen: Color,
    onSelectDecoder: (VideoDecoderMode) -> Unit,
    onSwitchEngine: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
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

@Composable
internal fun FourColumnTileGrid(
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

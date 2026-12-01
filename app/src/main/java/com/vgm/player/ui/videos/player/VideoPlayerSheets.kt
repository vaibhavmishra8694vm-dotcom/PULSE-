package com.vgm.player.ui.videos.player

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Crop169
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.VIDEO_SPEED_PRESETS
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.ui.components.VgmSheetDragHandle
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme
import kotlin.math.abs
import kotlin.math.roundToInt

@StringRes
fun aspectRatioLabelRes(mode: VideoAspectRatioMode): Int = when (mode) {
    VideoAspectRatioMode.FIT -> R.string.video_player_aspect_fit
    VideoAspectRatioMode.FILL -> R.string.video_player_aspect_fill
    VideoAspectRatioMode.ZOOM -> R.string.video_player_aspect_zoom
    VideoAspectRatioMode.RATIO_16_9 -> R.string.video_player_aspect_16_9
    VideoAspectRatioMode.RATIO_4_3 -> R.string.video_player_aspect_4_3
    VideoAspectRatioMode.ORIGINAL -> R.string.video_player_aspect_original
}

@StringRes
fun repeatModeLabelRes(mode: VideoRepeatMode): Int = when (mode) {
    VideoRepeatMode.ORDER -> R.string.video_player_repeat_order
    VideoRepeatMode.REPEAT_ONE -> R.string.video_player_repeat_one
    VideoRepeatMode.SHUFFLE -> R.string.video_player_repeat_shuffle
    VideoRepeatMode.REPEAT_ALL -> R.string.video_player_repeat_all
    VideoRepeatMode.STOP_AFTER_CURRENT -> R.string.video_player_repeat_stop
}

@StringRes
fun orientationModeLabelRes(mode: VideoOrientationMode): Int = when (mode) {
    VideoOrientationMode.AUTO -> R.string.video_player_orientation_auto
    VideoOrientationMode.LANDSCAPE -> R.string.video_player_orientation_landscape
    VideoOrientationMode.PORTRAIT -> R.string.video_player_orientation_portrait
}

@StringRes
fun decoderShortLabelRes(mode: VideoDecoderMode): Int = when (mode) {
    VideoDecoderMode.HW -> R.string.video_player_decoder_hw
    VideoDecoderMode.SW -> R.string.video_player_decoder_sw
}

fun repeatModeIcon(mode: VideoRepeatMode): ImageVector = when (mode) {
    VideoRepeatMode.ORDER -> Icons.Rounded.PlayArrow
    VideoRepeatMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
    VideoRepeatMode.SHUFFLE -> Icons.Rounded.Shuffle
    VideoRepeatMode.REPEAT_ALL -> Icons.Rounded.Repeat
    VideoRepeatMode.STOP_AFTER_CURRENT -> Icons.Rounded.StopCircle
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoSpeedBottomSheet(
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    onResetTo1x: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        shape = VgmShapes.SheetTop,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_speed_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
                ) {
                    Text(
                        text = stringResource(R.string.video_player_speed_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formatVideoSpeed(currentSpeed),
                            style = VgmTextStyles.TabularTimer,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent
                        )
                    }
                }

                TextButton(
                    onClick = onResetTo1x,
                    modifier = Modifier
                        .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                        .testTag("video_speed_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(VgmIconSize.Compact)
                    )
                    Spacer(modifier = Modifier.width(VgmSpacing.Xs))
                    Text(
                        text = stringResource(R.string.video_player_speed_reset),
                        color = colors.textSecondary
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = currentSpeed.coerceIn(0.25f, 8.0f),
                    onValueChange = { raw ->
                        val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.25f, 8.0f)
                        onSpeedChange(snapped)
                    },
                    valueRange = 0.25f..8.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_speed_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "0.25x", style = VgmTextStyles.TabularBadge, color = colors.textSecondary)
                    Text(text = "1x", style = VgmTextStyles.TabularBadge, color = colors.textSecondary)
                    Text(text = "8x", style = VgmTextStyles.TabularBadge, color = colors.textSecondary)
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
            ) {
                VIDEO_SPEED_PRESETS.forEach { preset ->
                    val isSelected = abs(currentSpeed - preset) < 0.02f
                    val label = formatVideoSpeed(preset)
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 40.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.accent else colors.pillUnselected)
                            .clickable { onSpeedChange(preset) }
                            .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm)
                            .testTag("video_speed_preset_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = VgmTextStyles.TabularTimer,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) colors.onAccent else colors.pillUnselectedContent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(VgmSpacing.Md))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAspectRatioBottomSheet(
    currentMode: VideoAspectRatioMode,
    onSelectMode: (VideoAspectRatioMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        shape = VgmShapes.SheetTop,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_aspect_ratio_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = VgmSpacing.Lg)
        ) {
            Text(
                text = stringResource(R.string.video_player_aspect_ratio_label),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Sm)
            )

            VideoAspectRatioMode.entries.forEach { mode ->
                val icon = when (mode) {
                    VideoAspectRatioMode.FIT -> Icons.Rounded.FitScreen
                    VideoAspectRatioMode.FILL -> Icons.Rounded.ZoomOutMap
                    VideoAspectRatioMode.ZOOM -> Icons.Rounded.Crop
                    VideoAspectRatioMode.RATIO_16_9 -> Icons.Rounded.Crop169
                    VideoAspectRatioMode.RATIO_4_3 -> Icons.Rounded.AspectRatio
                    VideoAspectRatioMode.ORIGINAL -> Icons.Rounded.CropFree
                }
                VideoSheetOptionRow(
                    icon = icon,
                    title = stringResource(aspectRatioLabelRes(mode)),
                    subtitle = null,
                    selected = mode == currentMode,
                    onClick = {
                        onSelectMode(mode)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("video_aspect_option_${mode.key}")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoRepeatModeBottomSheet(
    currentMode: VideoRepeatMode,
    onSelectMode: (VideoRepeatMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        shape = VgmShapes.SheetTop,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_repeat_mode_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = VgmSpacing.Lg)
        ) {
            Text(
                text = stringResource(R.string.video_player_repeat_label),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Sm)
            )

            VideoRepeatMode.entries.forEach { mode ->
                VideoSheetOptionRow(
                    icon = repeatModeIcon(mode),
                    title = stringResource(repeatModeLabelRes(mode)),
                    subtitle = null,
                    selected = mode == currentMode,
                    onClick = {
                        onSelectMode(mode)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("video_repeat_option_${mode.key}")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDecoderBottomSheet(
    currentMode: VideoDecoderMode,
    onSelectMode: (VideoDecoderMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        shape = VgmShapes.SheetTop,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_decoder_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = VgmSpacing.Lg)
        ) {
            Text(
                text = stringResource(R.string.video_player_decoder_label),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Sm)
            )

            VideoSheetOptionRow(
                icon = Icons.Rounded.Memory,
                title = stringResource(R.string.video_player_decoder_hw_full),
                subtitle = stringResource(R.string.video_player_decoder_hw_desc),
                selected = currentMode == VideoDecoderMode.HW,
                onClick = {
                    onSelectMode(VideoDecoderMode.HW)
                    onDismiss()
                },
                modifier = Modifier.testTag("video_decoder_option_hw")
            )

            VideoSheetOptionRow(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.video_player_decoder_sw_full),
                subtitle = stringResource(R.string.video_player_decoder_sw_desc),
                selected = currentMode == VideoDecoderMode.SW,
                onClick = {
                    onSelectMode(VideoDecoderMode.SW)
                    onDismiss()
                },
                modifier = Modifier.testTag("video_decoder_option_sw")
            )
        }
    }
}

@Composable
private fun VideoSheetOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.textSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(VgmSpacing.Lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.width(VgmSpacing.Md))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(VgmIconSize.Small)
            )
        }
    }
}

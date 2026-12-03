package com.vgm.player.ui.videos.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.AUDIO_DELAY_STEP_MS
import com.vgm.player.domain.model.SUBTITLE_DELAY_STEP_MS
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.SubtitleBackgroundOption
import com.vgm.player.domain.model.SubtitleColorOption
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAudioTrackOption
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.ui.components.VgmSheetDragHandle
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme
import kotlin.math.roundToInt

private val VIDEO_TIMER_PRESET_MINUTES = listOf(5, 10, 15, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoNightModeSheet(
    enabled: Boolean,
    strength: Float,
    onSetEnabled: (Boolean) -> Unit,
    onSetStrength: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VgmShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_night_mode_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = VgmSpacing.Lg)
                .padding(bottom = VgmSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Lg)
        ) {
            Text(
                text = stringResource(R.string.video_night_mode_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = if (enabled) colors.accent else colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(VgmSpacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_night_mode_enable),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.video_night_mode_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onSetEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent
                    ),
                    modifier = Modifier.testTag("video_night_mode_switch")
                )
            }

            val pct = (strength * 100f).roundToInt().coerceIn(10, 85)
            Text(
                text = stringResource(R.string.video_night_mode_strength, pct),
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) colors.accent else colors.textSecondary
            )

            Slider(
                value = strength.coerceIn(0.10f, 0.85f),
                onValueChange = { newVal ->
                    if (!enabled) onSetEnabled(true)
                    onSetStrength(newVal)
                },
                valueRange = 0.10f..0.85f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_night_mode_slider")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSubtitleSheet(
    tracks: List<VideoSubtitleTrackOption>,
    subtitleDisabled: Boolean,
    selectedTrackKey: String?,
    subtitleDelayMs: Long,
    style: SubtitleStyleSettings,
    onDisableSubtitles: () -> Unit,
    onSelectTrack: (VideoSubtitleTrackOption) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onUpdateStyle: (SubtitleStyleSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VgmShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_subtitle_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VgmSpacing.Lg)
                .padding(bottom = VgmSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
        ) {
            Text(
                text = stringResource(R.string.video_subtitles_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )

            TrackSelectionRow(
                label = stringResource(R.string.video_subtitles_off),
                selected = subtitleDisabled,
                onClick = onDisableSubtitles,
                testTag = "video_subtitle_off"
            )

            if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.video_subtitles_none_embedded),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = VgmSpacing.Xs)
                )
            } else {
                tracks.forEachIndexed { idx, track ->
                    val isSelected = !subtitleDisabled && (
                        selectedTrackKey == track.key ||
                            (selectedTrackKey == null && idx == 0)
                        )
                    TrackSelectionRow(
                        label = track.label,
                        selected = isSelected,
                        onClick = { onSelectTrack(track) },
                        testTag = "video_subtitle_track_$idx"
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                    .clip(VgmShapes.Medium)
                    .background(colors.surface)
                    .clickable(onClick = onPickSubtitleFile)
                    .padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Md)
                    .testTag("video_subtitle_add_file_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(VgmIconSize.Compact)
                )
                Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                Text(
                    text = stringResource(R.string.video_subtitles_add_file),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary
                )
            }

            DelayAdjusterRow(
                title = stringResource(R.string.video_subtitles_delay_title),
                delayMs = subtitleDelayMs,
                stepMs = SUBTITLE_DELAY_STEP_MS,
                onAdjustDelay = onAdjustDelay,
                testTagPrefix = "video_subtitle_delay"
            )

            SubtitleStyleEditor(
                style = style,
                onUpdateStyle = onUpdateStyle
            )
        }
    }
}

@Composable
fun SubtitleStyleEditor(
    style: SubtitleStyleSettings,
    onUpdateStyle: (SubtitleStyleSettings) -> Unit
) {
    val colors = VgmTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)) {
        Text(
            text = stringResource(R.string.video_subtitles_style_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        )

        Text(
            text = stringResource(R.string.video_subtitles_size_label, style.textSizeSp.roundToInt()),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        Slider(
            value = style.textSizeSp.coerceIn(12f, 36f),
            onValueChange = { onUpdateStyle(style.copy(textSizeSp = it.roundToInt().toFloat())) },
            valueRange = 12f..36f,
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
            modifier = Modifier.testTag("subtitle_style_size_slider")
        )

        Text(
            text = stringResource(R.string.video_subtitles_color_label),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
        ) {
            SubtitleColorOption.entries.forEach { option ->
                val selected = style.textColor == option
                val label = when (option) {
                    SubtitleColorOption.WHITE -> stringResource(R.string.video_subtitles_color_white)
                    SubtitleColorOption.YELLOW -> stringResource(R.string.video_subtitles_color_yellow)
                    SubtitleColorOption.GREEN -> stringResource(R.string.video_subtitles_color_green)
                    SubtitleColorOption.CYAN -> stringResource(R.string.video_subtitles_color_cyan)
                }
                StyleOptionChip(
                    label = label,
                    selected = selected,
                    swatchColor = Color(option.argb),
                    onClick = { onUpdateStyle(style.copy(textColor = option)) },
                    testTag = "subtitle_color_${option.key}"
                )
            }
        }

        Text(
            text = stringResource(R.string.video_subtitles_bg_label),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
        ) {
            SubtitleBackgroundOption.entries.forEach { option ->
                val selected = style.background == option
                val label = when (option) {
                    SubtitleBackgroundOption.SEMI_TRANSPARENT -> stringResource(R.string.video_subtitles_bg_semi)
                    SubtitleBackgroundOption.SOLID_BLACK -> stringResource(R.string.video_subtitles_bg_solid)
                    SubtitleBackgroundOption.NONE -> stringResource(R.string.video_subtitles_bg_none)
                }
                StyleOptionChip(
                    label = label,
                    selected = selected,
                    swatchColor = null,
                    onClick = { onUpdateStyle(style.copy(background = option)) },
                    testTag = "subtitle_bg_${option.key}"
                )
            }
        }

        Text(
            text = stringResource(R.string.video_subtitles_padding_label, style.bottomPaddingDp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        Slider(
            value = style.bottomPaddingDp.toFloat().coerceIn(8f, 120f),
            onValueChange = { onUpdateStyle(style.copy(bottomPaddingDp = it.roundToInt())) },
            valueRange = 8f..120f,
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
            modifier = Modifier.testTag("subtitle_style_padding_slider")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAudioTrackSheet(
    tracks: List<VideoAudioTrackOption>,
    selectedTrackKey: String?,
    audioDelayMs: Long,
    onSelectTrack: (VideoAudioTrackOption) -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VgmShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_audio_track_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VgmSpacing.Lg)
                .padding(bottom = VgmSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
        ) {
            Text(
                text = stringResource(R.string.video_audio_track_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )

            if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.video_audio_track_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                tracks.forEachIndexed { idx, track ->
                    val isSelected = selectedTrackKey == track.key || (selectedTrackKey == null && idx == 0)
                    TrackSelectionRow(
                        label = track.label,
                        selected = isSelected,
                        onClick = { onSelectTrack(track) },
                        testTag = "video_audio_track_$idx"
                    )
                }
            }

            DelayAdjusterRow(
                title = stringResource(R.string.video_audio_delay_title),
                delayMs = audioDelayMs,
                stepMs = AUDIO_DELAY_STEP_MS,
                onAdjustDelay = onAdjustDelay,
                testTagPrefix = "video_audio_delay"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSleepTimerSheet(
    timerState: SleepTimerState,
    onStartMinutes: (Int) -> Unit,
    onSetEndOfVideo: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VgmTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VgmShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        dragHandle = { VgmSheetDragHandle() },
        modifier = Modifier.testTag("video_sleep_timer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VgmSpacing.Lg)
                .padding(bottom = VgmSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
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
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_timer_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                if (timerState.isActive) {
                    TextButton(
                        onClick = {
                            onCancel()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("video_timer_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.video_timer_cancel),
                            color = colors.destructive
                        )
                    }
                }
            }

            VIDEO_TIMER_PRESET_MINUTES.forEach { mins ->
                val isSelected = timerState.mode == SleepTimerMode.DURATION &&
                    timerState.totalDurationMs == mins * 60_000L
                TrackSelectionRow(
                    label = pluralStringResource(R.plurals.sleep_timer_minutes_count, mins, mins),
                    selected = isSelected,
                    onClick = {
                        onStartMinutes(mins)
                        onDismiss()
                    },
                    testTag = "video_timer_preset_${mins}m"
                )
            }

            TrackSelectionRow(
                label = stringResource(R.string.video_timer_end_of_video),
                selected = timerState.mode == SleepTimerMode.END_OF_TRACK,
                onClick = {
                    onSetEndOfVideo()
                    onDismiss()
                },
                testTag = "video_timer_end_of_video"
            )
        }
    }
}

@Composable
private fun TrackSelectionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = VgmTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
            .clip(VgmShapes.Medium)
            .background(if (selected) colors.accent.copy(alpha = 0.14f) else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Md)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.accent else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(VgmIconSize.Small)
            )
        }
    }
}

@Composable
private fun DelayAdjusterRow(
    title: String,
    delayMs: Long,
    stepMs: Long,
    onAdjustDelay: (Long) -> Unit,
    testTagPrefix: String
) {
    val colors = VgmTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            Text(
                text = stringResource(R.string.video_delay_ms_format, delayMs),
                style = VgmTextStyles.TabularTimer,
                color = if (delayMs != 0L) colors.accent else colors.textPrimary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .clickable { onAdjustDelay(delayMs - stepMs) }
                    .testTag("${testTagPrefix}_minus"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(VgmSpacing.Xs))
                Text("${stepMs}ms", style = VgmTextStyles.TabularTimer, color = colors.textPrimary)
            }

            TextButton(
                onClick = { onAdjustDelay(0L) },
                modifier = Modifier
                    .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                    .testTag("${testTagPrefix}_reset")
            ) {
                Text(stringResource(R.string.video_delay_reset), color = colors.textSecondary)
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .clickable { onAdjustDelay(delayMs + stepMs) }
                    .testTag("${testTagPrefix}_plus"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(VgmSpacing.Xs))
                Text("${stepMs}ms", style = VgmTextStyles.TabularTimer, color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun StyleOptionChip(
    label: String,
    selected: Boolean,
    swatchColor: Color?,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = VgmTheme.colors
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = VgmSpacing.Xs)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) colors.pillSelected else colors.pillUnselected)
                .padding(horizontal = VgmSpacing.Md, vertical = VgmSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.pillSelectedContent else colors.pillUnselectedContent
            )
        }
    }
}

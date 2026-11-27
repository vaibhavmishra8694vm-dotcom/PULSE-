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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
import com.vgm.player.domain.model.VideoBookmark
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.domain.model.formatVideoTimestamp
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
    val primary = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("video_night_mode_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.video_night_mode_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = if (enabled) primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_night_mode_enable),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.video_night_mode_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onSetEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = primary
                    ),
                    modifier = Modifier.testTag("video_night_mode_switch")
                )
            }

            val pct = (strength * 100f).roundToInt().coerceIn(10, 85)
            Text(
                text = stringResource(R.string.video_night_mode_strength, pct),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) primary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Slider(
                value = strength.coerceIn(0.10f, 0.85f),
                onValueChange = { newVal ->
                    if (!enabled) onSetEnabled(true)
                    onSetStrength(newVal)
                },
                valueRange = 0.10f..0.85f,
                colors = SliderDefaults.colors(
                    thumbColor = primary,
                    activeTrackColor = primary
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
    val primary = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("video_subtitle_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.video_subtitles_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // "Off" row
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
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

            OutlinedButton(
                onClick = onPickSubtitleFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("video_subtitle_add_file_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.video_subtitles_add_file))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Subtitle delay (+/- 100 ms)
            DelayAdjusterRow(
                title = stringResource(R.string.video_subtitles_delay_title),
                delayMs = subtitleDelayMs,
                stepMs = SUBTITLE_DELAY_STEP_MS,
                onAdjustDelay = onAdjustDelay,
                testTagPrefix = "video_subtitle_delay"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Global Subtitle Style controls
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
    val primary = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.video_subtitles_style_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primary
        )

        // Text Size
        Text(
            text = stringResource(R.string.video_subtitles_size_label, style.textSizeSp.roundToInt()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Slider(
            value = style.textSizeSp.coerceIn(12f, 36f),
            onValueChange = { onUpdateStyle(style.copy(textSizeSp = it.roundToInt().toFloat())) },
            valueRange = 12f..36f,
            colors = SliderDefaults.colors(thumbColor = primary, activeTrackColor = primary),
            modifier = Modifier.testTag("subtitle_style_size_slider")
        )

        // Text Color
        Text(
            text = stringResource(R.string.video_subtitles_color_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        // Background
        Text(
            text = stringResource(R.string.video_subtitles_bg_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        // Bottom padding
        Text(
            text = stringResource(R.string.video_subtitles_padding_label, style.bottomPaddingDp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Slider(
            value = style.bottomPaddingDp.toFloat().coerceIn(8f, 120f),
            onValueChange = { onUpdateStyle(style.copy(bottomPaddingDp = it.roundToInt())) },
            valueRange = 8f..120f,
            colors = SliderDefaults.colors(thumbColor = primary, activeTrackColor = primary),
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("video_audio_track_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.video_audio_track_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.video_audio_track_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
fun VideoBookmarksSheet(
    currentPositionMs: Long,
    bookmarks: List<VideoBookmark>,
    onAddBookmark: (positionMs: Long, label: String) -> Unit,
    onSeekToBookmark: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteInput by remember { mutableStateOf("") }
    val primary = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("video_bookmarks_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.video_bookmarks_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                placeholder = { Text(stringResource(R.string.video_bookmarks_add_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_bookmark_label_input")
            )

            Button(
                onClick = {
                    onAddBookmark(currentPositionMs, noteInput.trim())
                    noteInput = ""
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("video_bookmark_save_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.video_bookmarks_save_at, formatVideoTimestamp(currentPositionMs)))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (bookmarks.isEmpty()) {
                Text(
                    text = stringResource(R.string.video_bookmarks_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                bookmarks.forEach { bm ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                                onDeleteBookmark(bm.id)
                                true
                            } else {
                                false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.video_bookmarks_delete_desc),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable {
                                    onSeekToBookmark(bm.positionMs)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("video_bookmark_item_${bm.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = formatVideoTimestamp(bm.positionMs),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = primary
                            )
                            Text(
                                text = bm.label.ifBlank { formatVideoTimestamp(bm.positionMs) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteBookmark(bm.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_bookmark_delete_${bm.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.video_bookmarks_delete_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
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
    val primary = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("video_sleep_timer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = primary
                    )
                    Text(
                        text = stringResource(R.string.video_timer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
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
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            VIDEO_TIMER_PRESET_MINUTES.forEach { mins ->
                val isSelected = timerState.mode == SleepTimerMode.DURATION &&
                    timerState.totalDurationMs == mins * 60_000L
                TrackSelectionRow(
                    label = stringResource(R.string.sleep_timer_minutes, mins),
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
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(20.dp)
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
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = primary
            )
            Text(
                text = stringResource(R.string.video_delay_ms_format, delayMs),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (delayMs != 0L) primary else MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onAdjustDelay(delayMs - stepMs) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_minus")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${stepMs}ms")
            }

            TextButton(
                onClick = { onAdjustDelay(0L) },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_reset")
            ) {
                Text(stringResource(R.string.video_delay_reset))
            }

            OutlinedButton(
                onClick = { onAdjustDelay(delayMs + stepMs) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_plus")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${stepMs}ms")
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
    val primary = MaterialTheme.colorScheme.primary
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
                .background(if (selected) primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(
                    width = 1.dp,
                    color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = CircleShape
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.4f), CircleShape)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

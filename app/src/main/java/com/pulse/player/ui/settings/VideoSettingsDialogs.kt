package com.pulse.player.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.SUPPORTED_LONG_PRESS_SPEEDS
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.formatVideoSpeed
import com.pulse.player.domain.model.sanitizeLongPressSpeed
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
import com.pulse.player.ui.videos.player.SubtitleStyleEditor
import com.pulse.player.ui.videos.player.aspectRatioLabelRes
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import com.pulse.player.ui.videos.player.orientationModeLabelRes
import kotlin.math.roundToInt

@Composable
fun VideoAspectRatioSettingsDialog(
    currentMode: VideoAspectRatioMode,
    onSelectMode: (VideoAspectRatioMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_aspect_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VideoAspectRatioMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .clip(PulseShapes.Small)
                            .pulseQuietRowClickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
                            .testTag("settings_aspect_${mode.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectMode(mode)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                        Text(
                            text = stringResource(aspectRatioLabelRes(mode)),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) colors.accent else colors.textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun VideoOrientationSettingsDialog(
    currentMode: VideoOrientationMode,
    onSelectMode: (VideoOrientationMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_orientation_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VideoOrientationMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .clip(PulseShapes.Small)
                            .pulseQuietRowClickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
                            .testTag("settings_orientation_${mode.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectMode(mode)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                        Text(
                            text = stringResource(orientationModeLabelRes(mode)),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) colors.accent else colors.textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun VideoDoubleTapSeekDialog(
    currentSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    var sliderVal by remember(currentSeconds) {
        mutableFloatStateOf(currentSeconds.coerceIn(5, 30).toFloat())
    }
    val selectedSec = sliderVal.roundToInt().coerceIn(5, 30)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_double_tap_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)) {
                Text(
                    text = pluralStringResource(R.plurals.settings_seconds_count, selectedSec, selectedSec),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    valueRange = 5f..30f,
                    steps = 24,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.textPrimary.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.testTag("settings_double_tap_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(R.string.settings_seconds_short, 5),
                        style = PulseTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                    Text(
                        stringResource(R.string.settings_seconds_short, 15),
                        style = PulseTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                    Text(
                        stringResource(R.string.settings_seconds_short, 30),
                        style = PulseTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedSec)
                    onDismiss()
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("settings_double_tap_apply")
            ) {
                Text(stringResource(R.string.apply_button), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun VideoSubtitleDefaultsDialog(
    currentStyle: SubtitleStyleSettings,
    onUpdateStyle: (SubtitleStyleSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_subtitle_defaults_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                item(key = "subtitle_style_editor", contentType = "subtitle_style_editor") {
                    SubtitleStyleEditor(
                        style = currentStyle,
                        onUpdateStyle = onUpdateStyle
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("settings_subtitle_defaults_done")
            ) {
                Text(stringResource(R.string.done_button), fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun VideoLongPressSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val normalizedCurrent = sanitizeLongPressSpeed(currentSpeed)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_long_press_speed_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SUPPORTED_LONG_PRESS_SPEEDS.forEach { speed ->
                    val selected = kotlin.math.abs(normalizedCurrent - speed) < 0.01f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .clip(PulseShapes.Small)
                            .pulseQuietRowClickable {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                            .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
                            .testTag("settings_long_press_speed_${speed.toInt()}x"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectSpeed(speed)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                        Text(
                            text = formatVideoSpeed(speed),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) colors.accent else colors.textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun VideoPlaybackEngineDialog(
    currentPreference: VideoEnginePreference,
    onSelectPreference: (VideoEnginePreference) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_engine_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VideoEnginePreference.entries.forEach { pref ->
                    val selected = pref == currentPreference
                    val labelRes = when (pref) {
                        VideoEnginePreference.AUTO -> R.string.settings_video_engine_auto
                        VideoEnginePreference.EXO -> R.string.settings_video_engine_exo
                        VideoEnginePreference.VLC -> R.string.settings_video_engine_vlc
                    }
                    val descRes = when (pref) {
                        VideoEnginePreference.AUTO -> R.string.settings_video_engine_auto_desc
                        VideoEnginePreference.EXO -> R.string.settings_video_engine_exo_desc
                        VideoEnginePreference.VLC -> R.string.settings_video_engine_vlc_desc
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .clip(PulseShapes.Small)
                            .pulseQuietRowClickable {
                                onSelectPreference(pref)
                                onDismiss()
                            }
                            .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm)
                            .testTag("settings_video_engine_${pref.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectPreference(pref)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) colors.accent else colors.textPrimary
                            )
                            Text(
                                text = stringResource(descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun ClearVideoResumePositionsDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_clear_resume_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_video_clear_resume_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.destructive,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("settings_confirm_clear_resume_button")
            ) {
                Text(
                    text = stringResource(R.string.clear_confirm_button),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun HiddenVideoFoldersDialog(
    hiddenFolders: List<HiddenFolderItem>,
    onUnhideFolder: (HiddenFolderItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_video_hidden_folders_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            if (hiddenFolders.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = PulseSpacing.Xl),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOff,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.Sm))
                    Text(
                        text = stringResource(R.string.settings_video_hidden_folders_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                ) {
                    items(
                        items = hiddenFolders,
                        key = { it.folderKey },
                        contentType = { "hidden_video_folder_row" }
                    ) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = PulseSpacing.Xs)
                                .testTag("hidden_video_folder_${folder.folderKey}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (folder.videoCount > 0) {
                                        "${folder.path} • ${folder.videoCount}"
                                    } else {
                                        folder.path
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                            TextButton(
                                onClick = { onUnhideFolder(folder) },
                                modifier = Modifier.testTag("unhide_video_folder_${folder.folderKey}")
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_video_unhide_button),
                                    color = colors.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_button), color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

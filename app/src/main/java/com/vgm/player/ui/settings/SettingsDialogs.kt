package com.vgm.player.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.vgm.player.R
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.DeviceFolder
import com.vgm.player.ui.components.vgmQuietRowClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTextStyles
import com.vgm.player.ui.theme.VgmTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CrossfadeSliderDialog(
    currentSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    var sliderVal by remember(currentSeconds) { mutableFloatStateOf(currentSeconds.toFloat()) }
    val selectedInt = sliderVal.roundToInt().coerceIn(0, 12)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_crossfade_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)) {
                Text(
                    text = if (selectedInt == 0) {
                        stringResource(R.string.settings_crossfade_dialog_off)
                    } else {
                        stringResource(R.string.settings_crossfade_dialog_active, selectedInt)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (selectedInt > 0) colors.accent else colors.textSecondary
                )

                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    valueRange = 0f..12f,
                    steps = 11,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.textPrimary.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.testTag("crossfade_dialog_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(R.string.settings_off),
                        style = VgmTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                    Text(
                        stringResource(R.string.settings_seconds_short, 6),
                        style = VgmTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                    Text(
                        stringResource(R.string.settings_seconds_short, 12),
                        style = VgmTextStyles.TabularBadge,
                        color = colors.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedInt)
                    onDismiss()
                },
                shape = VgmShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("crossfade_dialog_apply")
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
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_playback_speed_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppSettings.SUPPORTED_PLAYBACK_SPEEDS.forEach { speed ->
                    val selected = kotlin.math.abs(currentSpeed - speed) < 0.01f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                            .clip(VgmShapes.Small)
                            .vgmQuietRowClickable {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                            .padding(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Xs),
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
                        Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                        Text(
                            text = formatSpeedLabel(speed),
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
fun MinDurationFilterDialog(
    currentSeconds: Int,
    onSelectSeconds: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_min_duration_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_min_duration_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = VgmSpacing.Sm)
                )
                AppSettings.SUPPORTED_MIN_DURATIONS.forEach { seconds ->
                    val selected = currentSeconds == seconds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                            .clip(VgmShapes.Small)
                            .vgmQuietRowClickable {
                                onSelectSeconds(seconds)
                                onDismiss()
                            }
                            .padding(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectSeconds(seconds)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                        Text(
                            text = pluralStringResource(R.plurals.settings_seconds_count, seconds, seconds),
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
fun ExcludedFoldersDialog(
    folders: List<DeviceFolder>,
    isLoading: Boolean,
    onToggleFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_excluded_folders_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.settings_excluded_folders_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(VgmSpacing.Md))

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }
                    folders.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = VgmSpacing.Xl),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOff,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(VgmSpacing.Sm))
                            Text(
                                text = stringResource(R.string.settings_excluded_folders_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(
                                items = folders,
                                key = { it.path },
                                contentType = { "excluded_folder_row" }
                            ) { folder ->
                                val filesLabel = pluralStringResource(
                                    R.plurals.settings_files_count,
                                    folder.trackCount,
                                    folder.trackCount
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = VgmIconSize.TouchTarget)
                                        .clip(VgmShapes.Small)
                                        .vgmQuietRowClickable { onToggleFolder(folder.path) }
                                        .padding(horizontal = VgmSpacing.Xs, vertical = VgmSpacing.Xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = folder.isExcluded,
                                        onCheckedChange = { onToggleFolder(folder.path) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.accent,
                                            checkmarkColor = colors.onAccent,
                                            uncheckedColor = colors.textSecondary
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(VgmSpacing.Xs))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.folder_files_format,
                                                folder.path,
                                                filesLabel
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = VgmShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(stringResource(R.string.done_button), fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun ClearHistoryConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.clear_history_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.clear_history_dialog_body),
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
                shape = VgmShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.destructive,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("confirm_clear_history_button")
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
fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    val licenses = listOf(
        "AndroidX Media3 (ExoPlayer & MediaSession)" to "Apache License 2.0",
        "libVLC (VideoLAN)" to "GNU LGPL v2.1",
        "Jetpack Compose & Material 3" to "Apache License 2.0",
        "AndroidX Room Persistence Library" to "Apache License 2.0",
        "AndroidX DataStore Preferences" to "Apache License 2.0",
        "AndroidX Palette" to "Apache License 2.0",
        "Coil Image Loading" to "Apache License 2.0",
        "Kotlinx Coroutines" to "Apache License 2.0"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.licenses_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
            ) {
                items(
                    items = licenses,
                    key = { it.first },
                    contentType = { "license_row" }
                ) { (lib, license) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(VgmSpacing.Sm))
                        Column {
                            Text(
                                text = lib,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Text(
                                text = license,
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
                Text(stringResource(R.string.close_button), color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun formatSpeedLabel(speed: Float): String {
    return if (speed == 1.0f) {
        stringResource(R.string.settings_playback_speed_normal)
    } else {
        String.format(Locale.US, "%.2gx", speed)
    }
}

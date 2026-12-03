package com.vgm.player.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.vgm.player.R
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.ProfileAccentColor
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmTheme

@Composable
fun themeModeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system_default)
    AppThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
    AppThemeMode.DARK -> stringResource(R.string.settings_theme_black)
    AppThemeMode.DARK_GRAY -> stringResource(R.string.settings_theme_dark_gray)
}

@Composable
fun profileAccentLabel(accent: ProfileAccentColor): String = when (accent) {
    ProfileAccentColor.ELECTRIC_TEAL -> stringResource(R.string.profile_accent_electric_teal)
    ProfileAccentColor.CYBER_VIOLET -> stringResource(R.string.profile_accent_cyber_violet)
    ProfileAccentColor.EMERALD_MINT -> stringResource(R.string.profile_accent_emerald_mint)
    ProfileAccentColor.AMBER_GOLD -> stringResource(R.string.profile_accent_amber_gold)
    ProfileAccentColor.CORAL_ROSE -> stringResource(R.string.profile_accent_coral_rose)
    ProfileAccentColor.COBALT_BLUE -> stringResource(R.string.profile_accent_cobalt_blue)
}

@Composable
fun equalizerPresetLabel(preset: EqualizerPresetOption): String = when (preset) {
    EqualizerPresetOption.FLAT -> stringResource(R.string.eq_preset_flat)
    EqualizerPresetOption.BASS_BOOST -> stringResource(R.string.eq_preset_bass_boost)
    EqualizerPresetOption.VGM_ARCADE -> stringResource(R.string.eq_preset_vgm_arcade)
    EqualizerPresetOption.ORCHESTRAL -> stringResource(R.string.eq_preset_orchestral)
    EqualizerPresetOption.VOCAL_CLEAR -> stringResource(R.string.eq_preset_vocal_clear)
    EqualizerPresetOption.ROCK_SYNTH -> stringResource(R.string.eq_preset_rock_synth)
    EqualizerPresetOption.CUSTOM -> stringResource(R.string.eq_preset_custom)
}

@Composable
fun ResetSettingsConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reset_settings_dialog"),
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_body),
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
                modifier = Modifier.testTag("confirm_reset_settings_button")
            ) {
                Text(
                    text = stringResource(R.string.settings_reset_confirm_button),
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

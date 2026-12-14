package com.pulse.player.ui.player

import android.content.Intent
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.player.AudioOutputCategory
import com.pulse.player.player.AudioOutputDevice
import com.pulse.player.player.AudioOutputHelper
import com.pulse.player.ui.components.PulseSheetDragHandle
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputDialog(
    activeDeviceId: Int?,
    accentColor: Color,
    onSelectDevice: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val effectiveAccent = colors.accent
    val context = LocalContext.current
    val view = LocalView.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val devices = remember(context, activeDeviceId) {
        AudioOutputHelper.getAvailableOutputDevices(context, activeDeviceId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = PulseShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
        dragHandle = { PulseSheetDragHandle() },
        modifier = Modifier.testTag("audio_output_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.ScreenHorizontal)
                .padding(bottom = PulseSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Xs, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SpeakerGroup,
                    contentDescription = null,
                    tint = effectiveAccent,
                    modifier = Modifier.size(PulseIconSize.Standard)
                )
                Column {
                    Text(
                        text = stringResource(R.string.audio_output_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.audio_output_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Xs))

            devices.forEach { device ->
                AudioOutputDeviceRow(
                    device = device,
                    accentColor = effectiveAccent,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectDevice(device.id)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("audio_output_device_${device.id ?: "default"}")
                )
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Md))

            FilledTonalButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surface,
                    contentColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PulseIconSize.TouchTarget)
                    .testTag("audio_output_bluetooth_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(PulseIconSize.Compact)
                )
                Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                Text(
                    text = stringResource(R.string.audio_output_bluetooth_settings),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun AudioOutputDeviceRow(
    device: AudioOutputDevice,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val icon = when (device.category) {
        AudioOutputCategory.BLUETOOTH -> Icons.Rounded.BluetoothAudio
        AudioOutputCategory.WIRED -> Icons.Rounded.Headphones
        AudioOutputCategory.SPEAKER -> Icons.Rounded.Speaker
        AudioOutputCategory.DEFAULT -> Icons.Rounded.SpeakerGroup
    }

    val subtitle = when (device.category) {
        AudioOutputCategory.DEFAULT -> stringResource(R.string.audio_output_system_default)
        AudioOutputCategory.SPEAKER -> stringResource(R.string.audio_output_phone_speaker)
        AudioOutputCategory.WIRED -> stringResource(R.string.audio_output_wired)
        AudioOutputCategory.BLUETOOTH -> stringResource(R.string.audio_output_bluetooth)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(PulseShapes.Medium)
            .background(if (device.isSelected) accentColor.copy(alpha = 0.12f) else Color.Transparent)
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (device.isSelected) accentColor else colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Small)
            )
            Spacer(modifier = Modifier.width(PulseSpacing.Lg))
            Column {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (device.isSelected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (device.isSelected) accentColor else colors.textPrimary
                )
                if (!device.name.equals(subtitle, ignoreCase = true)) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (device.isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(PulseIconSize.Small)
            )
        }
    }
}

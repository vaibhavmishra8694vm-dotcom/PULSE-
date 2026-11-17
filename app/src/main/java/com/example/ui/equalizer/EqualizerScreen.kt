package com.example.ui.equalizer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppSettings
import com.example.domain.model.DEFAULT_EQUALIZER_BANDS
import com.example.domain.model.EqualizerPresetOption
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPillChip
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmTealAccent
import com.example.ui.theme.VgmVioletSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPresetOption) -> Unit,
    onSetBandLevel: (Int, Int) -> Unit,
    onSetBassBoost: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("equalizer_screen")
    ) {
        AmbientGlassBackground(
            dynamicGlowColor = VgmTealAccent,
            secondaryGlowColor = VgmVioletSecondary
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    onClick = onBack,
                    size = 42.dp,
                    modifier = Modifier.testTag("equalizer_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.equalizer_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (settings.equalizerEnabled) {
                            stringResource(R.string.equalizer_master_on)
                        } else {
                            stringResource(R.string.equalizer_master_off)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.equalizerEnabled) VgmTealAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Master DSP Toggle Card
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = VgmGlassElevated,
                    containerAlpha = 0.70f,
                    tintColor = if (settings.equalizerEnabled) VgmTealAccent else null,
                    accentBorderColor = if (settings.equalizerEnabled) VgmTealAccent else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = if (settings.equalizerEnabled) VgmTealAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.equalizer_master_label),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Applies real-time Android Equalizer & BassBoost to playback",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = settings.equalizerEnabled,
                            onCheckedChange = onSetEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF070A11),
                                checkedTrackColor = VgmTealAccent
                            ),
                            modifier = Modifier.testTag("equalizer_master_switch")
                        )
                    }
                }

                // Sound Presets Pills
                Text(
                    text = stringResource(R.string.equalizer_presets_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EqualizerPresetOption.entries.forEach { preset ->
                        val selected = settings.equalizerPreset == preset
                        GlassPillChip(
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                        ) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) VgmTealAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // 5-Band Sliders Card
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    containerColor = VgmGlassBase,
                    containerAlpha = 0.64f,
                    accentBorderColor = if (settings.equalizerEnabled) VgmTealAccent.copy(alpha = 0.35f) else null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.equalizer_bands_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        DEFAULT_EQUALIZER_BANDS.forEachIndexed { idx, band ->
                            val currentMb = settings.equalizerBandsMb.getOrElse(idx) { 0 }
                            val dbValue = currentMb / 100f
                            val dbLabel = String.format(
                                Locale.US,
                                "%+.1f dB",
                                dbValue
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = band.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = dbLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (settings.equalizerEnabled) {
                                            VgmTealAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Slider(
                                    value = currentMb.toFloat(),
                                    onValueChange = { newVal ->
                                        onSetBandLevel(idx, newVal.roundToInt())
                                    },
                                    valueRange = -1500f..1500f,
                                    enabled = settings.equalizerEnabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VgmTealAccent,
                                        activeTrackColor = VgmTealAccent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("eq_band_slider_$idx")
                                )
                            }
                        }
                    }
                }

                // Bass Boost Card
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    containerColor = VgmGlassElevated,
                    containerAlpha = 0.64f,
                    tintColor = VgmVioletSecondary
                ) {
                    val bassPercent = (settings.bassBoostStrength / 10f).roundToInt()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = VgmVioletSecondary
                                )
                                Text(
                                    text = stringResource(R.string.equalizer_bass_boost_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "$bassPercent%",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (settings.equalizerEnabled) VgmVioletSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Slider(
                            value = settings.bassBoostStrength.toFloat(),
                            onValueChange = { onSetBassBoost(it.roundToInt()) },
                            valueRange = 0f..1000f,
                            enabled = settings.equalizerEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = VgmVioletSecondary,
                                activeTrackColor = VgmVioletSecondary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("eq_bass_boost_slider")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

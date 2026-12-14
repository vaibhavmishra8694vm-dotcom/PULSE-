package com.pulse.player.ui.equalizer

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.DEFAULT_EQUALIZER_BANDS
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.components.PulseFilterPill
import com.pulse.player.ui.settings.equalizerPresetLabel
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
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

    val colors = PulseTheme.colors
    val view = LocalView.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("equalizer_screen")
    ) {
        AmbientGlassBackground()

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
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("equalizer_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(PulseSpacing.Xs))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.equalizer_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (settings.equalizerEnabled) {
                            stringResource(R.string.equalizer_master_on)
                        } else {
                            stringResource(R.string.equalizer_master_off)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.equalizerEnabled) colors.accent else colors.textSecondary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = PulseSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)
            ) {
                // Master DSP Toggle Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.ScreenHorizontal)
                        .clip(PulseShapes.Medium)
                        .background(colors.surface)
                        .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = if (settings.equalizerEnabled) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(PulseIconSize.Small)
                    )
                    Spacer(modifier = Modifier.width(PulseSpacing.Lg))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.equalizer_master_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.equalizer_master_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(PulseSpacing.Md))
                    Switch(
                        checked = settings.equalizerEnabled,
                        onCheckedChange = { enabled ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSetEnabled(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceElevated,
                            uncheckedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.testTag("equalizer_master_switch")
                    )
                }

                // Sound Presets Strip
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.equalizer_presets_title),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(
                            start = PulseSpacing.ScreenHorizontal + PulseSpacing.Xs,
                            bottom = PulseSpacing.Sm
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = PulseSpacing.ScreenHorizontal),
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        EqualizerPresetOption.entries.forEach { preset ->
                            val selected = settings.equalizerPreset == preset
                            PulseFilterPill(
                                label = equalizerPresetLabel(preset),
                                selected = selected,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectPreset(preset)
                                },
                                modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                }

                // 5-Band Sliders Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.ScreenHorizontal)
                ) {
                    Text(
                        text = stringResource(R.string.equalizer_bands_title),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = PulseSpacing.Xs, bottom = PulseSpacing.Sm)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PulseShapes.Medium)
                            .background(colors.surface)
                            .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        DEFAULT_EQUALIZER_BANDS.forEachIndexed { idx, band ->
                            val currentMb = settings.equalizerBandsMb.getOrElse(idx) { 0 }
                            val dbValue = currentMb / 100f
                            val dbLabel = String.format(Locale.US, "%+.1f dB", dbValue)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = band.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (settings.equalizerEnabled) colors.textPrimary else colors.textTertiary
                                    )
                                    Text(
                                        text = dbLabel,
                                        style = PulseTextStyles.TabularBadge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (settings.equalizerEnabled) colors.accent else colors.textTertiary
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
                                        thumbColor = colors.accent,
                                        activeTrackColor = colors.accent,
                                        inactiveTrackColor = colors.textPrimary.copy(alpha = 0.14f)
                                    ),
                                    modifier = Modifier.testTag("eq_band_slider_$idx")
                                )
                            }
                        }
                    }
                }

                // Bass Boost Card
                val bassPercent = (settings.bassBoostStrength / 10f).roundToInt()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.ScreenHorizontal)
                        .clip(PulseShapes.Medium)
                        .background(colors.surface)
                        .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = if (settings.equalizerEnabled) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                            Text(
                                text = stringResource(R.string.equalizer_bass_boost_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "$bassPercent%",
                            style = PulseTextStyles.TabularBadge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (settings.equalizerEnabled) colors.accent else colors.textTertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(PulseSpacing.Xs))
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { onSetBassBoost(it.roundToInt()) },
                        valueRange = 0f..1000f,
                        enabled = settings.equalizerEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.textPrimary.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.testTag("eq_bass_boost_slider")
                    )
                }

                Spacer(modifier = Modifier.height(PulseSpacing.Xl))
            }
        }
    }
}

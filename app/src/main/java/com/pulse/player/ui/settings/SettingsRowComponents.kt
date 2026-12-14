package com.pulse.player.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
internal fun SettingsTopBar(
    isSearchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onBack: () -> Unit
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion

    AnimatedContent(
        targetState = isSearchActive,
        transitionSpec = {
            fadeIn(PulseMotion.standardTween(reduceMotion)) togetherWith
                fadeOut(PulseMotion.fastTween(reduceMotion))
        },
        label = "settings_topbar_anim"
    ) { searching ->
        if (searching) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCloseSearch,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("settings_search_close")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.search_close_desc),
                        tint = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(PulseSpacing.Xs))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    },
                    singleLine = true,
                    shape = PulseShapes.Pill,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.clear_search_desc),
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceElevated,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = PulseSpacing.Sm)
                        .testTag("settings_search_input")
                )
            }
        } else {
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
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary
                    )
                }

                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("settings_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.settings_search_desc),
                        tint = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickToggleTile(
    icon: ImageVector,
    title: String,
    statusText: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    val view = LocalView.current

    val bgColor by animateColorAsState(
        targetValue = if (isActive) {
            activeColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
        } else {
            colors.surface
        },
        animationSpec = PulseMotion.fastTween(reduceMotion),
        label = "quick_toggle_bg"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 82.dp)
            .clip(PulseShapes.Medium)
            .background(bgColor)
            .pulsePressClickable(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) activeColor else colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Small)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) activeColor else colors.textSecondary,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.Md))

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsGroupCardSection(
    group: SettingGroupSpec
) {
    val colors = PulseTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.ScreenHorizontal)
    ) {
        Text(
            text = group.title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary,
            modifier = Modifier.padding(start = PulseSpacing.Xs, bottom = PulseSpacing.Sm)
        )

        if (group.subGroups.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
            ) {
                group.subGroups.forEach { subGroup ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PulseShapes.Medium)
                            .background(colors.surface)
                            .padding(vertical = PulseSpacing.Xs)
                            .testTag("video_settings_card_${subGroup.title}")
                    ) {
                        Text(
                            text = subGroup.title,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(
                                start = PulseSpacing.Lg,
                                end = PulseSpacing.Lg,
                                top = PulseSpacing.Sm,
                                bottom = PulseSpacing.Xs
                            )
                        )
                        subGroup.rows.forEach { row ->
                            SettingRowItem(row = row)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PulseShapes.Medium)
                    .background(colors.surface)
                    .padding(vertical = PulseSpacing.Xs)
            ) {
                group.rows.forEach { row ->
                    SettingRowItem(row = row)
                }
            }
        }
    }
}

@Composable
internal fun SettingRowItem(
    row: SettingRowSpec
) {
    val colors = PulseTheme.colors
    val view = LocalView.current

    if (row.themeMode != null && row.onSelectThemeMode != null) {
        ThemeSelectorSettingRow(
            row = row,
            selectedMode = row.themeMode,
            onSelectMode = row.onSelectThemeMode
        )
    } else {
        val isSwitch = row.checked != null && row.onCheckedChange != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .pulseQuietRowClickable(
                    enabled = row.enabled,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        if (isSwitch) {
                            row.onCheckedChange?.invoke(!(row.checked ?: false))
                        } else {
                            row.onClick()
                        }
                    }
                )
                .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md)
                .testTag("setting_row_${row.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val effectiveIconTint = if (row.enabled) {
                row.iconTint
            } else {
                colors.textTertiary
            }
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = effectiveIconTint,
                modifier = Modifier.size(PulseIconSize.Small)
            )

            Spacer(modifier = Modifier.width(PulseSpacing.Lg))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (row.enabled) colors.textPrimary else colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.enabled) colors.textSecondary else colors.textTertiary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSwitch) {
                Spacer(modifier = Modifier.width(PulseSpacing.Md))
                Switch(
                    checked = row.checked == true,
                    enabled = row.enabled,
                    onCheckedChange = { checked ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        row.onCheckedChange?.invoke(checked)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surfaceElevated,
                        uncheckedBorderColor = Color.Transparent,
                        disabledCheckedTrackColor = colors.accent.copy(alpha = 0.35f),
                        disabledUncheckedTrackColor = colors.surfaceElevated.copy(alpha = 0.5f),
                        disabledUncheckedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("setting_switch_${row.id}")
                )
            }
        }
    }
}

@Composable
private fun ThemeSelectorSettingRow(
    row: SettingRowSpec,
    selectedMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md)
            .testTag("setting_row_${row.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = row.iconTint,
                modifier = Modifier.size(PulseIconSize.Small)
            )

            Spacer(modifier = Modifier.width(PulseSpacing.Lg))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = themeModeLabel(selectedMode),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.Md))

        val options = listOf(
            Triple(AppThemeMode.DARK, stringResource(R.string.settings_theme_black), Icons.Rounded.DarkMode),
            Triple(AppThemeMode.DARK_GRAY, stringResource(R.string.settings_theme_dark_gray), Icons.Rounded.Contrast),
            Triple(AppThemeMode.LIGHT, stringResource(R.string.settings_theme_light), Icons.Rounded.LightMode),
            Triple(AppThemeMode.SYSTEM, stringResource(R.string.settings_theme_system), Icons.Rounded.BrightnessMedium)
        )

        // Two clean rows of 2 pills guarantee >= 48 dp touch targets and zero text truncation at 1.3x font scale.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
        ) {
            options.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                ) {
                    pair.forEach { (mode, label, icon) ->
                        val isSelected = selectedMode == mode
                        val pillBg by animateColorAsState(
                            targetValue = if (isSelected) colors.accent else colors.surfaceElevated,
                            animationSpec = PulseMotion.fastTween(reduceMotion),
                            label = "theme_pill_bg_${mode.name}"
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (isSelected) colors.onAccent else colors.textSecondary,
                            animationSpec = PulseMotion.fastTween(reduceMotion),
                            label = "theme_pill_fg_${mode.name}"
                        )
                        val tagSuffix = mode.name.lowercase()

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                                .clip(PulseShapes.Small)
                                .background(pillBg)
                                .pulsePressClickable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onSelectMode(mode)
                                    }
                                )
                                .semantics {
                                    role = Role.RadioButton
                                    selected = isSelected
                                }
                                .padding(horizontal = PulseSpacing.Md, vertical = PulseSpacing.Sm)
                                .testTag("theme_option_$tagSuffix"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = pillFg,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

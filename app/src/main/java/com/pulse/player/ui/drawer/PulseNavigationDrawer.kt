package com.pulse.player.ui.drawer

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.BuildConfig
import com.pulse.player.R
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.ProfileAccentColor
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.settings.profileAccentLabel
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun PulseNavigationDrawerSheet(
    settings: AppSettings,
    onEditProfile: () -> Unit,
    onOpenListeningStats: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRescanAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val accentColor = Color(settings.profileAccent.colorValue)
    val avatarTextColor = if (accentColor.luminance() > 0.42f) Color(0xFF0A0A0A) else Color(0xFFFAFAFA)

    ModalDrawerSheet(
        modifier = modifier
            .width(300.dp)
            .fillMaxHeight()
            .testTag("pulse_navigation_drawer"),
        drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
        drawerContainerColor = colors.surface,
        drawerContentColor = colors.textPrimary,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = PulseSpacing.Lg),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                // Quiet header line: app identity + version
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 1
                    )
                }

                // Compact listener row (no heavy card)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = settings.avatarInitials,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = avatarTextColor
                        )
                    }

                    Spacer(modifier = Modifier.width(PulseSpacing.Md))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("drawer_profile_name")
                        )
                        Text(
                            text = stringResource(R.string.drawer_subtitle_offline),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onEditProfile,
                        modifier = Modifier
                            .size(PulseIconSize.TouchTarget)
                            .testTag("drawer_edit_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.drawer_edit_profile_desc),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Compact)
                        )
                    }
                }

                if (settings.privateSession) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Xs)
                            .clip(PulseShapes.Small)
                            .background(colors.surfaceElevated)
                            .padding(horizontal = PulseSpacing.Md, vertical = PulseSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.drawer_private_session_active),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(PulseSpacing.Lg))

                DrawerMenuItemRow(
                    icon = Icons.Rounded.Insights,
                    label = stringResource(R.string.drawer_item_listening_stats),
                    iconTint = colors.textSecondary,
                    onClick = onOpenListeningStats,
                    modifier = Modifier.testTag("drawer_item_stats")
                )

                DrawerMenuItemRow(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.drawer_item_recents),
                    iconTint = colors.textSecondary,
                    onClick = onOpenRecents,
                    modifier = Modifier.testTag("drawer_item_recents")
                )

                DrawerMenuItemRow(
                    icon = Icons.Rounded.Equalizer,
                    label = stringResource(R.string.drawer_item_equalizer),
                    badgeText = if (settings.equalizerEnabled) stringResource(R.string.settings_on) else null,
                    iconTint = if (settings.equalizerEnabled) colors.accent else colors.textSecondary,
                    onClick = onOpenEqualizer,
                    modifier = Modifier.testTag("drawer_item_equalizer")
                )

                DrawerMenuItemRow(
                    icon = Icons.Rounded.Refresh,
                    label = stringResource(R.string.drawer_item_rescan),
                    iconTint = colors.textSecondary,
                    onClick = onRescanAudio,
                    modifier = Modifier.testTag("drawer_item_rescan")
                )

                Spacer(modifier = Modifier.height(PulseSpacing.Lg))

                DrawerMenuItemRow(
                    icon = Icons.Rounded.Settings,
                    label = stringResource(R.string.drawer_item_settings),
                    iconTint = colors.textSecondary,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("drawer_item_settings")
                )
            }

            Text(
                text = stringResource(R.string.drawer_footer_offline),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Sm)
            )
        }
    }
}

@Composable
private fun DrawerMenuItemRow(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    val colors = PulseTheme.colors
    val view = LocalView.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = PulseSpacing.Sm, vertical = 2.dp)
            .clip(PulseShapes.Medium)
            .pulseQuietRowClickable {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .padding(horizontal = PulseSpacing.Md, vertical = PulseSpacing.Md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(PulseIconSize.Small)
        )
        Spacer(modifier = Modifier.width(PulseSpacing.Lg))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(PulseSpacing.Sm))
            Box(
                modifier = Modifier
                    .clip(PulseShapes.Pill)
                    .background(colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.14f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
            }
        }
    }
}

@Composable
fun ProfileEditDialog(
    currentName: String,
    currentAccentIndex: Int,
    onSave: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    var nameInput by remember(currentName) { mutableStateOf(currentName) }
    var selectedAccentIdx by remember(currentAccentIndex) { mutableIntStateOf(currentAccentIndex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.profile_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 32) nameInput = it },
                    label = { Text(stringResource(R.string.profile_name_label)) },
                    singleLine = true,
                    shape = PulseShapes.Medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Text(
                    text = stringResource(R.string.profile_accent_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
                ) {
                    ProfileAccentColor.entries.forEachIndexed { index, accent ->
                        val color = Color(accent.colorValue)
                        val isSelected = index == selectedAccentIdx
                        val checkTint = if (color.luminance() > 0.42f) Color(0xFF0A0A0A) else Color(0xFFFAFAFA)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            BorderStroke(2.dp, colors.textPrimary),
                                            CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .pulsePressClickable { selectedAccentIdx = index }
                                .testTag("profile_accent_$index"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = profileAccentLabel(accent),
                                    tint = checkTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(nameInput, selectedAccentIdx)
                    onDismiss()
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text(
                    text = stringResource(R.string.save_button),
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

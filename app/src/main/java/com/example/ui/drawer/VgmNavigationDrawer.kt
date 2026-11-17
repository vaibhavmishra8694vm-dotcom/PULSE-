package com.example.ui.drawer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppSettings
import com.example.domain.model.ProfileAccentColor
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmGlassSpecularTop
import com.example.ui.theme.VgmTealAccent
import com.example.ui.theme.VgmVioletSecondary

@Composable
fun VgmNavigationDrawerSheet(
    settings: AppSettings,
    onEditProfile: () -> Unit,
    onOpenListeningStats: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRescanAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = Color(settings.profileAccent.colorValue)

    ModalDrawerSheet(
        modifier = modifier
            .width(316.dp)
            .fillMaxHeight()
            .testTag("vgm_navigation_drawer"),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = VgmGlassBase.copy(alpha = 0.96f),
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            VgmGlassBase.copy(alpha = 0.96f),
                            VgmVioletSecondary.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            VgmGlassSpecularTop,
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Drawer Header with customizable local profile & accent avatar
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        containerColor = VgmGlassElevated,
                        containerAlpha = 0.72f,
                        tintColor = accentColor,
                        accentBorderColor = accentColor.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                accentColor.copy(alpha = 0.92f),
                                                VgmVioletSecondary.copy(alpha = 0.80f)
                                            )
                                        )
                                    )
                                    .border(1.5.dp, Color.White.copy(alpha = 0.42f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = settings.avatarInitials,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color(0xFF070A11)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("drawer_profile_name")
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.drawer_subtitle_offline),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            GlassIconButton(
                                onClick = onEditProfile,
                                size = 38.dp,
                                modifier = Modifier.testTag("drawer_edit_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.drawer_edit_profile_desc),
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (settings.privateSession) {
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = VgmVioletSecondary.copy(alpha = 0.16f),
                            containerAlpha = 0.85f,
                            accentBorderColor = VgmVioletSecondary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = VgmVioletSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Private Session Active",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DrawerMenuItemCard(
                            icon = Icons.Rounded.Insights,
                            label = stringResource(R.string.drawer_item_listening_stats),
                            badgeText = stringResource(R.string.drawer_badge_new),
                            accentColor = VgmTealAccent,
                            onClick = onOpenListeningStats,
                            modifier = Modifier.testTag("drawer_item_stats")
                        )

                        DrawerMenuItemCard(
                            icon = Icons.Rounded.History,
                            label = stringResource(R.string.drawer_item_recents),
                            accentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onOpenRecents,
                            modifier = Modifier.testTag("drawer_item_recents")
                        )

                        DrawerMenuItemCard(
                            icon = Icons.Rounded.Equalizer,
                            label = stringResource(R.string.drawer_item_equalizer),
                            badgeText = if (settings.equalizerEnabled) "On" else null,
                            accentColor = if (settings.equalizerEnabled) VgmTealAccent else MaterialTheme.colorScheme.onSurface,
                            onClick = onOpenEqualizer,
                            modifier = Modifier.testTag("drawer_item_equalizer")
                        )

                        DrawerMenuItemCard(
                            icon = Icons.Rounded.Refresh,
                            label = stringResource(R.string.drawer_item_rescan),
                            accentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onRescanAudio,
                            modifier = Modifier.testTag("drawer_item_rescan")
                        )

                        DrawerMenuItemCard(
                            icon = Icons.Rounded.Settings,
                            label = stringResource(R.string.drawer_item_settings),
                            accentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("drawer_item_settings")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    containerColor = VgmGlassElevated,
                    containerAlpha = 0.56f
                ) {
                    Text(
                        text = stringResource(R.string.drawer_footer_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerMenuItemCard(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        containerColor = VgmGlassElevated,
        containerAlpha = 0.54f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.CenterStart)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(VgmTealAccent.copy(alpha = 0.18f))
                        .border(1.dp, VgmTealAccent.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = VgmTealAccent
                    )
                }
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
    var nameInput by remember(currentName) { mutableStateOf(currentName) }
    var selectedAccentIdx by remember(currentAccentIndex) { mutableIntStateOf(currentAccentIndex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = VgmGlassElevated,
        title = {
            Text(
                text = stringResource(R.string.profile_dialog_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 32) nameInput = it },
                    label = { Text(stringResource(R.string.profile_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Text(
                    text = stringResource(R.string.profile_accent_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileAccentColor.entries.forEachIndexed { index, accent ->
                        val color = Color(accent.colorValue)
                        val isSelected = index == selectedAccentIdx
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    border = if (isSelected) {
                                        BorderStroke(2.5.dp, Color.White)
                                    } else {
                                        BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                                    },
                                    shape = CircleShape
                                )
                                .clickable { selectedAccentIdx = index }
                                .testTag("profile_accent_$index"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = accent.displayName,
                                    tint = Color(0xFF070A11),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(nameInput, selectedAccentIdx)
                    onDismiss()
                },
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text(
                    text = stringResource(R.string.save_button),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

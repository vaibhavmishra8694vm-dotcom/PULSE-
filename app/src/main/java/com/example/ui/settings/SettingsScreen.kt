package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppSettings
import com.example.domain.model.BlurIntensity
import com.example.domain.model.DeviceFolder
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmError
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmGlassPillSurface
import com.example.ui.theme.VgmTealAccent
import com.example.ui.theme.VgmVioletSecondary

private data class SettingRowSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconTint: Color,
    val checked: Boolean? = null,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val onClick: () -> Unit = {}
)

private data class SettingGroupSpec(
    val title: String,
    val rows: List<SettingRowSpec>
)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    deviceFolders: List<DeviceFolder>,
    isLoadingFolders: Boolean,
    onBack: () -> Unit,
    onOpenProfileEditor: () -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit,
    onSetAutoplaySimilarTracks: (Boolean) -> Unit,
    onSetAudioFocusAndHeadset: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetMinTrackDurationSeconds: (Int) -> Unit,
    onLoadDeviceFolders: () -> Unit,
    onToggleExcludedFolder: (String) -> Unit,
    onClearCacheAndRescan: () -> Unit,
    onSetBlurIntensity: (BlurIntensity) -> Unit,
    onSetDynamicAlbumArtColors: (Boolean) -> Unit,
    onSetKeepScreenOnNowPlaying: (Boolean) -> Unit,
    onSetPrivateSession: (Boolean) -> Unit,
    onClearListeningHistoryAndStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var showCrossfadeDialog by rememberSaveable { mutableStateOf(false) }
    var showSpeedDialog by rememberSaveable { mutableStateOf(false) }
    var showMinDurationDialog by rememberSaveable { mutableStateOf(false) }
    var showExcludedFoldersDialog by rememberSaveable { mutableStateOf(false) }
    var showBlurIntensityDialog by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var showLicensesDialog by rememberSaveable { mutableStateOf(false) }

    val profileAccent = Color(settings.profileAccent.colorValue)

    val allGroups = listOf(
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_profile),
            rows = listOf(
                SettingRowSpec(
                    id = "listener_profile",
                    title = "Listener Profile",
                    subtitle = "${settings.displayName} • ${settings.profileAccent.displayName}",
                    icon = Icons.Rounded.Person,
                    iconTint = profileAccent,
                    onClick = onOpenProfileEditor
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_playback),
            rows = listOf(
                SettingRowSpec(
                    id = "gapless_playback",
                    title = "Gapless Playback",
                    subtitle = "Transition seamlessly between consecutive tracks",
                    icon = Icons.Rounded.GraphicEq,
                    iconTint = VgmTealAccent,
                    checked = settings.gaplessPlayback,
                    onCheckedChange = onSetGaplessPlayback
                ),
                SettingRowSpec(
                    id = "crossfade",
                    title = "Crossfade",
                    subtitle = if (settings.crossfadeSeconds == 0) {
                        "Off • Tap to set 0s–12s transition fade"
                    } else {
                        "${settings.crossfadeSeconds}s smooth fade across track changes"
                    },
                    icon = Icons.Rounded.Waves,
                    iconTint = VgmTealAccent,
                    onClick = { showCrossfadeDialog = true }
                ),
                SettingRowSpec(
                    id = "autoplay_similar",
                    title = "Autoplay Similar Tracks",
                    subtitle = "Continue playing similar local songs when queue ends",
                    icon = Icons.Rounded.QueueMusic,
                    iconTint = VgmVioletSecondary,
                    checked = settings.autoplaySimilarTracks,
                    onCheckedChange = onSetAutoplaySimilarTracks
                ),
                SettingRowSpec(
                    id = "audio_focus_headset",
                    title = "Audio Focus & Headset Controls",
                    subtitle = "Pause on headphone disconnect and yield for calls",
                    icon = Icons.Rounded.Headphones,
                    iconTint = VgmTealAccent,
                    checked = settings.audioFocusAndHeadset,
                    onCheckedChange = onSetAudioFocusAndHeadset
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_audio),
            rows = listOf(
                SettingRowSpec(
                    id = "equalizer_dsp",
                    title = "In-App Equalizer & Bass Boost",
                    subtitle = if (settings.equalizerEnabled) {
                        "Active • ${settings.equalizerPreset.displayName}"
                    } else {
                        "Off • 5-band EQ & Bass Boost"
                    },
                    icon = Icons.Rounded.Equalizer,
                    iconTint = VgmTealAccent,
                    onClick = onOpenEqualizer
                ),
                SettingRowSpec(
                    id = "playback_speed",
                    title = "Playback Speed",
                    subtitle = formatSpeedLabel(settings.playbackSpeed),
                    icon = Icons.Rounded.Speed,
                    iconTint = VgmVioletSecondary,
                    onClick = { showSpeedDialog = true }
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_library),
            rows = listOf(
                SettingRowSpec(
                    id = "min_track_duration",
                    title = "Minimum Track Duration Filter",
                    subtitle = "Ignore clips shorter than ${settings.minTrackDurationSeconds} seconds",
                    icon = Icons.Rounded.Timer,
                    iconTint = VgmTealAccent,
                    onClick = { showMinDurationDialog = true }
                ),
                SettingRowSpec(
                    id = "excluded_folders",
                    title = "Excluded Folders (Blacklist)",
                    subtitle = if (settings.excludedFolders.isEmpty()) {
                        "No folders hidden • Tap to exclude call recordings or voice notes"
                    } else {
                        "${settings.excludedFolders.size} folder(s) hidden from library"
                    },
                    icon = Icons.Rounded.FolderOff,
                    iconTint = VgmVioletSecondary,
                    onClick = {
                        onLoadDeviceFolders()
                        showExcludedFoldersDialog = true
                    }
                ),
                SettingRowSpec(
                    id = "clear_cache_rescan",
                    title = "Clear Library Cache & Rescan",
                    subtitle = "Rebuild Room index fresh from device MediaStore",
                    icon = Icons.Rounded.Refresh,
                    iconTint = VgmTealAccent,
                    onClick = onClearCacheAndRescan
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_appearance),
            rows = listOf(
                SettingRowSpec(
                    id = "blur_intensity",
                    title = "Glassmorphism Blur Intensity",
                    subtitle = "${settings.blurIntensity.displayName} • Adjust frosted glass depth",
                    icon = Icons.Rounded.BlurOn,
                    iconTint = VgmTealAccent,
                    onClick = { showBlurIntensityDialog = true }
                ),
                SettingRowSpec(
                    id = "dynamic_album_colors",
                    title = "Dynamic Album Art Colors",
                    subtitle = "Adapt Now Playing backdrop glow to current artwork",
                    icon = Icons.Rounded.Palette,
                    iconTint = VgmVioletSecondary,
                    checked = settings.dynamicAlbumArtColors,
                    onCheckedChange = onSetDynamicAlbumArtColors
                ),
                SettingRowSpec(
                    id = "keep_screen_on",
                    title = "Keep Screen On in Now Playing",
                    subtitle = "Prevent display sleep while viewing Now Playing",
                    icon = Icons.Rounded.ScreenLockPortrait,
                    iconTint = VgmTealAccent,
                    checked = settings.keepScreenOnNowPlaying,
                    onCheckedChange = onSetKeepScreenOnNowPlaying
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_privacy),
            rows = listOf(
                SettingRowSpec(
                    id = "private_session",
                    title = "Private Session",
                    subtitle = "Pause recording tracks to Recents and Listening Stats",
                    icon = Icons.Rounded.Lock,
                    iconTint = VgmVioletSecondary,
                    checked = settings.privateSession,
                    onCheckedChange = onSetPrivateSession
                ),
                SettingRowSpec(
                    id = "clear_history_stats",
                    title = "Clear Listening History & Stats",
                    subtitle = "Erase all local recent plays and play count analytics",
                    icon = Icons.Rounded.DeleteSweep,
                    iconTint = VgmError,
                    onClick = { showClearHistoryDialog = true }
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_about),
            rows = listOf(
                SettingRowSpec(
                    id = "app_version",
                    title = "App Version",
                    subtitle = "VGM Player v1.0 • 100% Offline Local Engine",
                    icon = Icons.Rounded.Info,
                    iconTint = VgmTealAccent
                ),
                SettingRowSpec(
                    id = "supported_formats",
                    title = "Supported Formats",
                    subtitle = "MP3, FLAC, OGG, WAV, M4A, OPUS",
                    icon = Icons.Rounded.LibraryMusic,
                    iconTint = VgmVioletSecondary
                ),
                SettingRowSpec(
                    id = "open_source_licenses",
                    title = "Open Source Licenses",
                    subtitle = "View third-party Android & Compose libraries",
                    icon = Icons.Rounded.Description,
                    iconTint = VgmTealAccent,
                    onClick = { showLicensesDialog = true }
                )
            )
        )
    )

    val trimmedQuery = searchQuery.trim()
    val filteredGroups = remember(allGroups, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            allGroups
        } else {
            allGroups.mapNotNull { group ->
                val matchingRows = group.rows.filter { row ->
                    row.title.contains(trimmedQuery, ignoreCase = true) ||
                        row.subtitle.contains(trimmedQuery, ignoreCase = true) ||
                        group.title.contains(trimmedQuery, ignoreCase = true)
                }
                if (matchingRows.isEmpty()) null else group.copy(rows = matchingRows)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen")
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
            // Top Bar: Back Arrow, Centered Title, Search Filter Toggle
            AnimatedContent(
                targetState = isSearchActive,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "settings_topbar_anim"
            ) { searching ->
                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            onClick = {
                                isSearchActive = false
                                searchQuery = ""
                            },
                            size = 42.dp,
                            modifier = Modifier.testTag("settings_search_close")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.search_close_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.settings_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            singleLine = true,
                            shape = CircleShape,
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.clear_search_desc)
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = VgmGlassPillSurface.copy(alpha = 0.72f),
                                unfocusedContainerColor = VgmGlassPillSurface.copy(alpha = 0.56f),
                                focusedBorderColor = VgmTealAccent,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_search_input")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            onClick = onBack,
                            size = 42.dp,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_button_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )

                        GlassIconButton(
                            onClick = { isSearchActive = true },
                            size = 42.dp,
                            modifier = Modifier.testTag("settings_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.settings_search_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top 2 Quick-Toggle Glass Cards (shown when not filtering out everything)
                if (trimmedQuery.isEmpty()) {
                    item(key = "quick_toggle_cards") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val crossfadeActive = settings.crossfadeSeconds > 0 || settings.gaplessPlayback
                            val crossfadeStatus = when {
                                settings.crossfadeSeconds > 0 -> stringResource(
                                    R.string.settings_crossfade_badge,
                                    settings.crossfadeSeconds
                                )
                                settings.gaplessPlayback -> stringResource(R.string.settings_gapless_badge)
                                else -> stringResource(R.string.settings_off)
                            }
                            QuickToggleGlassCard(
                                icon = Icons.Rounded.Waves,
                                title = stringResource(R.string.settings_quick_crossfade),
                                statusText = crossfadeStatus,
                                isActive = crossfadeActive,
                                activeColor = VgmTealAccent,
                                onClick = { showCrossfadeDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_card_crossfade")
                            )

                            QuickToggleGlassCard(
                                icon = Icons.Rounded.Lock,
                                title = stringResource(R.string.settings_quick_private),
                                statusText = if (settings.privateSession) {
                                    stringResource(R.string.settings_on)
                                } else {
                                    stringResource(R.string.settings_off)
                                },
                                isActive = settings.privateSession,
                                activeColor = VgmVioletSecondary,
                                onClick = { onSetPrivateSession(!settings.privateSession) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_card_private_session")
                            )
                        }
                    }
                }

                if (filteredGroups.isEmpty()) {
                    item(key = "settings_no_matches") {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            containerColor = VgmGlassElevated,
                            containerAlpha = 0.62f
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = VgmTealAccent,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.settings_no_matches),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    filteredGroups.forEach { group ->
                        item(key = "group_${group.title}") {
                            SettingsGroupCard(group = group)
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showCrossfadeDialog) {
        CrossfadeSliderDialog(
            currentSeconds = settings.crossfadeSeconds,
            onConfirm = onSetCrossfadeSeconds,
            onDismiss = { showCrossfadeDialog = false }
        )
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = settings.playbackSpeed,
            onSelectSpeed = onSetPlaybackSpeed,
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (showMinDurationDialog) {
        MinDurationFilterDialog(
            currentSeconds = settings.minTrackDurationSeconds,
            onSelectSeconds = onSetMinTrackDurationSeconds,
            onDismiss = { showMinDurationDialog = false }
        )
    }

    if (showExcludedFoldersDialog) {
        ExcludedFoldersDialog(
            folders = deviceFolders,
            isLoading = isLoadingFolders,
            onToggleFolder = onToggleExcludedFolder,
            onDismiss = { showExcludedFoldersDialog = false }
        )
    }

    if (showBlurIntensityDialog) {
        BlurIntensityDialog(
            currentIntensity = settings.blurIntensity,
            onSelectIntensity = onSetBlurIntensity,
            onDismiss = { showBlurIntensityDialog = false }
        )
    }

    if (showClearHistoryDialog) {
        ClearHistoryConfirmationDialog(
            onConfirm = onClearListeningHistoryAndStats,
            onDismiss = { showClearHistoryDialog = false }
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(
            onDismiss = { showLicensesDialog = false }
        )
    }
}

@Composable
private fun QuickToggleGlassCard(
    icon: ImageVector,
    title: String,
    statusText: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .defaultMinSize(minHeight = 104.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        containerColor = VgmGlassElevated,
        containerAlpha = if (isActive) 0.72f else 0.56f,
        tintColor = if (isActive) activeColor else null,
        accentBorderColor = if (isActive) activeColor else null,
        shadowElevation = if (isActive) 10.dp else 4.dp,
        enableBackdropBlur = true,
        blurRadiusDp = 16f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) activeColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isActive) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isActive) activeColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isActive) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsGroupCard(
    group: SettingGroupSpec
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = group.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            containerColor = VgmGlassBase,
            containerAlpha = 0.64f,
            enableBackdropBlur = true,
            blurRadiusDp = 16f
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                group.rows.forEachIndexed { index, row ->
                    val isSwitch = row.checked != null && row.onCheckedChange != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 62.dp)
                            .clickable(
                                onClick = {
                                    if (isSwitch) {
                                        row.onCheckedChange?.invoke(!(row.checked ?: false))
                                    } else {
                                        row.onClick()
                                    }
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("setting_row_${row.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(row.iconTint.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = row.icon,
                                contentDescription = null,
                                tint = row.iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = row.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isSwitch) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = row.checked == true,
                                onCheckedChange = row.onCheckedChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF070A11),
                                    checkedTrackColor = row.iconTint
                                ),
                                modifier = Modifier.testTag("setting_switch_${row.id}")
                            )
                        }
                    }

                    if (index < group.rows.lastIndex) {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.07f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

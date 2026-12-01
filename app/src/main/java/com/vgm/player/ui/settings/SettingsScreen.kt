package com.vgm.player.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.DeviceFolder
import com.vgm.player.domain.model.HiddenFolderItem
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.ui.components.AmbientGlassBackground
import com.vgm.player.ui.videos.player.engine.VideoEnginePreference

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
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicSystemColors: (Boolean) -> Unit,
    onSetDynamicAlbumArtColors: (Boolean) -> Unit,
    onSetKeepScreenOnNowPlaying: (Boolean) -> Unit,
    onSetPrivateSession: (Boolean) -> Unit,
    onClearListeningHistoryAndStats: () -> Unit,
    videoPreferences: VideoPreferences = VideoPreferences(),
    hiddenVideoFolders: List<HiddenFolderItem> = emptyList(),
    isVideoTrashSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
    onSetVideoAutoPlayNext: (Boolean) -> Unit = {},
    onToggleVideoDecoderMode: () -> Unit = {},
    onSetVideoAspectRatioMode: (VideoAspectRatioMode) -> Unit = {},
    onSetVideoOrientationMode: (VideoOrientationMode) -> Unit = {},
    onSetVideoRememberBrightness: (Boolean) -> Unit = {},
    onSetVideoRememberPlaybackPosition: (Boolean) -> Unit = {},
    onClearAllVideoResumePositions: () -> Unit = {},
    onSetVideoDoubleTapSeekSeconds: (Int) -> Unit = {},
    onSetVideoLongPressSpeed: (Float) -> Unit = {},
    onSetVideoLongPressRampUp: (Boolean) -> Unit = {},
    onSetVideoSubtitleStyle: (SubtitleStyleSettings) -> Unit = {},
    onSetVideoBackgroundPlayEnabled: (Boolean) -> Unit = {},
    onSetVideoEnginePreference: (VideoEnginePreference) -> Unit = {},
    onSetVideoDeleteDirectlySkipTrash: (Boolean) -> Unit = {},
    onSetVideoShowNewBadgeOnFolders: (Boolean) -> Unit = {},
    onSetVideoAllowInsecureHttpStreams: (Boolean) -> Unit = {},
    onUnhideVideoFolder: (HiddenFolderItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var showCrossfadeDialog by rememberSaveable { mutableStateOf(false) }
    var showSpeedDialog by rememberSaveable { mutableStateOf(false) }
    var showMinDurationDialog by rememberSaveable { mutableStateOf(false) }
    var showExcludedFoldersDialog by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var showLicensesDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoAspectDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoOrientationDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoDoubleTapDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoLongPressSpeedDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoSubtitleDefaultsDialog by rememberSaveable { mutableStateOf(false) }
    var showVideoEngineDialog by rememberSaveable { mutableStateOf(false) }
    var showClearVideoResumeDialog by rememberSaveable { mutableStateOf(false) }
    var showHiddenVideoFoldersDialog by rememberSaveable { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val neutralIconColor = MaterialTheme.colorScheme.onSurface
    val errorColor = MaterialTheme.colorScheme.error
    val profileAccent = Color(settings.profileAccent.colorValue)

    val videoGroup = buildVideoSettingsGroup(
        videoPreferences = videoPreferences,
        hiddenVideoFolders = hiddenVideoFolders,
        isVideoTrashSupported = isVideoTrashSupported,
        primaryColor = primaryColor,
        neutralIconColor = neutralIconColor,
        errorColor = errorColor,
        onShowVideoEngineDialog = { showVideoEngineDialog = true },
        onToggleVideoDecoderMode = onToggleVideoDecoderMode,
        onSetVideoAutoPlayNext = onSetVideoAutoPlayNext,
        onSetVideoRememberPlaybackPosition = onSetVideoRememberPlaybackPosition,
        onSetVideoAllowInsecureHttpStreams = onSetVideoAllowInsecureHttpStreams,
        onShowClearVideoResumeDialog = { showClearVideoResumeDialog = true },
        onShowVideoAspectDialog = { showVideoAspectDialog = true },
        onShowVideoOrientationDialog = { showVideoOrientationDialog = true },
        onShowVideoLongPressSpeedDialog = { showVideoLongPressSpeedDialog = true },
        onSetVideoLongPressRampUp = onSetVideoLongPressRampUp,
        onShowVideoDoubleTapDialog = { showVideoDoubleTapDialog = true },
        onSetVideoRememberBrightness = onSetVideoRememberBrightness,
        onShowVideoSubtitleDefaultsDialog = { showVideoSubtitleDefaultsDialog = true },
        onSetVideoBackgroundPlayEnabled = onSetVideoBackgroundPlayEnabled,
        onSetVideoDeleteDirectlySkipTrash = onSetVideoDeleteDirectlySkipTrash,
        onSetVideoShowNewBadgeOnFolders = onSetVideoShowNewBadgeOnFolders,
        onShowHiddenVideoFoldersDialog = { showHiddenVideoFoldersDialog = true }
    )

    val allGroups = buildAllSettingsGroups(
        settings = settings,
        videoGroup = videoGroup,
        primaryColor = primaryColor,
        neutralIconColor = neutralIconColor,
        errorColor = errorColor,
        profileAccent = profileAccent,
        onOpenProfileEditor = onOpenProfileEditor,
        onSetGaplessPlayback = onSetGaplessPlayback,
        onShowCrossfadeDialog = { showCrossfadeDialog = true },
        onSetAutoplaySimilarTracks = onSetAutoplaySimilarTracks,
        onSetAudioFocusAndHeadset = onSetAudioFocusAndHeadset,
        onOpenEqualizer = onOpenEqualizer,
        onShowSpeedDialog = { showSpeedDialog = true },
        onShowMinDurationDialog = { showMinDurationDialog = true },
        onShowExcludedFoldersDialog = {
            onLoadDeviceFolders()
            showExcludedFoldersDialog = true
        },
        onClearCacheAndRescan = onClearCacheAndRescan,
        onSetThemeMode = onSetThemeMode,
        onSetDynamicSystemColors = onSetDynamicSystemColors,
        onSetDynamicAlbumArtColors = onSetDynamicAlbumArtColors,
        onSetKeepScreenOnNowPlaying = onSetKeepScreenOnNowPlaying,
        onSetPrivateSession = onSetPrivateSession,
        onShowClearHistoryDialog = { showClearHistoryDialog = true },
        onShowLicensesDialog = { showLicensesDialog = true }
    )

    val trimmedQuery = searchQuery.trim()
    val filteredGroups = remember(allGroups, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            allGroups
        } else {
            allGroups.mapNotNull { group ->
                if (group.subGroups.isNotEmpty()) {
                    val matchingSubGroups = group.subGroups.mapNotNull { sub ->
                        val matchingRows = sub.rows.filter { row ->
                            row.title.contains(trimmedQuery, ignoreCase = true) ||
                                row.subtitle.contains(trimmedQuery, ignoreCase = true) ||
                                sub.title.contains(trimmedQuery, ignoreCase = true) ||
                                group.title.contains(trimmedQuery, ignoreCase = true)
                        }
                        if (matchingRows.isEmpty()) null else sub.copy(rows = matchingRows)
                    }
                    if (matchingSubGroups.isEmpty()) null else group.copy(subGroups = matchingSubGroups)
                } else {
                    val matchingRows = group.rows.filter { row ->
                        row.title.contains(trimmedQuery, ignoreCase = true) ||
                            row.subtitle.contains(trimmedQuery, ignoreCase = true) ||
                            group.title.contains(trimmedQuery, ignoreCase = true)
                    }
                    if (matchingRows.isEmpty()) null else group.copy(rows = matchingRows)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        AmbientGlassBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            SettingsTopBar(
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onOpenSearch = { isSearchActive = true },
                onCloseSearch = {
                    isSearchActive = false
                    searchQuery = ""
                },
                onBack = onBack
            )

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (trimmedQuery.isEmpty()) {
                    item(key = "quick_toggle_cards", contentType = "quick_toggles") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                            QuickToggleTile(
                                icon = Icons.Rounded.Waves,
                                title = stringResource(R.string.settings_quick_crossfade),
                                statusText = crossfadeStatus,
                                isActive = crossfadeActive,
                                activeColor = primaryColor,
                                onClick = { showCrossfadeDialog = true },
                                modifier = Modifier.weight(1f).testTag("quick_card_crossfade")
                            )

                            QuickToggleTile(
                                icon = Icons.Rounded.Lock,
                                title = stringResource(R.string.settings_quick_private),
                                statusText = if (settings.privateSession) {
                                    stringResource(R.string.settings_on)
                                } else {
                                    stringResource(R.string.settings_off)
                                },
                                isActive = settings.privateSession,
                                activeColor = primaryColor,
                                onClick = { onSetPrivateSession(!settings.privateSession) },
                                modifier = Modifier.weight(1f).testTag("quick_card_private_session")
                            )
                        }
                    }
                }

                if (filteredGroups.isEmpty()) {
                    item(key = "settings_no_matches", contentType = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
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
                } else {
                    filteredGroups.forEachIndexed { groupIdx, group ->
                        item(key = "group_${group.title}", contentType = "settings_group") {
                            FlatSettingsSection(
                                group = group,
                                showTopDivider = groupIdx > 0 || trimmedQuery.isEmpty()
                            )
                        }
                    }
                }

                item(key = "settings_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(28.dp))
                }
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
    if (showClearHistoryDialog) {
        ClearHistoryConfirmationDialog(
            onConfirm = onClearListeningHistoryAndStats,
            onDismiss = { showClearHistoryDialog = false }
        )
    }
    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }
    if (showVideoAspectDialog) {
        VideoAspectRatioSettingsDialog(
            currentMode = videoPreferences.aspectRatioMode,
            onSelectMode = onSetVideoAspectRatioMode,
            onDismiss = { showVideoAspectDialog = false }
        )
    }
    if (showVideoOrientationDialog) {
        VideoOrientationSettingsDialog(
            currentMode = videoPreferences.orientationMode,
            onSelectMode = onSetVideoOrientationMode,
            onDismiss = { showVideoOrientationDialog = false }
        )
    }
    if (showVideoDoubleTapDialog) {
        VideoDoubleTapSeekDialog(
            currentSeconds = videoPreferences.doubleTapSeekSeconds,
            onConfirm = onSetVideoDoubleTapSeekSeconds,
            onDismiss = { showVideoDoubleTapDialog = false }
        )
    }
    if (showVideoLongPressSpeedDialog) {
        VideoLongPressSpeedDialog(
            currentSpeed = videoPreferences.longPressSpeed,
            onSelectSpeed = onSetVideoLongPressSpeed,
            onDismiss = { showVideoLongPressSpeedDialog = false }
        )
    }
    if (showVideoSubtitleDefaultsDialog) {
        VideoSubtitleDefaultsDialog(
            currentStyle = videoPreferences.subtitleStyle,
            onUpdateStyle = onSetVideoSubtitleStyle,
            onDismiss = { showVideoSubtitleDefaultsDialog = false }
        )
    }
    if (showVideoEngineDialog) {
        VideoPlaybackEngineDialog(
            currentPreference = videoPreferences.enginePreference,
            onSelectPreference = onSetVideoEnginePreference,
            onDismiss = { showVideoEngineDialog = false }
        )
    }
    if (showClearVideoResumeDialog) {
        ClearVideoResumePositionsDialog(
            onConfirm = onClearAllVideoResumePositions,
            onDismiss = { showClearVideoResumeDialog = false }
        )
    }
    if (showHiddenVideoFoldersDialog) {
        HiddenVideoFoldersDialog(
            hiddenFolders = hiddenVideoFolders,
            onUnhideFolder = onUnhideVideoFolder,
            onDismiss = { showHiddenVideoFoldersDialog = false }
        )
    }
}

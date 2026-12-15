package com.pulse.player.ui.settings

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.pulse.player.R
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.DeviceFolder
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.repository.SaveApiKeyResult
import com.pulse.player.security.LocalCrashReporter
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.components.PulseQuietEmptyState
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("UNUSED_PARAMETER")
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
    onResetAllSettings: () -> Unit = {},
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
    onlineProviderConfigs: Map<OnlineAudioSource, OnlineProviderConfigState> = defaultOnlineProviderConfigs(),
    isOnline: Boolean = false,
    onSaveOnlineApiKey: suspend (OnlineAudioSource, String) -> SaveApiKeyResult = { _, _ -> SaveApiKeyResult.Saved },
    onClearOnlineApiKey: suspend (OnlineAudioSource) -> Unit = {},
    onTestOnlineProviderConnection: suspend (OnlineAudioSource, String) -> OnlineConnectionTestResult = { source, _ ->
        OnlineConnectionTestResult.Failure("Connection test unavailable for ${source.displayName}")
    },
    modifier: Modifier = Modifier
) {
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showConnectApiScreen by rememberSaveable { mutableStateOf(false) }

    BackHandler {
        if (showConnectApiScreen) {
            showConnectApiScreen = false
        } else if (isSearchActive) {
            isSearchActive = false
            searchQuery = ""
        } else {
            onBack()
        }
    }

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
    var showCrashDetailsDialog by rememberSaveable { mutableStateOf(false) }
    var showResetSettingsDialog by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    var hasCrashNote by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        hasCrashNote = withContext(Dispatchers.IO) {
            LocalCrashReporter.hasCrashNote(context)
        }
    }

    val colors = PulseTheme.colors
    val primaryColor = colors.accent
    val neutralIconColor = colors.textSecondary
    val errorColor = colors.destructive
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
        onSetDynamicAlbumArtColors = onSetDynamicAlbumArtColors,
        onSetKeepScreenOnNowPlaying = onSetKeepScreenOnNowPlaying,
        onSetPrivateSession = onSetPrivateSession,
        onShowClearHistoryDialog = { showClearHistoryDialog = true },
        onShowResetSettingsDialog = { showResetSettingsDialog = true },
        onShowLicensesDialog = { showLicensesDialog = true },
        hasCrashNote = hasCrashNote,
        onShowCrashDetailsDialog = { showCrashDetailsDialog = true },
        onlineProviderConfigs = onlineProviderConfigs,
        onOpenConnectApi = { showConnectApiScreen = true }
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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = PulseSpacing.Sm,
                    bottom = PulseSpacing.Xxl
                ),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)
            ) {
                if (trimmedQuery.isEmpty()) {
                    item(key = "quick_toggle_cards", contentType = "quick_toggles") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PulseSpacing.ScreenHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_card_crossfade")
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_card_private_session")
                            )
                        }
                    }
                }

                if (filteredGroups.isEmpty()) {
                    item(key = "settings_no_matches", contentType = "empty") {
                        PulseQuietEmptyState(
                            icon = Icons.Rounded.SearchOff,
                            message = stringResource(R.string.settings_no_matches),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = PulseSpacing.Xl)
                        )
                    }
                } else {
                    filteredGroups.forEach { group ->
                        item(key = "group_${group.title}", contentType = "settings_group") {
                            SettingsGroupCardSection(group = group)
                        }
                    }
                }

                item(key = "settings_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(PulseSpacing.Md))
                }
            }
        }
        val reduceMotion = PulseTheme.reduceMotion
        AnimatedVisibility(
            visible = showConnectApiScreen,
            enter = slideInHorizontally(
                animationSpec = PulseMotion.standardTween(reduceMotion),
                initialOffsetX = { it / 3 }
            ) + fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
            exit = slideOutHorizontally(
                animationSpec = PulseMotion.fastTween(reduceMotion),
                targetOffsetX = { it / 3 }
            ) + fadeOut(animationSpec = PulseMotion.fastTween(reduceMotion))
        ) {
            ConnectApiScreen(
                providerConfigs = onlineProviderConfigs,
                isOnline = isOnline,
                onSaveApiKey = onSaveOnlineApiKey,
                onClearApiKey = onClearOnlineApiKey,
                onTestConnection = onTestOnlineProviderConnection,
                onBack = { showConnectApiScreen = false }
            )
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
    if (showCrashDetailsDialog) {
        CrashDetailsDialog(
            onCrashNoteCleared = { hasCrashNote = false },
            onDismiss = { showCrashDetailsDialog = false }
        )
    }
    if (showResetSettingsDialog) {
        ResetSettingsConfirmationDialog(
            onConfirm = onResetAllSettings,
            onDismiss = { showResetSettingsDialog = false }
        )
    }
}

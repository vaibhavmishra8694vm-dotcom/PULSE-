package com.vgm.player.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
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
import com.vgm.player.BuildConfig
import com.vgm.player.R
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.DeviceFolder
import com.vgm.player.domain.model.HiddenFolderItem
import com.vgm.player.domain.model.SubtitleBackgroundOption
import com.vgm.player.domain.model.SubtitleColorOption
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.ui.components.AmbientGlassBackground
import com.vgm.player.ui.videos.player.aspectRatioLabelRes
import com.vgm.player.ui.videos.player.engine.VideoEnginePreference
import com.vgm.player.ui.videos.player.orientationModeLabelRes
import kotlin.math.roundToInt

private data class SettingRowSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconTint: Color,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val themeMode: AppThemeMode? = null,
    val onSelectThemeMode: ((AppThemeMode) -> Unit)? = null,
    val onClick: () -> Unit = {}
)

private data class SettingSubGroupSpec(
    val title: String,
    val rows: List<SettingRowSpec>
)

private data class SettingGroupSpec(
    val title: String,
    val rows: List<SettingRowSpec> = emptyList(),
    val subGroups: List<SettingSubGroupSpec> = emptyList()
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
    val supportsDynamicSystemColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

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
                    iconTint = primaryColor,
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
                    iconTint = primaryColor,
                    onClick = { showCrossfadeDialog = true }
                ),
                SettingRowSpec(
                    id = "autoplay_similar",
                    title = "Autoplay Similar Tracks",
                    subtitle = "Continue playing similar local songs when queue ends",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    iconTint = neutralIconColor,
                    checked = settings.autoplaySimilarTracks,
                    onCheckedChange = onSetAutoplaySimilarTracks
                ),
                SettingRowSpec(
                    id = "audio_focus_headset",
                    title = "Audio Focus & Headset Controls",
                    subtitle = "Pause on headphone disconnect and yield for calls",
                    icon = Icons.Rounded.Headphones,
                    iconTint = primaryColor,
                    checked = settings.audioFocusAndHeadset,
                    onCheckedChange = onSetAudioFocusAndHeadset
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_video),
            subGroups = listOf(
                SettingSubGroupSpec(
                    title = stringResource(R.string.settings_video_group_playback),
                    rows = listOf(
                        SettingRowSpec(
                            id = "video_playback_engine",
                            title = stringResource(R.string.settings_video_engine_title),
                            subtitle = stringResource(
                                R.string.settings_video_engine_subtitle,
                                stringResource(
                                    when (videoPreferences.enginePreference) {
                                        VideoEnginePreference.AUTO -> R.string.settings_video_engine_auto
                                        VideoEnginePreference.EXO -> R.string.settings_video_engine_exo
                                        VideoEnginePreference.VLC -> R.string.settings_video_engine_vlc
                                    }
                                )
                            ),
                            icon = Icons.Rounded.Memory,
                            iconTint = primaryColor,
                            onClick = { showVideoEngineDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_decoder",
                            title = stringResource(R.string.settings_video_decoder_title),
                            subtitle = stringResource(
                                R.string.settings_video_decoder_subtitle,
                                stringResource(
                                    if (videoPreferences.decoderMode == VideoDecoderMode.HW) {
                                        R.string.video_player_decoder_hw_full
                                    } else {
                                        R.string.video_player_decoder_sw_full
                                    }
                                )
                            ),
                            icon = Icons.Rounded.Memory,
                            iconTint = primaryColor,
                            onClick = onToggleVideoDecoderMode
                        ),
                        SettingRowSpec(
                            id = "video_auto_play_next",
                            title = stringResource(R.string.settings_video_auto_play_next_title),
                            subtitle = stringResource(R.string.settings_video_auto_play_next_subtitle),
                            icon = Icons.Rounded.SkipNext,
                            iconTint = primaryColor,
                            checked = videoPreferences.autoPlayNext,
                            onCheckedChange = onSetVideoAutoPlayNext
                        ),
                        SettingRowSpec(
                            id = "video_remember_position",
                            title = stringResource(R.string.settings_video_remember_position_title),
                            subtitle = stringResource(R.string.settings_video_remember_position_subtitle),
                            icon = Icons.Rounded.History,
                            iconTint = primaryColor,
                            checked = videoPreferences.rememberPlaybackPosition,
                            onCheckedChange = onSetVideoRememberPlaybackPosition
                        ),
                        SettingRowSpec(
                            id = "video_allow_insecure_http",
                            title = stringResource(R.string.settings_video_allow_http_title),
                            subtitle = stringResource(R.string.settings_video_allow_http_subtitle),
                            icon = Icons.Rounded.LockOpen,
                            iconTint = if (videoPreferences.allowInsecureHttpStreams) {
                                errorColor
                            } else {
                                neutralIconColor
                            },
                            checked = videoPreferences.allowInsecureHttpStreams,
                            onCheckedChange = onSetVideoAllowInsecureHttpStreams
                        ),
                        SettingRowSpec(
                            id = "video_clear_resume",
                            title = stringResource(R.string.settings_video_clear_resume_title),
                            subtitle = stringResource(R.string.settings_video_clear_resume_subtitle),
                            icon = Icons.Rounded.RestartAlt,
                            iconTint = errorColor,
                            onClick = { showClearVideoResumeDialog = true }
                        )
                    )
                ),
                SettingSubGroupSpec(
                    title = stringResource(R.string.settings_video_group_controls),
                    rows = listOf(
                        SettingRowSpec(
                            id = "video_aspect_ratio",
                            title = stringResource(R.string.settings_video_aspect_title),
                            subtitle = stringResource(
                                R.string.settings_video_aspect_subtitle,
                                stringResource(aspectRatioLabelRes(videoPreferences.aspectRatioMode))
                            ),
                            icon = Icons.Rounded.AspectRatio,
                            iconTint = neutralIconColor,
                            onClick = { showVideoAspectDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_orientation_lock",
                            title = stringResource(R.string.settings_video_orientation_title),
                            subtitle = stringResource(
                                R.string.settings_video_orientation_subtitle,
                                stringResource(orientationModeLabelRes(videoPreferences.orientationMode))
                            ),
                            icon = Icons.Rounded.ScreenRotation,
                            iconTint = neutralIconColor,
                            onClick = { showVideoOrientationDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_long_press_speed",
                            title = stringResource(R.string.settings_video_long_press_speed_title),
                            subtitle = stringResource(
                                R.string.settings_video_long_press_speed_subtitle,
                                formatVideoSpeed(videoPreferences.longPressSpeed)
                            ),
                            icon = Icons.Rounded.Speed,
                            iconTint = primaryColor,
                            onClick = { showVideoLongPressSpeedDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_long_press_ramp",
                            title = stringResource(R.string.settings_video_long_press_ramp_title),
                            subtitle = stringResource(R.string.settings_video_long_press_ramp_subtitle),
                            icon = Icons.Rounded.FastForward,
                            iconTint = neutralIconColor,
                            checked = videoPreferences.longPressRampUp,
                            onCheckedChange = onSetVideoLongPressRampUp
                        ),
                        SettingRowSpec(
                            id = "video_double_tap_seek",
                            title = stringResource(R.string.settings_video_double_tap_title),
                            subtitle = stringResource(
                                R.string.settings_video_double_tap_subtitle,
                                videoPreferences.doubleTapSeekSeconds
                            ),
                            icon = Icons.Rounded.FastForward,
                            iconTint = primaryColor,
                            onClick = { showVideoDoubleTapDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_remember_brightness",
                            title = stringResource(R.string.settings_video_remember_brightness_title),
                            subtitle = stringResource(R.string.settings_video_remember_brightness_subtitle),
                            icon = Icons.Rounded.Brightness6,
                            iconTint = neutralIconColor,
                            checked = videoPreferences.rememberBrightness,
                            onCheckedChange = onSetVideoRememberBrightness
                        )
                    )
                ),
                SettingSubGroupSpec(
                    title = stringResource(R.string.settings_video_group_subtitles_audio),
                    rows = listOf(
                        SettingRowSpec(
                            id = "video_subtitle_defaults",
                            title = stringResource(R.string.settings_video_subtitle_defaults_title),
                            subtitle = stringResource(
                                R.string.settings_video_subtitle_defaults_subtitle,
                                videoPreferences.subtitleStyle.textSizeSp.roundToInt(),
                                stringResource(
                                    when (videoPreferences.subtitleStyle.textColor) {
                                        SubtitleColorOption.WHITE -> R.string.video_subtitles_color_white
                                        SubtitleColorOption.YELLOW -> R.string.video_subtitles_color_yellow
                                        SubtitleColorOption.GREEN -> R.string.video_subtitles_color_green
                                        SubtitleColorOption.CYAN -> R.string.video_subtitles_color_cyan
                                    }
                                ),
                                stringResource(
                                    when (videoPreferences.subtitleStyle.background) {
                                        SubtitleBackgroundOption.SEMI_TRANSPARENT -> R.string.video_subtitles_bg_semi
                                        SubtitleBackgroundOption.SOLID_BLACK -> R.string.video_subtitles_bg_solid
                                        SubtitleBackgroundOption.NONE -> R.string.video_subtitles_bg_none
                                    }
                                )
                            ),
                            icon = Icons.Rounded.ClosedCaption,
                            iconTint = neutralIconColor,
                            onClick = { showVideoSubtitleDefaultsDialog = true }
                        ),
                        SettingRowSpec(
                            id = "video_background_play",
                            title = stringResource(R.string.settings_video_background_play_title),
                            subtitle = stringResource(R.string.settings_video_background_play_subtitle),
                            icon = Icons.Rounded.Headphones,
                            iconTint = primaryColor,
                            checked = videoPreferences.backgroundPlayEnabled,
                            onCheckedChange = onSetVideoBackgroundPlayEnabled
                        )
                    )
                ),
                SettingSubGroupSpec(
                    title = stringResource(R.string.settings_video_group_library),
                    rows = listOf(
                        SettingRowSpec(
                            id = "video_delete_directly",
                            title = stringResource(R.string.settings_video_delete_directly_title),
                            subtitle = if (isVideoTrashSupported) {
                                stringResource(R.string.settings_video_delete_directly_subtitle)
                            } else {
                                stringResource(R.string.settings_video_delete_directly_legacy_subtitle)
                            },
                            icon = Icons.Rounded.DeleteForever,
                            iconTint = if (videoPreferences.deleteDirectlySkipTrash || !isVideoTrashSupported) {
                                errorColor
                            } else {
                                neutralIconColor
                            },
                            enabled = isVideoTrashSupported,
                            checked = !isVideoTrashSupported || videoPreferences.deleteDirectlySkipTrash,
                            onCheckedChange = onSetVideoDeleteDirectlySkipTrash
                        ),
                        SettingRowSpec(
                            id = "video_show_new_badge",
                            title = stringResource(R.string.settings_video_new_badge_title),
                            subtitle = stringResource(R.string.settings_video_new_badge_subtitle),
                            icon = Icons.Rounded.NewReleases,
                            iconTint = primaryColor,
                            checked = videoPreferences.showNewBadgeOnFolders,
                            onCheckedChange = onSetVideoShowNewBadgeOnFolders
                        ),
                        SettingRowSpec(
                            id = "video_hidden_folders",
                            title = stringResource(R.string.settings_video_hidden_folders_title),
                            subtitle = when (hiddenVideoFolders.size) {
                                0 -> stringResource(R.string.settings_video_hidden_folders_none)
                                1 -> stringResource(R.string.settings_video_hidden_folders_count_single)
                                else -> stringResource(
                                    R.string.settings_video_hidden_folders_count_plural,
                                    hiddenVideoFolders.size
                                )
                            },
                            icon = Icons.Rounded.FolderOff,
                            iconTint = neutralIconColor,
                            onClick = { showHiddenVideoFoldersDialog = true }
                        )
                    )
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
                    iconTint = primaryColor,
                    onClick = onOpenEqualizer
                ),
                SettingRowSpec(
                    id = "playback_speed",
                    title = "Playback Speed",
                    subtitle = formatSpeedLabel(settings.playbackSpeed),
                    icon = Icons.Rounded.Speed,
                    iconTint = neutralIconColor,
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
                    iconTint = primaryColor,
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
                    iconTint = neutralIconColor,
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
                    iconTint = primaryColor,
                    onClick = onClearCacheAndRescan
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_appearance),
            rows = listOf(
                SettingRowSpec(
                    id = "app_theme",
                    title = stringResource(R.string.settings_theme_title),
                    subtitle = "${settings.themeMode.displayName} • Light, Dark, or System",
                    icon = Icons.Rounded.BrightnessMedium,
                    iconTint = primaryColor,
                    themeMode = settings.themeMode,
                    onSelectThemeMode = onSetThemeMode
                ),
                SettingRowSpec(
                    id = "dynamic_system_colors",
                    title = stringResource(R.string.settings_dynamic_colors_title),
                    subtitle = if (supportsDynamicSystemColors) {
                        stringResource(R.string.settings_dynamic_colors_subtitle)
                    } else {
                        stringResource(R.string.settings_dynamic_colors_unsupported)
                    },
                    icon = Icons.Rounded.ColorLens,
                    iconTint = neutralIconColor,
                    enabled = supportsDynamicSystemColors,
                    checked = settings.dynamicSystemColors && supportsDynamicSystemColors,
                    onCheckedChange = onSetDynamicSystemColors
                ),
                SettingRowSpec(
                    id = "dynamic_album_colors",
                    title = "Dynamic Album Art Colors",
                    subtitle = "Adapt Now Playing backdrop tint to current artwork",
                    icon = Icons.Rounded.Palette,
                    iconTint = neutralIconColor,
                    checked = settings.dynamicAlbumArtColors,
                    onCheckedChange = onSetDynamicAlbumArtColors
                ),
                SettingRowSpec(
                    id = "keep_screen_on",
                    title = "Keep Screen On in Now Playing",
                    subtitle = "Prevent display sleep while viewing Now Playing",
                    icon = Icons.Rounded.ScreenLockPortrait,
                    iconTint = primaryColor,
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
                    iconTint = neutralIconColor,
                    checked = settings.privateSession,
                    onCheckedChange = onSetPrivateSession
                ),
                SettingRowSpec(
                    id = "clear_history_stats",
                    title = "Clear Listening History & Stats",
                    subtitle = "Erase all local recent plays and play count analytics",
                    icon = Icons.Rounded.DeleteSweep,
                    iconTint = errorColor,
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
                    subtitle = "VGM Player v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • 100% Offline Local Engine",
                    icon = Icons.Rounded.Info,
                    iconTint = primaryColor
                ),
                SettingRowSpec(
                    id = "supported_formats",
                    title = "Supported Formats",
                    subtitle = "Audio: MP3, FLAC, OGG, WAV, M4A, OPUS • Video: MP4, MKV, AVI, WMV, FLV, RMVB, MPEG, VOB, TS & more",
                    icon = Icons.Rounded.LibraryMusic,
                    iconTint = neutralIconColor
                ),
                SettingRowSpec(
                    id = "vlc_credit",
                    title = stringResource(R.string.settings_about_vlc_title),
                    subtitle = stringResource(R.string.settings_about_vlc_subtitle),
                    icon = Icons.Rounded.Memory,
                    iconTint = primaryColor,
                    onClick = { showLicensesDialog = true }
                ),
                SettingRowSpec(
                    id = "open_source_licenses",
                    title = "Open Source Licenses",
                    subtitle = "View third-party Android, Compose & libVLC libraries",
                    icon = Icons.Rounded.Description,
                    iconTint = primaryColor,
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
            // Flat Top Bar
            AnimatedContent(
                targetState = isSearchActive,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "settings_topbar_anim"
            ) { searching ->
                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSearchActive = false
                                searchQuery = ""
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_search_close")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.search_close_desc),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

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
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent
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
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_back_button")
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

                        IconButton(
                            onClick = { isSearchActive = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_search_button")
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

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                // Top 2 Quick-Toggle Borderless Tonal Pills
                if (trimmedQuery.isEmpty()) {
                    item(key = "quick_toggle_cards") {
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
                    item(key = "settings_no_matches") {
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
                        item(key = "group_${group.title}") {
                            FlatSettingsSection(
                                group = group,
                                showTopDivider = groupIdx > 0 || trimmedQuery.isEmpty()
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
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
        OpenSourceLicensesDialog(
            onDismiss = { showLicensesDialog = false }
        )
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

@Composable
private fun QuickToggleTile(
    icon: ImageVector,
    title: String,
    statusText: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val fgTint = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 84.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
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
                tint = if (isActive) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isActive) activeColor else fgTint,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FlatSettingsSection(
    group: SettingGroupSpec,
    showTopDivider: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Text(
            text = group.title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )

        if (group.subGroups.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                group.subGroups.forEach { subGroup ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(vertical = 8.dp)
                            .testTag("video_settings_card_${subGroup.title}")
                    ) {
                        Text(
                            text = subGroup.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        subGroup.rows.forEach { row ->
                            SettingRowItem(
                                row = row,
                                horizontalPadding = 16.dp
                            )
                        }
                    }
                }
            }
        } else {
            group.rows.forEach { row ->
                SettingRowItem(row = row, horizontalPadding = 20.dp)
            }
        }
    }
}

@Composable
private fun SettingRowItem(
    row: SettingRowSpec,
    horizontalPadding: androidx.compose.ui.unit.Dp
) {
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
                .defaultMinSize(minHeight = 60.dp)
                .clickable(
                    enabled = row.enabled,
                    onClick = {
                        if (isSwitch) {
                            row.onCheckedChange?.invoke(!(row.checked ?: false))
                        } else {
                            row.onClick()
                        }
                    }
                )
                .padding(horizontal = horizontalPadding, vertical = 12.dp)
                .testTag("setting_row_${row.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val effectiveIconTint = if (row.enabled) {
                row.iconTint
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            }
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = effectiveIconTint,
                modifier = Modifier.size(22.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (row.enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    },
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
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = row.checked == true,
                    enabled = row.enabled,
                    onCheckedChange = row.onCheckedChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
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
                modifier = Modifier.size(22.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = selectedMode.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Borderless Segmented Pill Bar: System | Light | Dark
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val options = listOf(
                Triple(
                    AppThemeMode.SYSTEM,
                    stringResource(R.string.settings_theme_system),
                    Icons.Rounded.BrightnessMedium
                ),
                Triple(
                    AppThemeMode.LIGHT,
                    stringResource(R.string.settings_theme_light),
                    Icons.Rounded.LightMode
                ),
                Triple(
                    AppThemeMode.DARK,
                    stringResource(R.string.settings_theme_dark),
                    Icons.Rounded.DarkMode
                )
            )

            options.forEach { (mode, label, icon) ->
                val isSelected = selectedMode == mode
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(180),
                    label = "theme_pill_bg"
                )
                val pillContentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "theme_pill_fg"
                )
                val tagSuffix = mode.name.lowercase()

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("theme_option_$tagSuffix"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = pillContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = pillContentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

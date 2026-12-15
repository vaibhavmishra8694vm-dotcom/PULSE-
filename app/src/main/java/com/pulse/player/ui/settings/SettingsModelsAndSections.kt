package com.pulse.player.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ClosedCaption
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.pulse.player.BuildConfig
import com.pulse.player.R
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.SubtitleBackgroundOption
import com.pulse.player.domain.model.SubtitleColorOption
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.formatVideoSpeed
import com.pulse.player.ui.videos.player.aspectRatioLabelRes
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import com.pulse.player.ui.videos.player.orientationModeLabelRes
import kotlin.math.roundToInt

@Immutable
internal data class SettingRowSpec(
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

@Immutable
internal data class SettingSubGroupSpec(
    val title: String,
    val rows: List<SettingRowSpec>
)

@Immutable
internal data class SettingGroupSpec(
    val title: String,
    val rows: List<SettingRowSpec> = emptyList(),
    val subGroups: List<SettingSubGroupSpec> = emptyList()
)

@Composable
internal fun buildVideoSettingsGroup(
    videoPreferences: VideoPreferences,
    hiddenVideoFolders: List<HiddenFolderItem>,
    isVideoTrashSupported: Boolean,
    primaryColor: Color,
    neutralIconColor: Color,
    errorColor: Color,
    onShowVideoEngineDialog: () -> Unit,
    onToggleVideoDecoderMode: () -> Unit,
    onSetVideoAutoPlayNext: (Boolean) -> Unit,
    onSetVideoRememberPlaybackPosition: (Boolean) -> Unit,
    onSetVideoAllowInsecureHttpStreams: (Boolean) -> Unit,
    onShowClearVideoResumeDialog: () -> Unit,
    onShowVideoAspectDialog: () -> Unit,
    onShowVideoOrientationDialog: () -> Unit,
    onShowVideoLongPressSpeedDialog: () -> Unit,
    onSetVideoLongPressRampUp: (Boolean) -> Unit,
    onShowVideoDoubleTapDialog: () -> Unit,
    onSetVideoRememberBrightness: (Boolean) -> Unit,
    onShowVideoSubtitleDefaultsDialog: () -> Unit,
    onSetVideoBackgroundPlayEnabled: (Boolean) -> Unit,
    onSetVideoDeleteDirectlySkipTrash: (Boolean) -> Unit,
    onSetVideoShowNewBadgeOnFolders: (Boolean) -> Unit,
    onShowHiddenVideoFoldersDialog: () -> Unit
): SettingGroupSpec {
    return SettingGroupSpec(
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
                        iconTint = neutralIconColor,
                        onClick = onShowVideoEngineDialog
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
                        iconTint = neutralIconColor,
                        onClick = onToggleVideoDecoderMode
                    ),
                    SettingRowSpec(
                        id = "video_auto_play_next",
                        title = stringResource(R.string.settings_video_auto_play_next_title),
                        subtitle = stringResource(R.string.settings_video_auto_play_next_subtitle),
                        icon = Icons.Rounded.SkipNext,
                        iconTint = neutralIconColor,
                        checked = videoPreferences.autoPlayNext,
                        onCheckedChange = onSetVideoAutoPlayNext
                    ),
                    SettingRowSpec(
                        id = "video_remember_position",
                        title = stringResource(R.string.settings_video_remember_position_title),
                        subtitle = stringResource(R.string.settings_video_remember_position_subtitle),
                        icon = Icons.Rounded.History,
                        iconTint = neutralIconColor,
                        checked = videoPreferences.rememberPlaybackPosition,
                        onCheckedChange = onSetVideoRememberPlaybackPosition
                    ),
                    SettingRowSpec(
                        id = "video_allow_insecure_http",
                        title = stringResource(R.string.settings_video_allow_http_title),
                        subtitle = stringResource(R.string.settings_video_allow_http_subtitle),
                        icon = Icons.Rounded.LockOpen,
                        iconTint = if (videoPreferences.allowInsecureHttpStreams) errorColor else neutralIconColor,
                        checked = videoPreferences.allowInsecureHttpStreams,
                        onCheckedChange = onSetVideoAllowInsecureHttpStreams
                    ),
                    SettingRowSpec(
                        id = "video_clear_resume",
                        title = stringResource(R.string.settings_video_clear_resume_title),
                        subtitle = stringResource(R.string.settings_video_clear_resume_subtitle),
                        icon = Icons.Rounded.RestartAlt,
                        iconTint = errorColor,
                        onClick = onShowClearVideoResumeDialog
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
                        onClick = onShowVideoAspectDialog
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
                        onClick = onShowVideoOrientationDialog
                    ),
                    SettingRowSpec(
                        id = "video_long_press_speed",
                        title = stringResource(R.string.settings_video_long_press_speed_title),
                        subtitle = stringResource(
                            R.string.settings_video_long_press_speed_subtitle,
                            formatVideoSpeed(videoPreferences.longPressSpeed)
                        ),
                        icon = Icons.Rounded.Speed,
                        iconTint = neutralIconColor,
                        onClick = onShowVideoLongPressSpeedDialog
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
                        iconTint = neutralIconColor,
                        onClick = onShowVideoDoubleTapDialog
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
                        onClick = onShowVideoSubtitleDefaultsDialog
                    ),
                    SettingRowSpec(
                        id = "video_background_play",
                        title = stringResource(R.string.settings_video_background_play_title),
                        subtitle = stringResource(R.string.settings_video_background_play_subtitle),
                        icon = Icons.Rounded.Headphones,
                        iconTint = neutralIconColor,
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
                        iconTint = neutralIconColor,
                        checked = videoPreferences.showNewBadgeOnFolders,
                        onCheckedChange = onSetVideoShowNewBadgeOnFolders
                    ),
                    SettingRowSpec(
                        id = "video_hidden_folders",
                        title = stringResource(R.string.settings_video_hidden_folders_title),
                        subtitle = if (hiddenVideoFolders.isEmpty()) {
                            stringResource(R.string.settings_video_hidden_folders_none)
                        } else {
                            pluralStringResource(
                                R.plurals.settings_hidden_folders_count,
                                hiddenVideoFolders.size,
                                hiddenVideoFolders.size
                            )
                        },
                        icon = Icons.Rounded.FolderOff,
                        iconTint = neutralIconColor,
                        onClick = onShowHiddenVideoFoldersDialog
                    )
                )
            )
        )
    )
}

@Composable
internal fun buildAllSettingsGroups(
    settings: AppSettings,
    videoGroup: SettingGroupSpec,
    primaryColor: Color,
    neutralIconColor: Color,
    errorColor: Color,
    profileAccent: Color,
    onOpenProfileEditor: () -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onShowCrossfadeDialog: () -> Unit,
    onSetAutoplaySimilarTracks: (Boolean) -> Unit,
    onSetAudioFocusAndHeadset: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onShowSpeedDialog: () -> Unit,
    onShowMinDurationDialog: () -> Unit,
    onShowExcludedFoldersDialog: () -> Unit,
    onClearCacheAndRescan: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicAlbumArtColors: (Boolean) -> Unit,
    onSetKeepScreenOnNowPlaying: (Boolean) -> Unit,
    onSetPrivateSession: (Boolean) -> Unit,
    onShowClearHistoryDialog: () -> Unit,
    onShowResetSettingsDialog: () -> Unit = {},
    onShowLicensesDialog: () -> Unit,
    hasCrashNote: Boolean = false,
    onShowCrashDetailsDialog: () -> Unit = {},
    onlineProviderConfigs: Map<OnlineAudioSource, OnlineProviderConfigState> = defaultOnlineProviderConfigs(),
    onOpenConnectApi: () -> Unit = {}
): List<SettingGroupSpec> {
    val jioSaavnReady = onlineProviderConfigs[OnlineAudioSource.JIOSAAVN]?.isReadyForRequests == true
    val jamendoReady = onlineProviderConfigs[OnlineAudioSource.JAMENDO]?.isReadyForRequests == true
    val anyOnlineProviderReady = jioSaavnReady || jamendoReady
    val connectApiSubtitleRes = when {
        jioSaavnReady && jamendoReady -> R.string.settings_connect_api_subtitle_all_ready
        jioSaavnReady -> R.string.settings_connect_api_subtitle_jiosaavn_ready
        jamendoReady -> R.string.settings_connect_api_subtitle_jamendo_ready
        else -> R.string.settings_connect_api_subtitle_setup
    }
    return listOf(
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_appearance),
            rows = listOf(
                SettingRowSpec(
                    id = "app_theme",
                    title = stringResource(R.string.settings_theme_title),
                    subtitle = themeModeLabel(settings.themeMode),
                    icon = Icons.Rounded.BrightnessMedium,
                    iconTint = neutralIconColor,
                    themeMode = settings.themeMode,
                    onSelectThemeMode = onSetThemeMode
                ),
                SettingRowSpec(
                    id = "dynamic_album_colors",
                    title = stringResource(R.string.settings_dynamic_album_art_title),
                    subtitle = stringResource(R.string.settings_dynamic_album_art_subtitle),
                    icon = Icons.Rounded.Palette,
                    iconTint = neutralIconColor,
                    checked = settings.dynamicAlbumArtColors,
                    onCheckedChange = onSetDynamicAlbumArtColors
                ),
                SettingRowSpec(
                    id = "keep_screen_on",
                    title = stringResource(R.string.settings_keep_screen_on_title),
                    subtitle = stringResource(R.string.settings_keep_screen_on_subtitle),
                    icon = Icons.Rounded.ScreenLockPortrait,
                    iconTint = neutralIconColor,
                    checked = settings.keepScreenOnNowPlaying,
                    onCheckedChange = onSetKeepScreenOnNowPlaying
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_profile),
            rows = listOf(
                SettingRowSpec(
                    id = "listener_profile",
                    title = stringResource(R.string.settings_listener_profile_title),
                    subtitle = "${settings.displayName} • ${profileAccentLabel(settings.profileAccent)}",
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
                    title = stringResource(R.string.settings_gapless_title),
                    subtitle = stringResource(R.string.settings_gapless_subtitle),
                    icon = Icons.Rounded.GraphicEq,
                    iconTint = neutralIconColor,
                    checked = settings.gaplessPlayback,
                    onCheckedChange = onSetGaplessPlayback
                ),
                SettingRowSpec(
                    id = "crossfade",
                    title = stringResource(R.string.settings_crossfade_title),
                    subtitle = if (settings.crossfadeSeconds == 0) {
                        stringResource(R.string.settings_crossfade_off_subtitle)
                    } else {
                        stringResource(
                            R.string.settings_crossfade_active_subtitle,
                            settings.crossfadeSeconds
                        )
                    },
                    icon = Icons.Rounded.Waves,
                    iconTint = if (settings.crossfadeSeconds > 0) primaryColor else neutralIconColor,
                    onClick = onShowCrossfadeDialog
                ),
                SettingRowSpec(
                    id = "autoplay_similar",
                    title = stringResource(R.string.settings_autoplay_title),
                    subtitle = stringResource(R.string.settings_autoplay_subtitle),
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    iconTint = neutralIconColor,
                    checked = settings.autoplaySimilarTracks,
                    onCheckedChange = onSetAutoplaySimilarTracks
                ),
                SettingRowSpec(
                    id = "audio_focus_headset",
                    title = stringResource(R.string.settings_audio_focus_title),
                    subtitle = stringResource(R.string.settings_audio_focus_subtitle),
                    icon = Icons.Rounded.Headphones,
                    iconTint = neutralIconColor,
                    checked = settings.audioFocusAndHeadset,
                    onCheckedChange = onSetAudioFocusAndHeadset
                )
            )
        ),
        videoGroup,
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_audio),
            rows = listOf(
                SettingRowSpec(
                    id = "equalizer_dsp",
                    title = stringResource(R.string.settings_equalizer_title),
                    subtitle = if (settings.equalizerEnabled) {
                        stringResource(
                            R.string.settings_equalizer_active_subtitle,
                            equalizerPresetLabel(settings.equalizerPreset)
                        )
                    } else {
                        stringResource(R.string.settings_equalizer_off_subtitle)
                    },
                    icon = Icons.Rounded.Equalizer,
                    iconTint = if (settings.equalizerEnabled) primaryColor else neutralIconColor,
                    onClick = onOpenEqualizer
                ),
                SettingRowSpec(
                    id = "playback_speed",
                    title = stringResource(R.string.settings_playback_speed_title),
                    subtitle = formatSpeedLabel(settings.playbackSpeed),
                    icon = Icons.Rounded.Speed,
                    iconTint = neutralIconColor,
                    onClick = onShowSpeedDialog
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_library),
            rows = listOf(
                SettingRowSpec(
                    id = "min_track_duration",
                    title = stringResource(R.string.settings_min_duration_title),
                    subtitle = stringResource(
                        R.string.settings_min_duration_subtitle,
                        pluralStringResource(
                            R.plurals.settings_seconds_count,
                            settings.minTrackDurationSeconds,
                            settings.minTrackDurationSeconds
                        )
                    ),
                    icon = Icons.Rounded.Timer,
                    iconTint = neutralIconColor,
                    onClick = onShowMinDurationDialog
                ),
                SettingRowSpec(
                    id = "excluded_folders",
                    title = stringResource(R.string.settings_excluded_folders_title),
                    subtitle = if (settings.excludedFolders.isEmpty()) {
                        stringResource(R.string.settings_excluded_folders_none)
                    } else {
                        pluralStringResource(
                            R.plurals.settings_excluded_folders_count,
                            settings.excludedFolders.size,
                            settings.excludedFolders.size
                        )
                    },
                    icon = Icons.Rounded.FolderOff,
                    iconTint = neutralIconColor,
                    onClick = onShowExcludedFoldersDialog
                ),
                SettingRowSpec(
                    id = "clear_cache_rescan",
                    title = stringResource(R.string.settings_rescan_library_title),
                    subtitle = stringResource(R.string.settings_rescan_library_subtitle),
                    icon = Icons.Rounded.Refresh,
                    iconTint = neutralIconColor,
                    onClick = onClearCacheAndRescan
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_online_music),
            rows = listOf(
                SettingRowSpec(
                    id = "connect_api",
                    title = stringResource(R.string.settings_connect_api_title),
                    subtitle = stringResource(connectApiSubtitleRes),
                    icon = Icons.Rounded.VpnKey,
                    iconTint = if (anyOnlineProviderReady) primaryColor else neutralIconColor,
                    onClick = onOpenConnectApi
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_privacy),
            rows = listOf(
                SettingRowSpec(
                    id = "private_session",
                    title = stringResource(R.string.settings_private_session_title),
                    subtitle = stringResource(R.string.settings_private_session_subtitle),
                    icon = Icons.Rounded.Lock,
                    iconTint = if (settings.privateSession) primaryColor else neutralIconColor,
                    checked = settings.privateSession,
                    onCheckedChange = onSetPrivateSession
                ),
                SettingRowSpec(
                    id = "clear_history_stats",
                    title = stringResource(R.string.settings_clear_history_title),
                    subtitle = stringResource(R.string.settings_clear_history_subtitle),
                    icon = Icons.Rounded.DeleteSweep,
                    iconTint = errorColor,
                    onClick = onShowClearHistoryDialog
                ),
                SettingRowSpec(
                    id = "reset_all_settings",
                    title = stringResource(R.string.settings_reset_title),
                    subtitle = stringResource(R.string.settings_reset_subtitle),
                    icon = Icons.Rounded.RestartAlt,
                    iconTint = errorColor,
                    onClick = onShowResetSettingsDialog
                )
            )
        ),
        SettingGroupSpec(
            title = stringResource(R.string.settings_group_about),
            rows = listOf(
                SettingRowSpec(
                    id = "app_version",
                    title = stringResource(R.string.settings_version_title),
                    subtitle = stringResource(
                        R.string.settings_version_subtitle,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    icon = Icons.Rounded.Info,
                    iconTint = neutralIconColor
                ),
                SettingRowSpec(
                    id = "supported_formats",
                    title = stringResource(R.string.settings_supported_formats_title),
                    subtitle = stringResource(R.string.settings_supported_formats_subtitle),
                    icon = Icons.Rounded.LibraryMusic,
                    iconTint = neutralIconColor
                ),
                SettingRowSpec(
                    id = "vlc_credit",
                    title = stringResource(R.string.settings_about_vlc_title),
                    subtitle = stringResource(R.string.settings_about_vlc_subtitle),
                    icon = Icons.Rounded.Memory,
                    iconTint = neutralIconColor,
                    onClick = onShowLicensesDialog
                ),
                SettingRowSpec(
                    id = "open_source_licenses",
                    title = stringResource(R.string.settings_open_source_title),
                    subtitle = stringResource(R.string.settings_open_source_subtitle),
                    icon = Icons.Rounded.Description,
                    iconTint = neutralIconColor,
                    onClick = onShowLicensesDialog
                ),
                SettingRowSpec(
                    id = "crash_details",
                    title = stringResource(R.string.settings_about_crash_details_title),
                    subtitle = stringResource(
                        if (hasCrashNote) {
                            R.string.settings_about_crash_details_subtitle_available
                        } else {
                            R.string.settings_about_crash_details_subtitle_none
                        }
                    ),
                    icon = Icons.Rounded.BugReport,
                    iconTint = if (hasCrashNote) primaryColor else neutralIconColor,
                    onClick = onShowCrashDetailsDialog
                )
            )
        )
    )
}

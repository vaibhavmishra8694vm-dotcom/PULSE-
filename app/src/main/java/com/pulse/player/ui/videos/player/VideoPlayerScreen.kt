package com.pulse.player.ui.videos.player

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoTrackPrefs

@Composable
fun VideoPlayerScreen(
    initialVideoId: Long,
    initialQueue: List<Video>,
    availableVideoIds: Set<Long>,
    favoriteVideoIds: Set<Long>,
    videoPreferences: VideoPreferences,
    appSettings: AppSettings,
    onBack: () -> Unit,
    onPauseMusicPlayer: () -> Unit,
    onSaveWatchProgress: suspend (videoId: Long, positionMs: Long) -> Unit,
    onLoadWatchProgress: suspend (videoId: Long) -> Long,
    onLoadTrackPrefs: suspend (videoId: Long) -> VideoTrackPrefs?,
    onSaveTrackPrefs: suspend (VideoTrackPrefs) -> Unit,
    onToggleFavoriteVideo: (Long) -> Unit,
    onSetDecoderMode: (VideoDecoderMode) -> Unit,
    onSetAspectRatioMode: (VideoAspectRatioMode) -> Unit,
    onSetOrientationMode: (VideoOrientationMode) -> Unit,
    onSetRepeatMode: (VideoRepeatMode) -> Unit,
    onSetNightModeEnabled: (Boolean) -> Unit,
    onSetNightModeStrength: (Float) -> Unit,
    onSetSavedBrightness: (Float) -> Unit,
    onSetSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPresetOption) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onMarkVideoSeen: (Long) -> Unit,
    onRecordVideoPlayed: (Long) -> Unit = {},
    onShowVideoInfo: (Video) -> Unit,
    onShareVideo: (Video) -> Unit,
    onRequestDeleteVideo: (Video) -> Unit,
    useTrashDeleteLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val isInPipMode by VideoPipController.isInPipMode.collectAsStateWithLifecycle()

    val state = rememberVideoPlayerState(
        context = context,
        activity = activity,
        initialVideoId = initialVideoId,
        initialQueue = initialQueue,
        favoriteVideoIds = favoriteVideoIds,
        videoPreferences = videoPreferences,
        onBack = onBack,
        onPauseMusicPlayer = onPauseMusicPlayer,
        onSaveWatchProgress = onSaveWatchProgress,
        onLoadWatchProgress = onLoadWatchProgress,
        onLoadTrackPrefs = onLoadTrackPrefs,
        onSaveTrackPrefs = onSaveTrackPrefs,
        onToggleFavoriteVideo = onToggleFavoriteVideo,
        onSetDecoderMode = onSetDecoderMode,
        onSetAspectRatioMode = onSetAspectRatioMode,
        onSetOrientationMode = onSetOrientationMode,
        onSetRepeatMode = onSetRepeatMode,
        onSetSavedBrightness = onSetSavedBrightness,
        onMarkVideoSeen = onMarkVideoSeen,
        onRecordVideoPlayed = onRecordVideoPlayed
    )

    // SAF File Picker for external subtitles (.srt, .vtt, .ass, .ssa)
    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            state.handleExternalSubtitlePicked(pickedUri)
        }
    }

    // Handle back button: close equalizer overlay or side/bottom sheets first, protect locked mode, else exit
    BackHandler {
        when {
            state.showEqualizerOverlay -> state.showEqualizerOverlay = false
            state.activeSheet != ActivePlayerSheet.NONE -> state.dismissSheetAndTouch()
            state.isLocked -> state.showUnlockButton = true
            else -> {
                state.saveCurrentProgressNow()
                onBack()
            }
        }
    }

    VideoPlayerEffects(
        state = state,
        availableVideoIds = availableVideoIds,
        appSettings = appSettings,
        isInPipMode = isInPipMode
    )

    VideoPlayerLayout(
        state = state,
        appSettings = appSettings,
        isInPipMode = isInPipMode,
        onPickSubtitleFile = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
        onSetNightModeEnabled = onSetNightModeEnabled,
        onSetNightModeStrength = onSetNightModeStrength,
        onSetSubtitleStyle = onSetSubtitleStyle,
        onSetEqualizerEnabled = onSetEqualizerEnabled,
        onSelectEqualizerPreset = onSelectEqualizerPreset,
        onSetEqualizerBandLevel = onSetEqualizerBandLevel,
        onSetBassBoostStrength = onSetBassBoostStrength,
        onShowVideoInfo = onShowVideoInfo,
        onShareVideo = onShareVideo,
        onRequestDeleteVideo = onRequestDeleteVideo,
        useTrashDeleteLabel = useTrashDeleteLabel,
        modifier = modifier
    )
}

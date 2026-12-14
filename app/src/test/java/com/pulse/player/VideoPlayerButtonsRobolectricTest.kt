package com.pulse.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.ui.theme.PulsePlayerTheme
import com.pulse.player.ui.videos.player.ActivePlayerSheet
import com.pulse.player.ui.videos.player.VideoAspectRatioBottomSheet
import com.pulse.player.ui.videos.player.VideoDecoderBottomSheet
import com.pulse.player.ui.videos.player.VideoNightModeSheet
import com.pulse.player.ui.videos.player.VideoPlayerControlsOverlay
import com.pulse.player.ui.videos.player.VideoRepeatModeBottomSheet
import com.pulse.player.ui.videos.player.VideoSpeedBottomSheet
import com.pulse.player.ui.videos.player.VideoSubtitleSheet
import com.pulse.player.ui.videos.player.VideoToolsDrawerSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w840dp-h390dp-land")
class VideoPlayerButtonsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun landscapeBottomUtilityButtons_openAndApplyRepeatDecoderAspectSpeedAndSubtitles() {
        var activeSheet by mutableStateOf(ActivePlayerSheet.NONE)
        var repeatMode by mutableStateOf(VideoRepeatMode.ORDER)
        var decoderMode by mutableStateOf(VideoDecoderMode.HW)
        var aspectRatioMode by mutableStateOf(VideoAspectRatioMode.FIT)
        var playbackSpeed by mutableFloatStateOf(1.0f)
        var subtitleDisabled by mutableStateOf(false)
        var previousClicked = false

        composeRule.setContent {
            PulsePlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    VideoPlayerControlsOverlay(
                        fileName = "Sample.Movie.1080p.mkv",
                        isPlaying = true,
                        isBuffering = false,
                        positionMsProvider = { 60_000L },
                        durationMsProvider = { 600_000L },
                        hasPrevious = false,
                        hasNext = false,
                        isLiveStream = false,
                        isLocked = false,
                        controlsVisible = true,
                        showUnlockButton = false,
                        playbackSpeed = playbackSpeed,
                        aspectRatioMode = aspectRatioMode,
                        orientationMode = VideoOrientationMode.LANDSCAPE,
                        decoderMode = decoderMode,
                        repeatMode = repeatMode,
                        abRepeatState = AbRepeatState(),
                        hasActiveSubtitles = !subtitleDisabled,
                        sleepTimerState = SleepTimerState(),
                        onBack = {},
                        onTogglePlayPause = {},
                        onPrevious = { previousClicked = true },
                        onNext = {},
                        onRewind10s = {},
                        onForward10s = {},
                        onSeekBarDragActive = {},
                        onSeekToCommit = {},
                        onLock = {},
                        onUnlock = {},
                        onCycleOrientation = {},
                        onOpenSpeedSheet = { activeSheet = ActivePlayerSheet.SPEED },
                        onOpenAspectRatioSheet = { activeSheet = ActivePlayerSheet.ASPECT_RATIO },
                        onOpenRepeatModeSheet = { activeSheet = ActivePlayerSheet.REPEAT_MODE },
                        onOpenDecoderSheet = { activeSheet = ActivePlayerSheet.DECODER },
                        onOpenSubtitlesSheet = { activeSheet = ActivePlayerSheet.SUBTITLES },
                        onOpenTimerSheet = { activeSheet = ActivePlayerSheet.TIMER },
                        onOpenToolsDrawer = { activeSheet = ActivePlayerSheet.TOOLS_DRAWER },
                        onUserInteraction = {}
                    )

                    when (activeSheet) {
                        ActivePlayerSheet.REPEAT_MODE -> VideoRepeatModeBottomSheet(
                            currentMode = repeatMode,
                            onSelectMode = { repeatMode = it },
                            onDismiss = { activeSheet = ActivePlayerSheet.NONE }
                        )

                        ActivePlayerSheet.DECODER -> VideoDecoderBottomSheet(
                            currentMode = decoderMode,
                            onSelectMode = { decoderMode = it },
                            onDismiss = { activeSheet = ActivePlayerSheet.NONE }
                        )

                        ActivePlayerSheet.ASPECT_RATIO -> VideoAspectRatioBottomSheet(
                            currentMode = aspectRatioMode,
                            onSelectMode = { aspectRatioMode = it },
                            onDismiss = { activeSheet = ActivePlayerSheet.NONE }
                        )

                        ActivePlayerSheet.SPEED -> VideoSpeedBottomSheet(
                            currentSpeed = playbackSpeed,
                            onSpeedChange = { playbackSpeed = it },
                            onResetTo1x = { playbackSpeed = 1.0f },
                            onDismiss = { activeSheet = ActivePlayerSheet.NONE }
                        )

                        ActivePlayerSheet.SUBTITLES -> VideoSubtitleSheet(
                            tracks = emptyList(),
                            subtitleDisabled = subtitleDisabled,
                            selectedTrackKey = null,
                            subtitleDelayMs = 0L,
                            style = SubtitleStyleSettings(),
                            onDisableSubtitles = { subtitleDisabled = true },
                            onSelectTrack = {},
                            onPickSubtitleFile = {},
                            onAdjustDelay = {},
                            onUpdateStyle = {},
                            onDismiss = { activeSheet = ActivePlayerSheet.NONE }
                        )

                        else -> Unit
                    }
                }
            }
        }

        // 1st circled button: Repeat Mode
        composeRule.onNodeWithTag("video_player_repeat_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_repeat_mode_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_repeat_option_${VideoRepeatMode.REPEAT_ONE.key}").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoRepeatMode.REPEAT_ONE, repeatMode)
        assertEquals(ActivePlayerSheet.NONE, activeSheet)

        // 2nd circled button: HW/SW Decoder
        composeRule.onNodeWithTag("video_player_decoder_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_decoder_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_decoder_option_sw").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoDecoderMode.SW, decoderMode)
        assertEquals(ActivePlayerSheet.NONE, activeSheet)

        // 3rd circled button: Aspect Ratio (Fit)
        composeRule.onNodeWithTag("video_player_aspect_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_aspect_ratio_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_aspect_option_${VideoAspectRatioMode.ZOOM.key}").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoAspectRatioMode.ZOOM, aspectRatioMode)
        assertEquals(ActivePlayerSheet.NONE, activeSheet)

        // Speed button (1x)
        composeRule.onNodeWithTag("video_player_speed_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_speed_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_speed_preset_2x").performClick()
        composeRule.waitForIdle()
        assertEquals(2.0f, playbackSpeed, 0.001f)
        composeRule.onNodeWithTag("video_speed_bottom_sheet_close").performClick()
        composeRule.waitForIdle()
        assertEquals(ActivePlayerSheet.NONE, activeSheet)

        // CC Subtitles button
        composeRule.onNodeWithTag("video_player_cc_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_subtitle_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_subtitle_off").performClick()
        composeRule.waitForIdle()
        assertTrue(subtitleDisabled)
        composeRule.onNodeWithTag("video_subtitle_sheet_close").performClick()
        composeRule.waitForIdle()

        // Previous button enabled even when hasPrevious == false on non-live video (restarts to 0:00)
        composeRule.onNodeWithTag("video_player_previous_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertTrue(previousClicked)
    }

    @Test
    fun toolsDrawerBackgroundButtonWhenDisabled_stillTriggersFeedbackCallback_andNightModeSheetScrolls() {
        var backgroundClicked = false
        var nightModeEnabled by mutableStateOf(false)
        var showNightSheet by mutableStateOf(false)

        composeRule.setContent {
            PulsePlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    VideoToolsDrawerSheet(
                        isFavorite = false,
                        abRepeatState = AbRepeatState(),
                        equalizerEnabled = false,
                        nightModeEnabled = nightModeEnabled,
                        isMirrored = false,
                        orientationMode = VideoOrientationMode.LANDSCAPE,
                        isMuted = false,
                        playbackSpeed = 1.0f,
                        sleepTimerState = SleepTimerState(),
                        repeatMode = VideoRepeatMode.ORDER,
                        decoderMode = VideoDecoderMode.HW,
                        brightnessFraction = 0.5f,
                        volumeFraction = 0.5f,
                        backgroundPlayEnabled = false,
                        onOpenAudioTrack = {},
                        onOpenSubtitles = {},
                        onBackgroundPlay = { backgroundClicked = true },
                        onPopupPlay = {},
                        onToggleFavorite = {},
                        onDelete = {},
                        onAbRepeatClick = {},
                        onOpenEqualizer = {},
                        onOpenTimer = {},
                        onOpenNightMode = { showNightSheet = true },
                        onToggleMirror = {},
                        onCycleOrientation = {},
                        onToggleMute = {},
                        onOpenSpeed = {},
                        onSelectRepeatMode = {},
                        onBrightnessChange = {},
                        onVolumeChange = {},
                        onSelectDecoder = {},
                        onInfo = {},
                        onShare = {},
                        onDismiss = {}
                    )

                    if (showNightSheet) {
                        VideoNightModeSheet(
                            enabled = nightModeEnabled,
                            strength = 0.4f,
                            onSetEnabled = { nightModeEnabled = it },
                            onSetStrength = {},
                            onDismiss = { showNightSheet = false }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("video_tools_background").performClick()
        composeRule.waitForIdle()
        assertTrue(backgroundClicked)

        composeRule.onNodeWithTag("video_tools_night_mode").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_night_mode_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("video_night_mode_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(nightModeEnabled)
    }
}

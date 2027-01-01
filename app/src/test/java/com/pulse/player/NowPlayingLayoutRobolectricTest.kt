package com.pulse.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.QueueItem
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.player.NowPlayingScreen
import com.pulse.player.ui.theme.PulsePlayerTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h1040dp-mdpi")
class NowPlayingLayoutRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleSong = Song(
        id = 1L,
        title = "A Very Long Track Title That Tests Marquee And Layout Height",
        artist = "Sample Artist Name With Collaboration Credits",
        album = "Sample Album",
        durationMs = 245_000L,
        albumArtUri = null,
        contentUri = "content://media/external/audio/media/1"
    )

    private val samplePlayerState = PlayerState(
        currentSong = sampleSong,
        isPlaying = true,
        positionMs = 62_000L,
        durationMs = 245_000L,
        playbackSource = "Liked Songs",
        repeatMode = RepeatMode.ALL,
        shuffleEnabled = true,
        orderedQueue = listOf(QueueItem(queueId = 10L, mediaIndex = 0, song = sampleSong))
    )

    @Test
    fun portraitLayout_360x640_fillsHeightWithoutOverlap() {
        verifyPortraitLayout(widthDp = 360, heightDp = 640, fontScale = 1.0f)
    }

    @Test
    fun portraitLayout_411x891_fillsHeightWithoutOverlap() {
        verifyPortraitLayout(widthDp = 411, heightDp = 891, fontScale = 1.0f)
    }

    @Test
    fun portraitLayout_411x1000_fillsHeightWithoutOverlap() {
        verifyPortraitLayout(widthDp = 411, heightDp = 1000, fontScale = 1.0f)
    }

    @Test
    fun portraitLayout_360x640_largeFontScale_fillsHeightWithoutOverlap() {
        verifyPortraitLayout(widthDp = 360, heightDp = 640, fontScale = 1.3f)
    }

    private fun verifyPortraitLayout(widthDp: Int, heightDp: Int, fontScale: Float) {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale)
            ) {
                PulsePlayerTheme {
                    Box(modifier = Modifier.size(width = widthDp.dp, height = heightDp.dp)) {
                        NowPlayingScreen(
                            playerState = samplePlayerState,
                            likedSongIds = setOf(sampleSong.id),
                            onClose = {},
                            onTogglePlayPause = {},
                            onNext = {},
                            onPrevious = {},
                            onSeekTo = {},
                            onToggleShuffle = {},
                            onCycleRepeatMode = {},
                            onToggleFavorite = { _, _ -> },
                            onExcludeCurrentTrack = { null },
                            onRestoreQueueItem = {},
                            onLastSongExcluded = {},
                            onSetSleepTimerMinutes = {},
                            onSetSleepTimerEndOfTrack = {},
                            onCancelSleepTimer = {},
                            onSelectAudioOutputDevice = {},
                            onOpenQueue = {},
                            onShowSongInfo = {},
                            onShare = {},
                            onGoToAlbum = {},
                            onGoToArtist = {},
                            dynamicAlbumArtColors = false
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()

        val density = composeRule.density.density
        fun bounds(tag: String): Rect =
            composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot

        val screen = bounds("now_playing_screen")
        val topBar = bounds("now_playing_top_bar")
        val artwork = bounds("now_playing_artwork_container")
        val trackInfo = bounds("now_playing_track_info_row")
        val seekSection = bounds("now_playing_seek_section")
        val controlsRow = bounds("now_playing_controls_row")
        val utilityRow = bounds("now_playing_utility_row")
        val outputButton = bounds("now_playing_audio_output_button")

        // 1. Utility row ends within 24..48 dp above bottom edge (navigation bar top).
        val bottomGapDp = (screen.bottom - utilityRow.bottom) / density
        assertTrue(
            "Expected utility row bottom gap in 24..48 dp at ${widthDp}x${heightDp} (fontScale=$fontScale), got $bottomGapDp dp",
            bottomGapDp in 24f..48f
        )

        // 2. Square album art meets minimum size and 24 dp horizontal margin on each side.
        val artWidthDp = artwork.width / density
        val artHeightDp = artwork.height / density
        assertTrue(
            "Expected square artwork at ${widthDp}x${heightDp}, got ${artWidthDp}x${artHeightDp} dp",
            abs(artWidthDp - artHeightDp) <= 1.0f
        )
        assertTrue(
            "Expected artwork >= 200 dp at ${widthDp}x${heightDp} (fontScale=$fontScale), got $artWidthDp dp",
            artWidthDp >= 199.5f
        )
        assertTrue(
            "Expected artwork <= width - 48 dp (${widthDp - 48}) at ${widthDp}x${heightDp}, got $artWidthDp dp",
            artWidthDp <= (widthDp - 48) + 1.0f
        )

        // 3. Strict top-to-bottom section ordering with zero overlap.
        val orderedSections = listOf(
            "top_bar" to topBar,
            "artwork" to artwork,
            "track_info" to trackInfo,
            "seek_section" to seekSection,
            "controls_row" to controlsRow,
            "utility_row" to utilityRow
        )
        for (i in 0 until orderedSections.lastIndex) {
            val (upperName, upperRect) = orderedSections[i]
            val (lowerName, lowerRect) = orderedSections[i + 1]
            assertTrue(
                "Expected $upperName (bottom=${upperRect.bottom / density}) <= $lowerName (top=${lowerRect.top / density}) at ${widthDp}x${heightDp}",
                upperRect.bottom <= lowerRect.top + 0.5f
            )
        }

        // 4. Audio output button lives inside the utility row (not a stray bottom-left overlay).
        assertTrue(
            "Expected audio output button inside utility row bounds",
            outputButton.left >= utilityRow.left - 0.5f &&
                outputButton.right <= utilityRow.right + 0.5f &&
                outputButton.top >= utilityRow.top - 0.5f &&
                outputButton.bottom <= utilityRow.bottom + 0.5f
        )

        // 5. No two interactive controls overlap.
        val controlTags = listOf(
            "now_playing_collapse_button",
            "now_playing_repeat_button",
            "now_playing_more_button",
            "now_playing_like_button",
            "now_playing_exclude_button",
            "now_playing_seek_slider",
            "now_playing_shuffle_button",
            "now_playing_previous_button",
            "now_playing_play_pause_button",
            "now_playing_next_button",
            "now_playing_sleep_timer_button",
            "now_playing_audio_output_button",
            "now_playing_share_button",
            "now_playing_queue_button"
        )
        val controlRects = controlTags.map { tag -> tag to bounds(tag) }
        for (i in controlRects.indices) {
            for (j in i + 1 until controlRects.size) {
                val (aTag, a) = controlRects[i]
                val (bTag, b) = controlRects[j]
                val overlapsHorizontally = a.left < b.right - 0.5f && a.right > b.left + 0.5f
                val overlapsVertically = a.top < b.bottom - 0.5f && a.bottom > b.top + 0.5f
                assertFalse(
                    "Controls $aTag ($a) and $bTag ($b) overlap at ${widthDp}x${heightDp} (fontScale=$fontScale)",
                    overlapsHorizontally && overlapsVertically
                )
            }
        }
    }
}

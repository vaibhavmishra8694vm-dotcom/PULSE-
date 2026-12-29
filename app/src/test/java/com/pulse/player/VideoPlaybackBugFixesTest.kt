package com.pulse.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.pulse.player.data.scanner.DeviceVideoFileManager
import com.pulse.player.ui.videos.player.engine.AudioDelayProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@androidx.annotation.OptIn(UnstableApi::class)
class VideoPlaybackBugFixesTest {

    @Test
    fun buildRenamedValues_preservesExtensionWhenNameContainsDots() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = DeviceVideoFileManager(context)

        assertEquals(
            "Dr. Strange" to "Dr. Strange.mp4",
            manager.buildRenamedValues("movie.mp4", "Dr. Strange")
        )
        assertEquals(
            "trip.2026.final" to "trip.2026.final.mkv",
            manager.buildRenamedValues("raw_clip.mkv", "trip.2026.final")
        )
        assertEquals(
            "Movie" to "Movie.MP4",
            manager.buildRenamedValues("clip.mp4", "Movie.MP4")
        )
    }

    @Test
    fun buildRenamedValues_truncatesBaseNameWithoutLosingExtension() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = DeviceVideoFileManager(context)

        val longName = "a".repeat(160)
        val result = manager.buildRenamedValues("original.mp4", longName)
        assertNotNull(result)
        val (title, displayName) = result!!
        assertTrue(displayName.endsWith(".mp4"))
        assertEquals(120, displayName.length)
        assertEquals(116, title.length)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Test
    fun audioDelayProcessor_negativeDelayDropsAlignedStereoFrames() {
        val processor = AudioDelayProcessor()
        val format = AudioProcessor.AudioFormat(
            /* sampleRate = */ 1000,
            /* channelCount = */ 2,
            /* encoding = */ C.ENCODING_PCM_16BIT
        )
        processor.configure(format)
        processor.delayMs = -2L // 2 frames * 4 bytes = 8 bytes to drop
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        // Feed 10 bytes (2.5 stereo frames) — should drop 8 bytes (2 full frames) and keep 2 bytes.
        val input = ByteBuffer.allocateDirect(10).order(ByteOrder.nativeOrder())
        for (i in 1..10) {
            input.put(i.toByte())
        }
        input.flip()

        processor.queueInput(input)
        val out = processor.output
        assertEquals(2, out.remaining())
        assertEquals(9.toByte(), out.get())
        assertEquals(10.toByte(), out.get())
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Test
    fun audioDelayProcessor_positiveDelayEmitsAlignedSilenceFrames() {
        val processor = AudioDelayProcessor()
        val format = AudioProcessor.AudioFormat(
            /* sampleRate = */ 1000,
            /* channelCount = */ 2,
            /* encoding = */ C.ENCODING_PCM_16BIT
        )
        processor.configure(format)
        processor.delayMs = 3L // 3 frames * 4 bytes = 12 bytes of silence
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        for (i in 1..8) {
            input.put(i.toByte())
        }
        input.flip()

        processor.queueInput(input)
        val silence = processor.output
        assertEquals(12, silence.remaining())
        assertEquals(0, silence.remaining() % 4)
        while (silence.hasRemaining()) {
            assertEquals(0.toByte(), silence.get())
        }
        // Original input buffer must remain intact (not silently dropped).
        assertEquals(8, input.remaining())

        // Next call emits the original audio payload unchanged.
        processor.queueInput(input)
        val audio = processor.output
        assertEquals(8, audio.remaining())
        for (i in 1..8) {
            assertEquals(i.toByte(), audio.get())
        }
    }
}

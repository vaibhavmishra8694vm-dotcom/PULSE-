package com.vgm.player.ui.videos.player

import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.vgm.player.domain.model.VideoDecoderMode
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Custom PCM AudioProcessor supporting real-time lip-sync audio delay adjustment (+/- 50 ms steps).
 * - Positive delay (> 0 ms): inserts leading silence frames after flush/seek so audio plays later.
 * - Negative delay (< 0 ms): drops leading audio frames after flush/seek so audio plays earlier.
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    var delayMs: Long = 0L
        set(value) {
            val clamped = value.coerceIn(-3_000L, 3_000L)
            if (field != clamped) {
                field = clamped
                pendingRecalc = true
            }
        }

    @Volatile
    private var pendingRecalc: Boolean = false

    private var pendingSilenceBytes: Int = 0
    private var pendingDropBytes: Int = 0
    private var bytesPerFrame: Int = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(2)
        return inputAudioFormat
    }

    override fun onFlush() {
        recalculatePendingBytes()
    }

    override fun onReset() {
        pendingSilenceBytes = 0
        pendingDropBytes = 0
        bytesPerFrame = 0
    }

    private fun recalculatePendingBytes() {
        pendingRecalc = false
        val fmt = inputAudioFormat
        if (fmt == AudioProcessor.AudioFormat.NOT_SET || fmt.sampleRate <= 0 || bytesPerFrame <= 0) {
            pendingSilenceBytes = 0
            pendingDropBytes = 0
            return
        }
        val d = delayMs
        val frames = ((abs(d) * fmt.sampleRate.toLong()) / 1000L).toInt().coerceAtLeast(0)
        val totalBytes = frames * bytesPerFrame
        if (d > 0L) {
            pendingSilenceBytes = totalBytes
            pendingDropBytes = 0
        } else if (d < 0L) {
            pendingSilenceBytes = 0
            pendingDropBytes = totalBytes
        } else {
            pendingSilenceBytes = 0
            pendingDropBytes = 0
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (pendingRecalc) {
            recalculatePendingBytes()
        }

        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        // Negative delay: drop leading PCM bytes cleanly aligned to frame size
        if (pendingDropBytes > 0) {
            val toDrop = minOf(remaining, pendingDropBytes)
            inputBuffer.position(inputBuffer.position() + toDrop)
            pendingDropBytes -= toDrop
            if (!inputBuffer.hasRemaining()) return
        }

        // Positive delay: emit zero-filled silence frames ahead of audio samples
        if (pendingSilenceBytes > 0) {
            val chunk = minOf(pendingSilenceBytes, 16_384).let { raw ->
                if (bytesPerFrame > 0) (raw / bytesPerFrame) * bytesPerFrame else raw
            }.coerceAtLeast(bytesPerFrame.coerceAtLeast(2))
            val actualSilence = minOf(chunk, pendingSilenceBytes)
            val silenceOut = replaceOutputBuffer(actualSilence)
            for (i in 0 until actualSilence) {
                silenceOut.put(0.toByte())
            }
            silenceOut.flip()
            pendingSilenceBytes -= actualSilence
            return
        }

        val outBytes = inputBuffer.remaining()
        val out = replaceOutputBuffer(outBytes)
        out.put(inputBuffer)
        out.flip()
    }
}

data class VideoPlayerEngineHandle(
    val player: ExoPlayer,
    val audioDelayProcessor: AudioDelayProcessor
)

/**
 * Builds a dedicated, isolated Media3 ExoPlayer instance for video playback
 * (completely separate from the background music PlaybackService player).
 *
 * - Default HW mode: uses standard hardware-accelerated MediaCodec selection.
 * - SW mode: switches DefaultRenderersFactory to EXTENSION_RENDERER_MODE_PREFER
 *   and prioritizes software MediaCodecs ahead of hardware codecs.
 * - Includes [AudioDelayProcessor] for real-time lip-sync audio delay adjustment (+/- 50 ms).
 * - Requests audio focus and automatically pauses on headphone unplug (becoming noisy).
 */
object VideoPlayerEngineFactory {

    @OptIn(UnstableApi::class)
    fun createWithExtras(
        context: Context,
        decoderMode: VideoDecoderMode,
        initialAudioDelayMs: Long = 0L
    ): VideoPlayerEngineHandle {
        val delayProcessor = AudioDelayProcessor().apply {
            delayMs = initialAudioDelayMs
        }

        val renderersFactory = object : DefaultRenderersFactory(context.applicationContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(delayProcessor))
                    .build()
            }
        }.apply {
            setEnableDecoderFallback(true)
            when (decoderMode) {
                VideoDecoderMode.HW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    setMediaCodecSelector(MediaCodecSelector.DEFAULT)
                }

                VideoDecoderMode.SW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                    setMediaCodecSelector(SoftwarePreferredCodecSelector)
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        return VideoPlayerEngineHandle(
            player = player,
            audioDelayProcessor = delayProcessor
        )
    }

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        decoderMode: VideoDecoderMode
    ): ExoPlayer = createWithExtras(context, decoderMode).player

    @OptIn(UnstableApi::class)
    private object SoftwarePreferredCodecSelector : MediaCodecSelector {
        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean
        ): MutableList<MediaCodecInfo> {
            val allCodecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (allCodecs.size <= 1) return allCodecs.toMutableList()
            val softwareFirst = allCodecs.sortedBy { codec ->
                if (isSoftwareCodec(codec)) 0 else 1
            }
            return softwareFirst.toMutableList()
        }

        private fun isSoftwareCodec(codec: MediaCodecInfo): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codec.softwareOnly) {
                return true
            }
            val lower = codec.name.lowercase()
            return lower.startsWith("c2.android.") ||
                lower.startsWith("omx.google.") ||
                lower.contains(".sw.")
        }
    }
}

package com.pulse.player.ui.videos.player.engine

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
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

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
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

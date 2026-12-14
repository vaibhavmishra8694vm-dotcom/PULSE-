package com.pulse.player.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Bundle
import kotlin.math.roundToInt

object PlaybackDspHelper {
    const val ACTION_APPLY_DSP = "com.pulse.player.ACTION_APPLY_DSP"
    const val EXTRA_EQ_ENABLED = "extra_eq_enabled"
    const val EXTRA_EQ_BANDS_MB = "extra_eq_bands_mb"
    const val EXTRA_BASS_BOOST_STRENGTH = "extra_bass_boost_strength"

    const val ACTION_UPDATE_AUDIO_BEHAVIOR = "com.pulse.player.ACTION_UPDATE_AUDIO_BEHAVIOR"
    const val EXTRA_GAPLESS_PLAYBACK = "extra_gapless_playback"
    const val EXTRA_CROSSFADE_SECONDS = "extra_crossfade_seconds"
    const val EXTRA_AUDIO_FOCUS_HEADSET = "extra_audio_focus_headset"

    fun buildApplyDspArgs(
        enabled: Boolean,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int
    ): Bundle = Bundle().apply {
        putBoolean(EXTRA_EQ_ENABLED, enabled)
        putIntArray(EXTRA_EQ_BANDS_MB, bandLevelsMb.toIntArray())
        putInt(EXTRA_BASS_BOOST_STRENGTH, bassBoostStrength.coerceIn(0, 1000))
    }

    fun buildAudioBehaviorArgs(
        gaplessPlayback: Boolean,
        crossfadeSeconds: Int,
        audioFocusAndHeadset: Boolean
    ): Bundle = Bundle().apply {
        putBoolean(EXTRA_GAPLESS_PLAYBACK, gaplessPlayback)
        putInt(EXTRA_CROSSFADE_SECONDS, crossfadeSeconds.coerceIn(0, 12))
        putBoolean(EXTRA_AUDIO_FOCUS_HEADSET, audioFocusAndHeadset)
    }
}

/**
 * Manages hardware Android [Equalizer] and [BassBoost] AudioEffects bound to ExoPlayer's audioSessionId.
 * All calls are guarded safely for environments where AudioEffect hardware is unavailable.
 */
class ServiceAudioDspController {
    private var boundAudioSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var eqEnabled: Boolean = false
    private var targetBandLevelsMb: IntArray = intArrayOf(0, 0, 0, 0, 0)
    private var targetBassBoostStrength: Int = 0

    fun bindToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (boundAudioSessionId != audioSessionId) {
            releaseEffects()
            boundAudioSessionId = audioSessionId
        }
        applyCurrentSettings()
    }

    fun updateSettings(
        enabled: Boolean,
        bandLevelsMb: IntArray?,
        bassBoostStrength: Int
    ) {
        eqEnabled = enabled
        if (bandLevelsMb != null && bandLevelsMb.isNotEmpty()) {
            targetBandLevelsMb = bandLevelsMb.copyOf()
        }
        targetBassBoostStrength = bassBoostStrength.coerceIn(0, 1000)
        applyCurrentSettings()
    }

    private fun applyCurrentSettings() {
        if (!eqEnabled || boundAudioSessionId <= 0) {
            // Release native AudioEffects immediately when EQ is off to save DSP/battery.
            releaseEffects()
            return
        }

        if (equalizer == null) {
            runCatching {
                equalizer = Equalizer(0, boundAudioSessionId)
            }
        }

        runCatching {
            val eq = equalizer ?: return@runCatching
            eq.enabled = true
            val range = eq.bandLevelRange
            val minLevel = range.getOrElse(0) { -1500 }.toInt()
            val maxLevel = range.getOrElse(1) { 1500 }.toInt()
            val bandCount = eq.numberOfBands.toInt().coerceAtLeast(0)
            for (bandIdx in 0 until bandCount) {
                val requested = if (targetBandLevelsMb.isEmpty()) {
                    0
                } else {
                    val mappedIdx = if (bandCount == targetBandLevelsMb.size) {
                        bandIdx
                    } else {
                        ((bandIdx.toFloat() / bandCount.coerceAtLeast(1)) * targetBandLevelsMb.size)
                            .roundToInt()
                            .coerceIn(0, targetBandLevelsMb.lastIndex)
                    }
                    targetBandLevelsMb[mappedIdx]
                }
                val clamped = requested.coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(bandIdx.toShort(), clamped)
            }
        }

        val enableBass = targetBassBoostStrength > 0
        if (!enableBass) {
            runCatching { bassBoost?.release() }
            bassBoost = null
            return
        }

        if (bassBoost == null) {
            runCatching {
                bassBoost = BassBoost(0, boundAudioSessionId)
            }
        }

        runCatching {
            val bb = bassBoost ?: return@runCatching
            bb.enabled = true
            if (bb.strengthSupported) {
                bb.setStrength(targetBassBoostStrength.coerceIn(0, 1000).toShort())
            }
        }
    }

    fun release() {
        releaseEffects()
        boundAudioSessionId = 0
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { bassBoost?.release() }
        bassBoost = null
    }
}

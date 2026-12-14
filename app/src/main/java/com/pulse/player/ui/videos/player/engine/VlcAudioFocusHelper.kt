package com.pulse.player.ui.videos.player.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Manages Android [AudioFocusRequest] and headphone unplug (`ACTION_AUDIO_BECOMING_NOISY`)
 * registration for [VlcVideoEngine].
 */
internal class VlcAudioFocusHelper(
    private val appContext: Context,
    private val onPauseRequested: () -> Unit,
    private val onDuckingChanged: (Boolean) -> Unit
) {
    private val audioManager: AudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var noisyReceiverRegistered = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isDucked = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                onPauseRequested()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isDucked) {
                    isDucked = false
                    onDuckingChanged(false)
                }
                onPauseRequested()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!isDucked) {
                    isDucked = true
                    onDuckingChanged(true)
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isDucked) {
                    isDucked = false
                    onDuckingChanged(false)
                }
            }
        }
    }

    fun requestAudioFocusAndRegisterNoisy() {
        if (!noisyReceiverRegistered) {
            runCatching {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    appContext.registerReceiver(noisyReceiver, filter)
                }
                noisyReceiverRegistered = true
            }
        }
        if (audioFocusRequest == null) {
            val attrs = AndroidAudioAttributes.Builder()
                .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
                .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
        }
        audioFocusRequest?.let { req ->
            runCatching { audioManager.requestAudioFocus(req) }
        }
    }

    fun abandonAudioFocusAndUnregisterNoisy() {
        if (noisyReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        if (isDucked) {
            isDucked = false
            onDuckingChanged(false)
        }
    }
}

package com.pulse.player.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.pulse.player.MainActivity
import com.pulse.player.security.MediaSessionTrustPolicy
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSession: MediaSession? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var consecutiveErrorCount = 0
    private val failedErrorIndices = mutableSetOf<Int>()

    private var dspController: ServiceAudioDspController? = null
    private val wakeLockHelper by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackWakeLockHelper(this, "pulseplayer:music_playback")
    }
    private var gaplessPlayback = true
    private var crossfadeSeconds = 0
    private var fadeInUntilPositionMs = 0L

    private val musicAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
    }

    private var playerListener: Player.Listener? = null

    private val crossfadeTicker = object : Runnable {
        override fun run() {
            val player = mediaSession?.player as? ExoPlayer ?: return
            if (!player.isPlaying) {
                player.volume = 1.0f
                return
            }

            if (crossfadeSeconds > 0) {
                val halfWindowMs = (crossfadeSeconds * 500L).coerceAtLeast(400L)
                val duration = player.duration
                val pos = player.currentPosition.coerceAtLeast(0L)

                val targetVolume = when {
                    fadeInUntilPositionMs > 0L && pos < fadeInUntilPositionMs -> {
                        val frac = (pos.toFloat() / fadeInUntilPositionMs.toFloat()).coerceIn(0f, 1f)
                        0.15f + 0.85f * frac
                    }
                    duration > halfWindowMs * 2 && player.hasNextMediaItem() -> {
                        val remaining = (duration - pos).coerceAtLeast(0L)
                        if (remaining < halfWindowMs) {
                            val frac = (remaining.toFloat() / halfWindowMs.toFloat()).coerceIn(0f, 1f)
                            0.12f + 0.88f * frac
                        } else {
                            1.0f
                        }
                    }
                    else -> 1.0f
                }

                if (pos >= fadeInUntilPositionMs) {
                    fadeInUntilPositionMs = 0L
                }
                player.volume = targetVolume
                mainHandler.postDelayed(this, 80L)
            } else if (!gaplessPlayback && fadeInUntilPositionMs > 0L) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                if (pos < fadeInUntilPositionMs) {
                    val frac = (pos.toFloat() / fadeInUntilPositionMs.toFloat()).coerceIn(0f, 1f)
                    player.volume = frac
                    mainHandler.postDelayed(this, 40L)
                } else {
                    fadeInUntilPositionMs = 0L
                    player.volume = 1.0f
                }
            } else {
                fadeInUntilPositionMs = 0L
                player.volume = 1.0f
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(musicAudioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                dspController?.bindToAudioSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    VideoBackgroundSessionBridge.stopIfRunning()
                }
                wakeLockHelper.setPlaying(
                    isPlaying = isPlaying,
                    scope = serviceScope,
                    isStillPlaying = { mediaSession?.player?.isPlaying == true }
                )
                val needsTicker = isPlaying && (crossfadeSeconds > 0 || (!gaplessPlayback && fadeInUntilPositionMs > 0L))
                if (needsTicker) {
                    mainHandler.removeCallbacks(crossfadeTicker)
                    mainHandler.post(crossfadeTicker)
                } else {
                    mainHandler.removeCallbacks(crossfadeTicker)
                    if (!isPlaying) {
                        player.volume = 1.0f
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
                ) {
                    consecutiveErrorCount = 0
                    failedErrorIndices.clear()
                }
                if (player.isPlaying) {
                    wakeLockHelper.refreshIfHeld()
                }
                if (crossfadeSeconds > 0 && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    fadeInUntilPositionMs = (crossfadeSeconds * 500L).coerceAtLeast(400L)
                    player.volume = 0.15f
                    if (player.isPlaying) {
                        mainHandler.removeCallbacks(crossfadeTicker)
                        mainHandler.post(crossfadeTicker)
                    }
                } else if (!gaplessPlayback && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    // Subtle 220ms boundary separation when gapless is disabled
                    fadeInUntilPositionMs = 220L
                    player.volume = 0.0f
                    if (player.isPlaying) {
                        mainHandler.removeCallbacks(crossfadeTicker)
                        mainHandler.post(crossfadeTicker)
                    }
                } else {
                    fadeInUntilPositionMs = 0L
                    player.volume = 1.0f
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    consecutiveErrorCount = 0
                    failedErrorIndices.clear()
                } else if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    wakeLockHelper.release()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                wakeLockHelper.release()
                consecutiveErrorCount++
                val currentIdx = player.currentMediaItemIndex
                val shouldSkip = PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                    itemCount = player.mediaItemCount,
                    currentIndex = currentIdx,
                    hasNextMediaItem = player.hasNextMediaItem(),
                    repeatMode = player.repeatMode,
                    failedIndices = failedErrorIndices,
                    consecutiveErrors = consecutiveErrorCount
                )
                if (currentIdx >= 0) {
                    failedErrorIndices.add(currentIdx)
                }
                if (shouldSkip) {
                    // Post so MediaSession broadcasts onPlayerError to controllers before advancing
                    mainHandler.post {
                        if (player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                            player.prepare()
                            player.play()
                        }
                    }
                } else {
                    // Stop retrying on final/repeated unreadable track while keeping controller notified
                    mainHandler.post {
                        consecutiveErrorCount = 0
                        failedErrorIndices.clear()
                        player.playWhenReady = false
                        player.pause()
                    }
                }
            }
        }
        playerListener = listener
        player.addListener(listener)

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                if (!isControllerTrusted(controller)) {
                    return MediaSession.ConnectionResult.reject()
                }
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ExplicitShuffleOrder.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY))
                    .add(SessionCommand(AudioOutputHelper.ACTION_SET_AUDIO_OUTPUT, Bundle.EMPTY))
                    .add(SessionCommand(PlaybackDspHelper.ACTION_APPLY_DSP, Bundle.EMPTY))
                    .add(SessionCommand(PlaybackDspHelper.ACTION_UPDATE_AUDIO_BEHAVIOR, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(sessionCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ExplicitShuffleOrder.ACTION_SET_SHUFFLE_ORDER -> {
                        val order = args.getIntArray(ExplicitShuffleOrder.EXTRA_SHUFFLE_ORDER)
                        val exoPlayer = session.player as? ExoPlayer
                        if (order != null && exoPlayer != null && order.size == exoPlayer.mediaItemCount) {
                            exoPlayer.setShuffleOrder(ExplicitShuffleOrder(order))
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    AudioOutputHelper.ACTION_SET_AUDIO_OUTPUT -> {
                        val deviceId = args.getInt(
                            AudioOutputHelper.EXTRA_AUDIO_DEVICE_ID,
                            AudioOutputHelper.DEVICE_ID_DEFAULT
                        )
                        val exoPlayer = session.player as? ExoPlayer
                        if (exoPlayer != null) {
                            val targetDevice = AudioOutputHelper.findOutputDeviceById(
                                context = this@PlaybackService,
                                deviceId = deviceId
                            )
                            exoPlayer.setPreferredAudioDevice(targetDevice)
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    PlaybackDspHelper.ACTION_APPLY_DSP -> {
                        val enabled = args.getBoolean(PlaybackDspHelper.EXTRA_EQ_ENABLED, false)
                        val bands = args.getIntArray(PlaybackDspHelper.EXTRA_EQ_BANDS_MB)
                        val bass = args.getInt(PlaybackDspHelper.EXTRA_BASS_BOOST_STRENGTH, 0)
                        val exoPlayer = session.player as? ExoPlayer
                        val dsp = if (enabled) {
                            dspController ?: ServiceAudioDspController().also { dspController = it }
                        } else {
                            dspController
                        }
                        if (dsp != null) {
                            if (exoPlayer != null) {
                                dsp.bindToAudioSession(exoPlayer.audioSessionId)
                            }
                            dsp.updateSettings(enabled, bands, bass)
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    PlaybackDspHelper.ACTION_UPDATE_AUDIO_BEHAVIOR -> {
                        gaplessPlayback = args.getBoolean(PlaybackDspHelper.EXTRA_GAPLESS_PLAYBACK, true)
                        crossfadeSeconds = args.getInt(PlaybackDspHelper.EXTRA_CROSSFADE_SECONDS, 0)
                            .coerceIn(0, 12)
                        val handleFocusAndHeadset = args.getBoolean(
                            PlaybackDspHelper.EXTRA_AUDIO_FOCUS_HEADSET,
                            true
                        )
                        val exoPlayer = session.player as? ExoPlayer
                        if (exoPlayer != null) {
                            exoPlayer.setAudioAttributes(musicAudioAttributes, handleFocusAndHeadset)
                            exoPlayer.setHandleAudioBecomingNoisy(handleFocusAndHeadset)
                            if (crossfadeSeconds > 0 && exoPlayer.isPlaying) {
                                mainHandler.removeCallbacks(crossfadeTicker)
                                mainHandler.post(crossfadeTicker)
                            } else {
                                mainHandler.removeCallbacks(crossfadeTicker)
                                fadeInUntilPositionMs = 0L
                                exoPlayer.volume = 1.0f
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return if (isControllerTrusted(controllerInfo)) mediaSession else null
    }

    @OptIn(UnstableApi::class)
    private fun isControllerTrusted(controllerInfo: MediaSession.ControllerInfo): Boolean {
        return MediaSessionTrustPolicy.isTrustedController(
            callerPackage = controllerInfo.packageName,
            ownPackage = packageName,
            isSystemTrusted = controllerInfo.isTrusted
        )
    }

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            !player.playWhenReady ||
            player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        wakeLockHelper.release()
        dspController?.release()
        dspController = null
        mediaSession?.run {
            playerListener?.let { player.removeListener(it) }
            playerListener = null
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}

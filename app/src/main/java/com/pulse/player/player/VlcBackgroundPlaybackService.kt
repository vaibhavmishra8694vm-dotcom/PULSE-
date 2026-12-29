package com.pulse.player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.pulse.player.MainActivity
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.selectNextVideoIndex
import com.pulse.player.domain.model.selectPreviousVideoIndex
import com.pulse.player.security.UrlValidator
import com.pulse.player.security.runCatchingCancellable
import com.pulse.player.ui.videos.player.engine.EngineType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

/**
 * Foreground audio-only background playback service for videos played via the libVLC engine.
 * Shows a persistent media notification with Previous, Play/Pause, Next, and Close controls,
 * manages AudioFocus and headphone unplug, and hands exact queue/position back to the UI on resume.
 */
class VlcBackgroundPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activePfd: ParcelFileDescriptor? = null

    private var queue: List<Video> = emptyList()
    private var currentIndex: Int = 0
    private var playbackSpeed: Float = 1.0f
    private var isMuted: Boolean = false
    private var repeatMode: VideoRepeatMode = VideoRepeatMode.ORDER
    private var desiredPlaying: Boolean = false
    private var lastKnownPosMs: Long = 0L
    private var allowInsecureStreams: Boolean = false

    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private val wakeLockHelper by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackWakeLockHelper(this, "pulseplayer:video_bg_vlc")
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausePlayback()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pausePlayback()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!isMuted) runCatching { mediaPlayer?.volume = 25 }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (!isMuted) runCatching { mediaPlayer?.volume = 100 }
            }
        }
    }

    private fun attachEventListener(player: MediaPlayer) {
        player.setEventListener { event ->
            serviceScope.launch {
                if (mediaPlayer !== player) return@launch
                when (event.type) {
                    MediaPlayer.Event.Playing -> {
                        desiredPlaying = true
                        wakeLockHelper.setPlaying(
                            isPlaying = true,
                            scope = serviceScope,
                            isStillPlaying = { desiredPlaying && runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false) }
                        )
                        runCatchingCancellable {
                            mediaPlayer?.rate = playbackSpeed.coerceIn(0.25f, 8.0f)
                            mediaPlayer?.volume = if (isMuted) 0 else 100
                        }
                        updateNotification()
                    }

                    MediaPlayer.Event.Paused -> {
                        desiredPlaying = false
                        wakeLockHelper.setPlaying(false)
                        updateNotification()
                    }

                    MediaPlayer.Event.TimeChanged -> {
                        val t = event.timeChanged
                        if (t >= 0L) lastKnownPosMs = t
                    }

                    MediaPlayer.Event.EndReached -> {
                        wakeLockHelper.setPlaying(false)
                        handleTrackEnded()
                    }

                    MediaPlayer.Event.EncounteredError -> {
                        wakeLockHelper.release()
                        val nextIdx = selectNextVideoIndex(
                            currentIndex = currentIndex,
                            queueSize = queue.size,
                            repeatMode = repeatMode,
                            autoPlayNext = true,
                            isManualNext = true
                        )
                        if (nextIdx != null && nextIdx != currentIndex) {
                            playIndex(nextIdx, startPosMs = 0L, playImmediately = true)
                        } else {
                            stopBackgroundPlayback()
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        VideoBackgroundSessionBridge.activeVlcServiceRef = this
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()

        val vlc = LibVLC(
            applicationContext,
            arrayListOf(
                "--no-metadata-network-access",
                "--no-sub-autodetect-file",
                "--no-playlist-autostart",
                "--no-auto-preparse",
                "--audio-time-stretch"
            )
        )
        libVLC = vlc
        mediaPlayer = MediaPlayer(vlc).also { attachEventListener(it) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val handoff = VideoBackgroundSessionBridge.pendingHandoff
                VideoBackgroundSessionBridge.pendingHandoff = null
                if (handoff != null && handoff.queue.isNotEmpty()) {
                    queue = handoff.queue
                    currentIndex = handoff.currentIndex.coerceIn(0, handoff.queue.lastIndex)
                    playbackSpeed = handoff.playbackSpeed.coerceIn(0.25f, 8.0f)
                    isMuted = handoff.isMuted
                    repeatMode = handoff.repeatMode
                    desiredPlaying = handoff.playWhenReady
                    lastKnownPosMs = handoff.positionMs.coerceAtLeast(0L)
                    allowInsecureStreams = handoff.allowInsecureStreams

                    if (!startForegroundCompat(buildNotification())) {
                        stopBackgroundPlayback()
                        return START_NOT_STICKY
                    }
                    VideoBackgroundSessionBridge.markRunning(true)
                    playIndex(currentIndex, startPosMs = lastKnownPosMs, playImmediately = handoff.playWhenReady)
                } else {
                    startForegroundCompat(buildNotification())
                    stopBackgroundPlayback()
                }
            }

            ACTION_PLAY_PAUSE -> {
                val mp = mediaPlayer
                if (mp != null && mp.isPlaying) {
                    pausePlayback()
                } else {
                    resumePlayback()
                }
            }

            ACTION_PREVIOUS -> {
                val prevIdx = selectPreviousVideoIndex(currentIndex, queue.size, repeatMode)
                if (prevIdx != null) {
                    playIndex(prevIdx, startPosMs = 0L, playImmediately = true)
                } else {
                    runCatching { mediaPlayer?.time = 0L }
                    lastKnownPosMs = 0L
                }
            }

            ACTION_NEXT -> {
                val nextIdx = selectNextVideoIndex(
                    currentIndex = currentIndex,
                    queueSize = queue.size,
                    repeatMode = repeatMode,
                    autoPlayNext = true,
                    isManualNext = true
                )
                if (nextIdx != null) {
                    playIndex(nextIdx, startPosMs = 0L, playImmediately = true)
                }
            }

            ACTION_CLOSE -> stopBackgroundPlayback()
        }
        return START_NOT_STICKY
    }

    private fun playIndex(index: Int, startPosMs: Long, playImmediately: Boolean) {
        val vlc = libVLC ?: return
        val mp = mediaPlayer ?: return
        val video = queue.getOrNull(index) ?: return

        currentIndex = index
        lastKnownPosMs = startPosMs.coerceAtLeast(0L)
        desiredPlaying = playImmediately

        runCatching { mp.stop() }
        runCatching { mp.media = null }
        closeActivePfd()

        val isStream = video.isNetworkStream()
        if (!UrlValidator.canEngineOpenUri(
                uriString = video.contentUri,
                allowNetworkStream = isStream,
                allowInsecureStreams = allowInsecureStreams
            )
        ) {
            closeActivePfd()
            stopBackgroundPlayback()
            return
        }

        val uri = Uri.parse(video.contentUri)
        val isContentUri = "content".equals(uri.scheme, ignoreCase = true)
        val pfd = if (isStream || "file".equals(uri.scheme, ignoreCase = true)) {
            null
        } else {
            runCatching { contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        }
        if (isContentUri && pfd == null) {
            stopBackgroundPlayback()
            return
        }
        activePfd = pfd

        val media = runCatching {
            when {
                isStream -> Media(vlc, uri)
                pfd != null -> Media(vlc, pfd.fileDescriptor)
                else -> Media(vlc, uri.path ?: video.contentUri)
            }
        }.getOrNull()

        if (media == null) {
            closeActivePfd()
            stopBackgroundPlayback()
            return
        }

        // Audio-only background playback: disable video decoding cleanly
        media.addOption(":no-video")
        media.addOption(":audio-time-stretch")
        if (startPosMs > 0L) {
            media.addOption(":start-time=${startPosMs / 1000.0}")
        }

        mp.media = media
        media.release()
        mp.rate = playbackSpeed.coerceIn(0.25f, 8.0f)
        mp.volume = if (isMuted) 0 else 100

        if (playImmediately) {
            requestAudioFocusAndRegisterNoisy()
            mp.play()
        } else {
            abandonAudioFocusAndUnregisterNoisy()
        }
        updateNotification()
    }

    private fun pausePlayback() {
        desiredPlaying = false
        wakeLockHelper.setPlaying(false)
        abandonAudioFocusAndUnregisterNoisy()
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
        updateNotification()
    }

    private fun resumePlayback() {
        desiredPlaying = true
        requestAudioFocusAndRegisterNoisy()
        runCatching { mediaPlayer?.play() }
        updateNotification()
    }

    private fun handleTrackEnded() {
        val nextIdx = selectNextVideoIndex(
            currentIndex = currentIndex,
            queueSize = queue.size,
            repeatMode = repeatMode,
            autoPlayNext = true,
            isManualNext = false
        )
        when {
            nextIdx == null -> {
                desiredPlaying = false
                abandonAudioFocusAndUnregisterNoisy()
                updateNotification()
            }
            nextIdx == currentIndex -> playIndex(currentIndex, startPosMs = 0L, playImmediately = true)
            else -> playIndex(nextIdx, startPosMs = 0L, playImmediately = true)
        }
    }

    internal fun captureSnapshotAndStop(): BackgroundVideoResumeSnapshot? {
        val currentQueue = queue
        if (currentQueue.isEmpty()) {
            stopBackgroundPlayback()
            return null
        }
        val idx = currentIndex.coerceIn(0, currentQueue.lastIndex)
        val vlcTime = runCatching { mediaPlayer?.time ?: -1L }.getOrDefault(-1L)
        val pos = if (vlcTime >= 0L) vlcTime else lastKnownPosMs
        val playing = desiredPlaying || runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
        val snapshot = BackgroundVideoResumeSnapshot(
            queue = currentQueue,
            currentVideoId = currentQueue[idx].id,
            currentIndex = idx,
            positionMs = pos.coerceAtLeast(0L),
            isPlaying = playing,
            engineType = EngineType.VLC
        )
        stopBackgroundPlayback()
        return snapshot
    }

    internal fun stopBackgroundPlayback() {
        desiredPlaying = false
        wakeLockHelper.release()
        abandonAudioFocusAndUnregisterNoisy()
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.media = null }
        closeActivePfd()
        VideoBackgroundSessionBridge.markRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
    }

    private fun updateNotification() {
        runCatching {
            notificationManager.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val current = queue.getOrNull(currentIndex)
        val title = current?.title ?: getString(R.string.app_name)
        val subtitle = current?.folderName ?: getString(R.string.video_bg_play_started)

        val reopenIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            801,
            reopenIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val prevPending = serviceActionPendingIntent(ACTION_PREVIOUS, 802)
        val playPausePending = serviceActionPendingIntent(ACTION_PLAY_PAUSE, 803)
        val nextPending = serviceActionPendingIntent(ACTION_NEXT, 804)
        val closePending = serviceActionPendingIntent(ACTION_CLOSE, 805)

        val isCurrentlyPlaying = desiredPlaying || runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
        val playPauseIcon = if (isCurrentlyPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseLabel = getString(
            if (isCurrentlyPlaying) R.string.video_player_pause_desc else R.string.video_player_play_desc
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentPendingIntent)
            .setOngoing(isCurrentlyPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, getString(R.string.video_player_previous_desc), prevPending)
            .addAction(playPauseIcon, playPauseLabel, playPausePending)
            .addAction(android.R.drawable.ic_media_next, getString(R.string.video_player_next_desc), nextPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.video_player_bg_close_action), closePending)
            .build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, VlcBackgroundPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.video_quick_background),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun requestAudioFocusAndRegisterNoisy() {
        if (!noisyReceiverRegistered) {
            runCatching {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    registerReceiver(noisyReceiver, filter)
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
        audioFocusRequest?.let { req -> runCatching { audioManager.requestAudioFocus(req) } }
    }

    private fun abandonAudioFocusAndUnregisterNoisy() {
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        audioFocusRequest?.let { req -> runCatching { audioManager.abandonAudioFocusRequest(req) } }
    }

    private fun closeActivePfd() {
        val pfd = activePfd
        activePfd = null
        if (pfd != null) {
            runCatching { pfd.close() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!desiredPlaying || queue.isEmpty()) {
            stopBackgroundPlayback()
        }
    }

    override fun onDestroy() {
        wakeLockHelper.release()
        VideoBackgroundSessionBridge.markRunning(false)
        if (VideoBackgroundSessionBridge.activeVlcServiceRef === this) {
            VideoBackgroundSessionBridge.activeVlcServiceRef = null
        }
        serviceScope.cancel()
        abandonAudioFocusAndUnregisterNoisy()
        runCatching { mediaPlayer?.setEventListener(null) }
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.media = null }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        closeActivePfd()
        runCatching { libVLC?.release() }
        libVLC = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "pulse_video_background_vlc"
        private const val NOTIFICATION_ID = 7042

        const val ACTION_START = "com.pulse.player.ACTION_START_VLC_BACKGROUND_VIDEO"
        const val ACTION_PLAY_PAUSE = "com.pulse.player.ACTION_VLC_BG_PLAY_PAUSE"
        const val ACTION_PREVIOUS = "com.pulse.player.ACTION_VLC_BG_PREVIOUS"
        const val ACTION_NEXT = "com.pulse.player.ACTION_VLC_BG_NEXT"
        const val ACTION_CLOSE = "com.pulse.player.ACTION_VLC_BG_CLOSE"
    }
}

package com.pulse.player.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.pulse.player.MainActivity
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.security.MediaSessionTrustPolicy
import com.pulse.player.security.UrlValidator
import com.pulse.player.ui.videos.player.engine.EngineType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BackgroundVideoHandoff(
    val queue: List<Video>,
    val currentIndex: Int,
    val positionMs: Long,
    val playbackSpeed: Float,
    val isMuted: Boolean,
    val repeatMode: VideoRepeatMode,
    val playWhenReady: Boolean,
    val engineType: EngineType = EngineType.EXO,
    val allowInsecureStreams: Boolean = false
)

data class BackgroundVideoResumeSnapshot(
    val queue: List<Video>,
    val currentVideoId: Long,
    val currentIndex: Int,
    val positionMs: Long,
    val isPlaying: Boolean,
    val engineType: EngineType = EngineType.EXO
)

/**
 * In-process handoff bridge between [VideoPlayerScreen] and [VideoBackgroundPlaybackService].
 * Allows instant transition to audio-only background playback and seamless surface restoration
 * at the exact current position when the user returns to the app.
 */
object VideoBackgroundSessionBridge {
    const val EXTRA_RESUME_VIDEO_PLAYER = "com.pulse.player.EXTRA_RESUME_VIDEO_PLAYER"
    const val ACTION_START_BACKGROUND_VIDEO = "com.pulse.player.ACTION_START_BACKGROUND_VIDEO"
    const val ACTION_CLOSE_BACKGROUND_VIDEO = "com.pulse.player.ACTION_CLOSE_BACKGROUND_VIDEO"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Volatile
    internal var pendingHandoff: BackgroundVideoHandoff? = null

    @Volatile
    internal var activeServiceRef: VideoBackgroundPlaybackService? = null

    @Volatile
    internal var activeVlcServiceRef: VlcBackgroundPlaybackService? = null

    fun startBackgroundPlayback(context: Context, handoff: BackgroundVideoHandoff): Boolean {
        pendingHandoff = handoff
        val appContext = context.applicationContext
        val intent = if (handoff.engineType == EngineType.VLC) {
            activeServiceRef?.stopBackgroundPlayback()
            Intent(appContext, VlcBackgroundPlaybackService::class.java).apply {
                action = VlcBackgroundPlaybackService.ACTION_START
            }
        } else {
            activeVlcServiceRef?.stopBackgroundPlayback()
            Intent(appContext, VideoBackgroundPlaybackService::class.java).apply {
                action = ACTION_START_BACKGROUND_VIDEO
            }
        }
        return runCatching {
            ContextCompat.startForegroundService(appContext, intent)
            true
        }.getOrElse {
            pendingHandoff = null
            _isRunning.value = false
            false
        }
    }

    /**
     * Captures the exact playback position/index from the running background service and stops it
     * so [VideoPlayerScreen] can seamlessly restore the video surface at the exact position.
     */
    fun consumeActiveSessionSnapshot(): BackgroundVideoResumeSnapshot? {
        val vlcService = activeVlcServiceRef
        if (vlcService != null) {
            val snapshot = vlcService.captureSnapshotAndStop()
            _isRunning.value = false
            return snapshot
        }
        val service = activeServiceRef ?: return null
        val snapshot = service.captureSnapshotAndStop()
        _isRunning.value = false
        return snapshot
    }

    fun stopIfRunning() {
        activeServiceRef?.stopBackgroundPlayback()
        activeVlcServiceRef?.stopBackgroundPlayback()
        _isRunning.value = false
    }

    internal fun markRunning(running: Boolean) {
        _isRunning.value = running
    }
}

/**
 * Dedicated Media3 [MediaSessionService] for audio-only background playback of videos.
 * Disables the video track renderer so sound keeps playing efficiently when the app is minimized
 * or the screen is off, exposing Play/Pause, Previous, Next, and Close controls in the notification.
 */
class VideoBackgroundPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var playerListener: Player.Listener? = null
    private var currentQueue: List<Video> = emptyList()
    private val wakeLockHelper by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackWakeLockHelper(this, "pulseplayer:video_bg_exo")
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        VideoBackgroundSessionBridge.activeServiceRef = this

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                // Audio-only: disable video track decoding while running in background
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
            }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                wakeLockHelper.setPlaying(
                    isPlaying = isPlaying,
                    scope = serviceScope,
                    isStillPlaying = { exoPlayer?.isPlaying == true }
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    wakeLockHelper.release()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                wakeLockHelper.release()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (player.isPlaying) {
                    wakeLockHelper.refreshIfHeld()
                }
            }
        }
        playerListener = listener
        player.addListener(listener)
        exoPlayer = player

        val closeCommand = SessionCommand(VideoBackgroundSessionBridge.ACTION_CLOSE_BACKGROUND_VIDEO, Bundle.EMPTY)
        val closeButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(getString(R.string.video_player_bg_close_action))
            .setCustomIconResId(android.R.drawable.ic_menu_close_clear_cancel)
            .setSessionCommand(closeCommand)
            .build()

        val reopenIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            702,
            reopenIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                if (!isControllerTrusted(controller)) {
                    return MediaSession.ConnectionResult.reject()
                }
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(closeCommand)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == VideoBackgroundSessionBridge.ACTION_CLOSE_BACKGROUND_VIDEO) {
                    stopBackgroundPlayback()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setId("pulse_video_background_session")
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(callback)
            .setCustomLayout(listOf(closeButton))
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            VideoBackgroundSessionBridge.ACTION_CLOSE_BACKGROUND_VIDEO -> {
                stopBackgroundPlayback()
            }
            VideoBackgroundSessionBridge.ACTION_START_BACKGROUND_VIDEO -> {
                val handoff = VideoBackgroundSessionBridge.pendingHandoff
                VideoBackgroundSessionBridge.pendingHandoff = null
                if (handoff != null && handoff.queue.isNotEmpty()) {
                    applyHandoff(handoff)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun applyHandoff(handoff: BackgroundVideoHandoff) {
        val player = exoPlayer ?: return
        val allowedQueue = handoff.queue.filter { video ->
            UrlValidator.canExoOpenUri(
                uriString = video.contentUri,
                allowNetworkStream = video.isNetworkStream()
            )
        }
        if (allowedQueue.isEmpty()) {
            stopBackgroundPlayback()
            return
        }
        currentQueue = allowedQueue
        val mediaItems = allowedQueue.map { video ->
            MediaItem.Builder()
                .setMediaId(video.id.toString())
                .setUri(Uri.parse(video.contentUri))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(video.title)
                        .setSubtitle(video.folderName)
                        .build()
                )
                .build()
        }
        val targetVideoId = handoff.queue.getOrNull(handoff.currentIndex)?.id
        val safeIndex = targetVideoId
            ?.let { id -> allowedQueue.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: handoff.currentIndex.coerceIn(0, mediaItems.lastIndex)
        player.setMediaItems(mediaItems, safeIndex, handoff.positionMs.coerceAtLeast(0L))
        player.playbackParameters = PlaybackParameters(handoff.playbackSpeed.coerceIn(0.25f, 8.0f), 1.0f)
        player.volume = if (handoff.isMuted) 0f else 1f
        player.repeatMode = when (handoff.repeatMode) {
            VideoRepeatMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            VideoRepeatMode.REPEAT_ALL -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        player.shuffleModeEnabled = handoff.repeatMode == VideoRepeatMode.SHUFFLE
        player.playWhenReady = handoff.playWhenReady
        player.prepare()
        VideoBackgroundSessionBridge.markRunning(true)
    }

    internal fun captureSnapshotAndStop(): BackgroundVideoResumeSnapshot? {
        val player = exoPlayer ?: return null
        val queue = currentQueue
        if (queue.isEmpty()) {
            stopBackgroundPlayback()
            return null
        }
        val idx = player.currentMediaItemIndex.coerceIn(0, queue.lastIndex)
        val snapshot = BackgroundVideoResumeSnapshot(
            queue = queue,
            currentVideoId = queue[idx].id,
            currentIndex = idx,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying || player.playWhenReady
        )
        stopBackgroundPlayback()
        return snapshot
    }

    internal fun stopBackgroundPlayback() {
        wakeLockHelper.release()
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        VideoBackgroundSessionBridge.markRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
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

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopBackgroundPlayback()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        wakeLockHelper.release()
        VideoBackgroundSessionBridge.markRunning(false)
        if (VideoBackgroundSessionBridge.activeServiceRef === this) {
            VideoBackgroundSessionBridge.activeServiceRef = null
        }
        mediaSession?.run {
            playerListener?.let { player.removeListener(it) }
            playerListener = null
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }
}

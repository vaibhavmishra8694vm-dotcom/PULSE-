package com.pulse.player.ui.videos.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.core.content.ContextCompat
import com.pulse.player.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Android Picture-in-Picture (PiP) mode for [VideoPlayerScreen]:
 * - Tracks [isInPipMode] so the player hides all overlays inside the PiP window and restores them on return.
 * - Configures Play/Pause, Previous, and Next [RemoteAction] buttons.
 * - Supports automatic PiP on Home press via `setAutoEnterEnabled` (API 31+) and `onUserLeaveHint` fallback.
 */
object VideoPipController {

    const val ACTION_PIP_CONTROL = "com.pulse.player.ACTION_PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "extra_pip_control_type"
    const val CONTROL_PREVIOUS = 1
    const val CONTROL_PLAY_PAUSE = 2
    const val CONTROL_NEXT = 3

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    @Volatile
    private var isVideoPlayerActive: Boolean = false

    @Volatile
    private var isVideoPlaying: Boolean = false

    @Volatile
    private var videoWidth: Int = 16

    @Volatile
    private var videoHeight: Int = 9

    @Volatile
    private var onTogglePlayPause: (() -> Unit)? = null

    @Volatile
    private var onPrevious: (() -> Unit)? = null

    @Volatile
    private var onNext: (() -> Unit)? = null

    private var controlReceiver: BroadcastReceiver? = null

    fun onPipModeChanged(inPip: Boolean) {
        _isInPipMode.value = inPip
    }

    fun registerPlayerCallbacks(
        context: Context,
        onTogglePlayPause: () -> Unit,
        onPrevious: () -> Unit,
        onNext: () -> Unit
    ) {
        this.isVideoPlayerActive = true
        this.onTogglePlayPause = onTogglePlayPause
        this.onPrevious = onPrevious
        this.onNext = onNext

        if (controlReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != ACTION_PIP_CONTROL) return
                    when (intent.getIntExtra(EXTRA_CONTROL_TYPE, -1)) {
                        CONTROL_PREVIOUS -> this@VideoPipController.onPrevious?.invoke()
                        CONTROL_PLAY_PAUSE -> this@VideoPipController.onTogglePlayPause?.invoke()
                        CONTROL_NEXT -> this@VideoPipController.onNext?.invoke()
                    }
                }
            }
            controlReceiver = receiver
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                IntentFilter(ACTION_PIP_CONTROL),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    fun unregisterPlayerCallbacks(context: Context, activity: Activity?) {
        isVideoPlayerActive = false
        isVideoPlaying = false
        onTogglePlayPause = null
        onPrevious = null
        onNext = null

        controlReceiver?.let { receiver ->
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
        }
        controlReceiver = null

        // Disable auto-enter PiP once leaving the video player
        if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isPipSupported(activity)) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
                activity.setPictureInPictureParams(params)
            }
        }
    }

    fun updatePlaybackState(
        activity: Activity?,
        isPlaying: Boolean,
        width: Int,
        height: Int,
        autoEnterOnHome: Boolean
    ) {
        isVideoPlaying = isPlaying
        if (width > 0 && height > 0) {
            videoWidth = width
            videoHeight = height
        }
        if (activity != null && isPipSupported(activity)) {
            runCatching {
                activity.setPictureInPictureParams(
                    buildPipParams(
                        context = activity,
                        isPlaying = isPlaying,
                        width = videoWidth,
                        height = videoHeight,
                        autoEnter = autoEnterOnHome && isPlaying
                    )
                )
            }
        }
    }

    fun enterPipMode(activity: Activity?): Boolean {
        if (activity == null || !isPipSupported(activity)) return false
        return runCatching {
            val params = buildPipParams(
                context = activity,
                isPlaying = isVideoPlaying,
                width = videoWidth,
                height = videoHeight,
                autoEnter = isVideoPlaying
            )
            activity.enterPictureInPictureMode(params)
        }.getOrDefault(false)
    }

    fun onUserLeaveHint(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && isVideoPlayerActive && isVideoPlaying) {
            enterPipMode(activity)
        }
    }

    fun isPipSupported(context: Context): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun buildPipParams(
        context: Context,
        isPlaying: Boolean,
        width: Int,
        height: Int,
        autoEnter: Boolean
    ): PictureInPictureParams {
        val safeRatio = computeSafePipAspectRatio(width, height)
        val actions = listOf(
            createRemoteAction(
                context = context,
                requestCode = 901,
                controlType = CONTROL_PREVIOUS,
                iconRes = android.R.drawable.ic_media_previous,
                title = context.getString(R.string.video_player_previous_desc)
            ),
            createRemoteAction(
                context = context,
                requestCode = 902,
                controlType = CONTROL_PLAY_PAUSE,
                iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = context.getString(
                    if (isPlaying) R.string.video_player_pause_desc
                    else R.string.video_player_play_desc
                )
            ),
            createRemoteAction(
                context = context,
                requestCode = 903,
                controlType = CONTROL_NEXT,
                iconRes = android.R.drawable.ic_media_next,
                title = context.getString(R.string.video_player_next_desc)
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(safeRatio)
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun createRemoteAction(
        context: Context,
        requestCode: Int,
        controlType: Int,
        iconRes: Int,
        title: String
    ): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return RemoteAction(
            Icon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent
        )
    }

    /**
     * Android requires PiP aspect ratios between 1:2.39 and 2.39:1.
     */
    private fun computeSafePipAspectRatio(width: Int, height: Int): Rational {
        if (width <= 0 || height <= 0) return Rational(16, 9)
        val raw = width.toFloat() / height.toFloat()
        return when {
            raw > 2.35f -> Rational(235, 100)
            raw < 0.45f -> Rational(45, 100)
            else -> Rational(width, height)
        }
    }
}

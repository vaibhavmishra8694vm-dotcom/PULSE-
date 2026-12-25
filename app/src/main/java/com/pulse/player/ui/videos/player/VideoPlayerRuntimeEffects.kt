package com.pulse.player.ui.videos.player

import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pulse.player.domain.model.LONG_PRESS_REWIND_MIN_SEEK_GAP_MS
import com.pulse.player.domain.model.LongPressSeekDirection
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.calculateRewindStepPositionMs
import com.pulse.player.domain.model.computePositionToPersistMs
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.resolveAbRepeatJumpTargetMs
import com.pulse.player.domain.model.resolveLongPressSpeed
import com.pulse.player.domain.model.selectNextVideoIndex
import com.pulse.player.domain.model.selectPreviousVideoIndex
import com.pulse.player.domain.model.shouldMuteLongPressFastForward
import com.pulse.player.player.VideoBackgroundSessionBridge
import com.pulse.player.security.LocalPlaybackLog
import com.pulse.player.ui.videos.player.engine.EngineType
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun VideoPlayerRuntimeEffects(
    state: VideoPlayerState,
    availableVideoIds: Set<Long>,
    isInPipMode: Boolean
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = state.engine

    // Apply playback speed & mute changes cleanly to engine
    LaunchedEffect(engine, state.playbackSpeed) {
        engine.setSpeed(state.playbackSpeed)
    }
    LaunchedEffect(engine, state.isMuted) {
        engine.setMuted(state.isMuted)
    }
    LaunchedEffect(engine, state.aspectRatioMode) {
        engine.setAspectRatio(state.aspectRatioMode)
    }
    LaunchedEffect(engine, state.isMirrored) {
        engine.setMirrored(state.isMirrored)
    }
    LaunchedEffect(engine, state.videoPreferences.subtitleStyle) {
        // VLC rebuilds its native instance to apply subtitle typography; debounce slider drags.
        if (engine.engineType == EngineType.VLC) {
            delay(250L)
        }
        engine.setSubtitleStyle(state.videoPreferences.subtitleStyle)
    }
    LaunchedEffect(state.videoPreferences.recordPlaybackLog) {
        LocalPlaybackLog.setEnabled(state.videoPreferences.recordPlaybackLog)
    }

    // Lifecycle-aware position polling + AB Repeat loop enforcement:
    // Zero background ticking when STOPPED, and no continuous ticks when controls are hidden and AB repeat is off.
    LaunchedEffect(
        lifecycleOwner,
        engine,
        state.isPlaying,
        state.controlsVisible,
        state.abRepeatState
    ) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val shouldContinuouslyPoll =
                state.isPlaying && (state.controlsVisible || state.abRepeatState.isLooping)
            while (isActive) {
                val pos = engine.currentPositionMs
                val dur = engine.durationMs
                val settlingSeek = state.isSettlingSeek(pos)
                if (!state.isSeekBarDragging &&
                    state.activeLongPressDirection != LongPressSeekDirection.REWIND &&
                    !settlingSeek
                ) {
                    state.positionMs = pos
                }
                if (dur > 0L) {
                    state.durationMs = dur
                }
                if (!settlingSeek) {
                    val jumpTarget = resolveAbRepeatJumpTargetMs(state.abRepeatState, pos)
                    if (jumpTarget != null && state.isPlaying) {
                        engine.seekTo(jumpTarget)
                        state.recordSeekTarget(jumpTarget)
                    }
                }
                if (!shouldContinuouslyPoll) break
                delay(if (state.abRepeatState.isLooping) 120L else 250L)
            }
        }
    }

    // Track last known good position every ~500 ms while playing (even when controls are hidden)
    LaunchedEffect(lifecycleOwner, engine, state.isPlaying, state.currentVideo?.id) {
        if (!state.isPlaying) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val pos = engine.currentPositionMs
                if (pos > 0L) {
                    state.lastKnownGoodPositionMs = pos
                }
                delay(500L)
            }
        }
    }

    // Persist watch progress to Room video_progress every 5 seconds while playing (local videos only, when enabled)
    LaunchedEffect(
        engine,
        state.isPlaying,
        state.currentVideo?.id,
        state.videoPreferences.rememberPlaybackPosition
    ) {
        val currentVid = state.currentVideo ?: return@LaunchedEffect
        if (!state.isPlaying || !state.videoPreferences.rememberPlaybackPosition || currentVid.isNetworkStream()) {
            return@LaunchedEffect
        }
        while (isActive) {
            delay(PROGRESS_SAVE_INTERVAL_MS)
            val pos = engine.currentPositionMs
            val dur = engine.durationMs.takeIf { it > 0L } ?: currentVid.durationMs
            val toPersist = computePositionToPersistMs(pos, dur)
            runCatching { state.onSaveWatchProgress(currentVid.id, toPersist) }
        }
    }

    // React if active local video is deleted or moved to trash (network streams are exempt)
    LaunchedEffect(availableVideoIds) {
        if (availableVideoIds.isEmpty()) return@LaunchedEffect
        val active = state.currentVideo ?: return@LaunchedEffect
        if (active.isNetworkStream()) return@LaunchedEffect
        if (active.id !in availableVideoIds) {
            val remaining = state.queue.filter { it.id in availableVideoIds }
            if (remaining.isEmpty()) {
                state.onBack()
            } else {
                val nextIdx = state.currentIndex.coerceIn(0, remaining.lastIndex)
                state.queue = remaining
                state.currentIndex = nextIdx
            }
        }
    }

    // Auto-hide unlocked controls after 3 seconds while playing
    LaunchedEffect(
        state.controlsVisible,
        state.isPlaying,
        state.isLocked,
        state.isSeekBarDragging,
        state.activeSheet,
        state.showEqualizerOverlay,
        state.interactionNonce
    ) {
        if (
            state.controlsVisible &&
            state.isPlaying &&
            !state.isLocked &&
            !state.isSeekBarDragging &&
            state.activeSheet == ActivePlayerSheet.NONE &&
            !state.showEqualizerOverlay
        ) {
            delay(CONTROLS_AUTO_HIDE_MS)
            state.controlsVisible = false
        }
    }

    // Auto-hide single unlock button in locked mode after 3 seconds
    LaunchedEffect(state.isLocked, state.showUnlockButton) {
        if (state.isLocked && state.showUnlockButton) {
            delay(CONTROLS_AUTO_HIDE_MS)
            state.showUnlockButton = false
        }
    }

    // Auto-dismiss transient gesture feedback HUD after 1.1s
    LaunchedEffect(state.feedbackNonce, state.isActivelyDraggingGesture) {
        if (!state.isActivelyDraggingGesture && state.gestureFeedback != null) {
            delay(1_100L)
            state.gestureFeedback = null
        }
    }

    // Long-press fast-forward (right half) and adaptive smooth rewind (left half)
    LaunchedEffect(state.activeLongPressDirection, engine) {
        val direction = state.activeLongPressDirection ?: return@LaunchedEffect
        val startedAtMs = SystemClock.elapsedRealtime()
        when (direction) {
            LongPressSeekDirection.FAST_FORWARD -> {
                try {
                    var appliedSpeed = resolveLongPressSpeed(
                        configuredMaxSpeed = state.configuredLongPressSpeed,
                        rampUpEnabled = state.longPressRampUp,
                        heldDurationMs = 0L
                    )
                    state.onPauseMusicPlayer()
                    engine.setMuted(state.isMuted || shouldMuteLongPressFastForward(appliedSpeed))
                    engine.setSpeed(appliedSpeed)
                    engine.play()
                    state.gestureFeedback = VideoGestureFeedback.LongPressFastForward(appliedSpeed)
                    while (isActive) {
                        delay(150L)
                        val heldMs = SystemClock.elapsedRealtime() - startedAtMs
                        val targetSpeed = resolveLongPressSpeed(
                            configuredMaxSpeed = state.configuredLongPressSpeed,
                            rampUpEnabled = state.longPressRampUp,
                            heldDurationMs = heldMs
                        )
                        if (targetSpeed != appliedSpeed) {
                            appliedSpeed = targetSpeed
                            engine.setMuted(state.isMuted || shouldMuteLongPressFastForward(appliedSpeed))
                            engine.setSpeed(appliedSpeed)
                            state.gestureFeedback = VideoGestureFeedback.LongPressFastForward(appliedSpeed)
                        }
                    }
                } finally {
                    engine.setMuted(state.isMuted)
                    engine.setSpeed(state.preLongPressSpeed)
                }
            }

            LongPressSeekDirection.REWIND -> {
                var rewindPosMs = engine.currentPositionMs.coerceAtLeast(0L)
                state.lastLongPressRewindPosMs = rewindPosMs
                engine.pause()
                engine.setMuted(true)
                engine.setFastSeekMode(true)
                try {
                    var lastTickMs = SystemClock.elapsedRealtime()
                    while (isActive && rewindPosMs > 0L) {
                        val loopStartMs = SystemClock.elapsedRealtime()
                        val initialTargetSpeed = resolveLongPressSpeed(
                            configuredMaxSpeed = state.configuredLongPressSpeed,
                            rampUpEnabled = state.longPressRampUp,
                            heldDurationMs = loopStartMs - startedAtMs
                        )
                        state.gestureFeedback = VideoGestureFeedback.LongPressRewind(initialTargetSpeed)

                        val elapsedSinceLastTick = (loopStartMs - lastTickMs).coerceAtLeast(0L)
                        if (elapsedSinceLastTick < LONG_PRESS_REWIND_MIN_SEEK_GAP_MS) {
                            delay(LONG_PRESS_REWIND_MIN_SEEK_GAP_MS - elapsedSinceLastTick)
                        }
                        if (!isActive) break

                        val seekStartMs = SystemClock.elapsedRealtime()
                        val realElapsedMs = (seekStartMs - lastTickMs).coerceAtLeast(1L)
                        lastTickMs = seekStartMs

                        val targetSpeed = resolveLongPressSpeed(
                            configuredMaxSpeed = state.configuredLongPressSpeed,
                            rampUpEnabled = state.longPressRampUp,
                            heldDurationMs = seekStartMs - startedAtMs
                        )
                        state.gestureFeedback = VideoGestureFeedback.LongPressRewind(targetSpeed)

                        val nextPos = calculateRewindStepPositionMs(
                            currentPositionMs = rewindPosMs,
                            speedMultiplier = targetSpeed,
                            stepIntervalMs = realElapsedMs
                        )
                        rewindPosMs = nextPos
                        state.lastLongPressRewindPosMs = nextPos
                        state.positionMs = nextPos

                        // Issue one seek and await completion before issuing the next (never queue seeks)
                        engine.seekToAndAwaitComplete(nextPos)

                        if (nextPos <= 0L) {
                            break
                        }
                    }
                } finally {
                    engine.setFastSeekMode(false)
                    engine.setMuted(state.isMuted)
                    engine.setSpeed(state.preLongPressSpeed)
                }
            }
        }
    }

    // Immersive fullscreen system bars + restore orientation & brightness on exit
    DisposableEffect(state.activity) {
        val act = state.activity
        val window = act?.window
        val initialOrientation = act?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val initialBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            if (state.rememberBrightness && state.videoPreferences.savedBrightness in 0.01f..1f) {
                val attrs = window.attributes
                attrs.screenBrightness = state.videoPreferences.savedBrightness
                window.attributes = attrs
            }
        }

        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = initialBrightness
                window.attributes = attrs
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            act?.requestedOrientation = initialOrientation
        }
    }

    // Re-hide status & navigation bars cleanly whenever controls hide or sheets/overlays close
    LaunchedEffect(
        state.activity,
        state.controlsVisible,
        state.activeSheet,
        state.showEqualizerOverlay,
        isInPipMode
    ) {
        val window = state.activity?.window ?: return@LaunchedEffect
        if (!isInPipMode && !state.showEqualizerOverlay) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Keep screen on ONLY while video is actively playing
    DisposableEffect(state.activity, state.isPlaying) {
        val window = state.activity?.window
        if (window != null) {
            if (state.isPlaying) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Orientation mode control
    LaunchedEffect(
        state.activity,
        state.orientationMode,
        state.videoWidth,
        state.videoHeight,
        state.currentVideo?.id
    ) {
        val act = state.activity ?: return@LaunchedEffect
        val w = if (state.videoWidth > 0) state.videoWidth else state.currentVideo?.width ?: 0
        val h = if (state.videoHeight > 0) state.videoHeight else state.currentVideo?.height ?: 0
        act.requestedOrientation = when (state.orientationMode) {
            VideoOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            VideoOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            VideoOrientationMode.AUTO -> {
                if (w > 0 && h > 0 && w > h) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Register PiP RemoteAction callbacks & update auto-enter state
    DisposableEffect(state.context, state.activity, engine) {
        VideoPipController.registerPlayerCallbacks(
            context = state.context,
            onTogglePlayPause = { state.handleTogglePlayPause() },
            onPrevious = {
                val prevIdx = selectPreviousVideoIndex(state.currentIndex, state.queue.size, state.repeatMode)
                if (prevIdx != null) {
                    state.navigateToIndex(prevIdx)
                } else {
                    engine.seekTo(0L)
                }
            },
            onNext = {
                val nextIdx = selectNextVideoIndex(
                    currentIndex = state.currentIndex,
                    queueSize = state.queue.size,
                    repeatMode = state.repeatMode,
                    autoPlayNext = state.autoPlayNext,
                    isManualNext = true
                )
                if (nextIdx != null) {
                    state.navigateToIndex(nextIdx)
                }
            }
        )
        onDispose {
            VideoPipController.unregisterPlayerCallbacks(state.context, state.activity)
        }
    }

    LaunchedEffect(
        state.activity,
        state.isPlaying,
        state.videoWidth,
        state.videoHeight,
        state.isHandingOffToBackground
    ) {
        VideoPipController.updatePlaybackState(
            activity = state.activity,
            isPlaying = state.isPlaying,
            width = state.videoWidth,
            height = state.videoHeight,
            autoEnterOnHome = !state.isHandingOffToBackground
        )
    }

    // Lifecycle observer: restore from background service on ON_RESUME; pause on ON_STOP when not handing off
    DisposableEffect(lifecycleOwner, engine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    state.isHandingOffToBackground = false
                    val snapshot = VideoBackgroundSessionBridge.consumeActiveSessionSnapshot()
                    if (snapshot != null && snapshot.queue.isNotEmpty()) {
                        state.queue = snapshot.queue
                        state.currentIndex = snapshot.currentIndex.coerceIn(0, snapshot.queue.lastIndex)
                        if (snapshot.engineType != state.activeEngineType) {
                            state.replaceEngineInstance(snapshot.engineType)
                        }
                        state.attemptedEnginesForCurrentVideo = setOf(state.activeEngineType)
                        state.pendingReloadPosMs = snapshot.positionMs
                        state.pendingReloadPlayWhenReady = snapshot.isPlaying
                        state.mediaReloadNonce++
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    state.handleLongPressEnd()
                    state.isSeekBarDragging = false
                    if (state.gestureFeedback is VideoGestureFeedback.Seek) {
                        state.gestureFeedback = null
                    }
                    if (!state.isHandingOffToBackground) {
                        state.saveCurrentProgressNow()
                        engine.pause()
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

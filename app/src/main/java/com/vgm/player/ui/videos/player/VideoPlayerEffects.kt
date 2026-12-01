package com.vgm.player.ui.videos.player

import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.material3.SnackbarDuration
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
import com.vgm.player.R
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.LONG_PRESS_REWIND_STEP_INTERVAL_MS
import com.vgm.player.domain.model.LongPressSeekDirection
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.StreamUrlValidationError
import com.vgm.player.domain.model.StreamUrlValidationResult
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.calculateRewindStepPositionMs
import com.vgm.player.domain.model.computePositionToPersistMs
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.domain.model.isNetworkStream
import com.vgm.player.domain.model.resolveAbRepeatJumpTargetMs
import com.vgm.player.domain.model.resolveLongPressSpeed
import com.vgm.player.domain.model.resolveResumePositionMs
import com.vgm.player.domain.model.selectNextVideoIndex
import com.vgm.player.domain.model.selectPreviousVideoIndex
import com.vgm.player.player.VideoBackgroundSessionBridge
import com.vgm.player.security.UrlValidator
import com.vgm.player.ui.videos.player.engine.EngineType
import com.vgm.player.ui.videos.player.engine.SubtitleFileHelper
import com.vgm.player.ui.videos.player.engine.VideoEngineEvent
import com.vgm.player.ui.videos.player.engine.VideoEngineFactory
import com.vgm.player.ui.videos.player.engine.VideoPlaybackState
import com.vgm.player.ui.videos.player.engine.decideFallbackEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun VideoPlayerEffects(
    state: VideoPlayerState,
    availableVideoIds: Set<Long>,
    appSettings: AppSettings,
    isInPipMode: Boolean
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = state.engine

    // Bind hardware Equalizer & BassBoost lazily only when EQ is enabled (or already initialized)
    LaunchedEffect(
        engine,
        state.videoAudioSessionId,
        appSettings.equalizerEnabled,
        appSettings.equalizerBandsMb,
        appSettings.bassBoostStrength
    ) {
        val sessionId = state.videoAudioSessionId
        if (appSettings.equalizerEnabled && sessionId != null && sessionId > 0) {
            state.videoDspController.bindToAudioSession(sessionId)
            state.videoDspController.updateSettings(
                enabled = true,
                bandLevelsMb = appSettings.equalizerBandsMb.toIntArray(),
                bassBoostStrength = appSettings.bassBoostStrength
            )
        } else if (state.isDspInitialized) {
            state.videoDspController.release()
        }
        engine.applyEqualizer(
            enabled = appSettings.equalizerEnabled,
            bandLevelsMb = appSettings.equalizerBandsMb,
            bassBoostStrength = appSettings.bassBoostStrength
        )
    }

    // Release active VideoEngine, DSP, sleep timer, and Activity reference cleanly on screen exit
    DisposableEffect(Unit) {
        onDispose {
            state.saveCurrentProgressNow()
            runCatching { state.engine.release() }
            state.releaseNonEngineResources()
        }
    }

    // Collect engine StateFlow snapshots into Compose UI state
    LaunchedEffect(engine) {
        engine.state.collect { engineState ->
            state.isPlaying = engineState.isPlaying
            state.isBuffering = engineState.playbackState == VideoPlaybackState.BUFFERING
            state.isSeekable = engineState.isSeekable
            if (engineState.playbackState == VideoPlaybackState.READY ||
                engineState.playbackState == VideoPlaybackState.BUFFERING
            ) {
                state.streamErrorMessage = null
                state.isStreamOfflineError = false
            }
            if (engineState.durationMs > 0L) {
                state.durationMs = engineState.durationMs
            } else if (state.isNetworkStream) {
                state.durationMs = 0L
            }
            if (engineState.videoSize.width > 0 && engineState.videoSize.height > 0) {
                state.videoWidth = engineState.videoSize.width
                state.videoHeight = engineState.videoSize.height
            }
            state.audioTracks = engineState.audioTracks
            state.subtitleTracks = engineState.subtitleTracks
            state.videoAudioSessionId = engineState.audioSessionId
        }
    }

    // Collect engine one-shot events (state changes, fallback recommendations, end-of-media, errors)
    LaunchedEffect(engine) {
        engine.events.collect { event ->
            when (event) {
                is VideoEngineEvent.StateChanged -> {
                    if (event.playbackState == VideoPlaybackState.READY) {
                        if (state.lastWorkingEngine != state.activeEngineType) {
                            state.lastWorkingEngine = state.activeEngineType
                            state.persistTrackPrefsNow()
                        }
                    }
                    if (!event.isPlaying && event.playbackState != VideoPlaybackState.ENDED) {
                        state.saveCurrentProgressNow()
                    }
                }

                is VideoEngineEvent.FallbackRecommended -> {
                    val fallbackTarget = decideFallbackEngine(
                        preference = state.videoPreferences.enginePreference,
                        currentEngine = state.activeEngineType,
                        attemptedEnginesForVideo = state.attemptedEnginesForCurrentVideo,
                        reason = event.reason,
                        isVlcAvailable = VideoEngineFactory.isEngineAvailable(EngineType.VLC)
                    )
                    if (fallbackTarget != null) {
                        state.attemptedEnginesForCurrentVideo =
                            state.attemptedEnginesForCurrentVideo + state.activeEngineType + fallbackTarget
                        state.switchEngine(
                            targetType = fallbackTarget,
                            preservePosition = true,
                            showSwitchedToast = true,
                            isManualSwitch = false
                        )
                    }
                }

                VideoEngineEvent.Ended -> {
                    val finishedVideo = state.currentVideo
                    if (finishedVideo != null) {
                        state.saveCurrentProgressNow(explicitVideoId = finishedVideo.id, explicitPos = 0L)
                    }
                    if (state.sleepTimerState.mode == SleepTimerMode.END_OF_TRACK) {
                        if (state.isSleepTimerInitialized) state.sleepTimerManager.cancel()
                        state.controlsVisible = true
                        state.showTransientFeedback(
                            VideoGestureFeedback.StatusBadge(
                                state.context.getString(R.string.video_timer_expired)
                            )
                        )
                        return@collect
                    }
                    val nextIdx = selectNextVideoIndex(
                        currentIndex = state.currentIndex,
                        queueSize = state.queue.size,
                        repeatMode = state.repeatMode,
                        autoPlayNext = state.autoPlayNext,
                        isManualNext = false
                    )
                    when {
                        nextIdx == null -> state.controlsVisible = true
                        nextIdx == state.currentIndex -> {
                            engine.seekTo(0L)
                            engine.play()
                        }
                        else -> {
                            state.abRepeatState = AbRepeatState()
                            state.currentIndex = nextIdx
                        }
                    }
                }

                is VideoEngineEvent.Error -> {
                    val activeVideo = state.currentVideo
                    val isStream = activeVideo?.isNetworkStream() == true
                    if (isStream && !isDeviceOnline(state.context)) {
                        state.isBuffering = false
                        state.isStreamOfflineError = true
                        state.streamErrorMessage = state.context.getString(R.string.videos_network_offline_body)
                        state.controlsVisible = true
                        return@collect
                    }

                    val fallbackTarget = decideFallbackEngine(
                        preference = state.videoPreferences.enginePreference,
                        currentEngine = state.activeEngineType,
                        attemptedEnginesForVideo = state.attemptedEnginesForCurrentVideo,
                        reason = event.error.fallbackReason,
                        isVlcAvailable = VideoEngineFactory.isEngineAvailable(EngineType.VLC)
                    )
                    if (fallbackTarget != null) {
                        state.attemptedEnginesForCurrentVideo =
                            state.attemptedEnginesForCurrentVideo + state.activeEngineType + fallbackTarget
                        state.switchEngine(
                            targetType = fallbackTarget,
                            preservePosition = !isStream,
                            showSwitchedToast = true,
                            isManualSwitch = false
                        )
                        return@collect
                    }

                    state.isBuffering = false
                    if (isStream) {
                        state.isStreamOfflineError = !isDeviceOnline(state.context)
                        state.streamErrorMessage = event.error.message.ifBlank {
                            state.context.getString(R.string.videos_network_stream_error_title)
                        }
                        state.controlsVisible = true
                        return@collect
                    }

                    val brokenVideo = activeVideo ?: return@collect
                    val updatedFailed = state.failedVideoIds + brokenVideo.id
                    state.failedVideoIds = updatedFailed

                    val candidateNext = findNextNonFailedIndex(
                        currentIndex = state.currentIndex,
                        queue = state.queue,
                        failedIds = updatedFailed,
                        repeatMode = state.repeatMode
                    )

                    state.coroutineScope.launch {
                        state.snackbarHostState.currentSnackbarData?.dismiss()
                        val msgRes = if (candidateNext != null) {
                            R.string.video_player_error_skip
                        } else {
                            R.string.video_player_error_stop
                        }
                        state.snackbarHostState.showSnackbar(
                            message = state.context.getString(msgRes, brokenVideo.title),
                            duration = SnackbarDuration.Short
                        )
                    }

                    if (candidateNext != null) {
                        state.abRepeatState = AbRepeatState()
                        state.currentIndex = candidateNext
                    } else {
                        state.controlsVisible = true
                    }
                }

                is VideoEngineEvent.TracksChanged,
                is VideoEngineEvent.VideoSizeChanged -> Unit
            }
        }
    }

    // Pause music player & consume any active background-video session on enter
    LaunchedEffect(Unit) {
        state.onPauseMusicPlayer()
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

    // Load media + per-video engine resolution + track/subtitle prefs + companion subtitle auto-discovery
    // Keyed only on video id & mediaReloadNonce so swapping state.engine in-place does not double-prepare.
    LaunchedEffect(state.currentVideo?.id, state.mediaReloadNonce) {
        val video = state.currentVideo ?: return@LaunchedEffect
        val isStream = video.isNetworkStream()
        state.streamErrorMessage = null
        state.isStreamOfflineError = false
        state.onPauseMusicPlayer()
        state.durationMs = video.durationMs
        state.videoWidth = video.width
        state.videoHeight = video.height

        if (isStream) {
            val streamValidation = UrlValidator.validate(
                rawInput = video.contentUri,
                allowInsecureHttp = state.videoPreferences.allowInsecureHttpStreams,
                allowEmbeddedCredentials = true
            )
            if (streamValidation is StreamUrlValidationResult.Invalid) {
                state.isBuffering = false
                state.isStreamOfflineError = false
                state.streamErrorMessage = when (streamValidation.error) {
                    StreamUrlValidationError.INSECURE_HTTP_BLOCKED ->
                        state.context.getString(R.string.videos_network_error_http_blocked)
                    StreamUrlValidationError.TOO_LONG ->
                        state.context.getString(R.string.videos_network_error_too_long)
                    else ->
                        state.context.getString(R.string.videos_network_error_malformed)
                }
                state.controlsVisible = true
                return@LaunchedEffect
            }
            if (!isDeviceOnline(state.context)) {
                state.isBuffering = false
                state.isStreamOfflineError = true
                state.streamErrorMessage = state.context.getString(R.string.videos_network_offline_body)
                state.controlsVisible = true
                return@LaunchedEffect
            }
        }

        if (!isStream) {
            state.onMarkVideoSeen(video.id)
        }

        val reloadPos = state.pendingReloadPosMs
        val isReload = reloadPos != null
        val startPositionMs: Long
        val shouldPlay: Boolean

        if (isReload) {
            startPositionMs = if (isStream) 0L else reloadPos!!.coerceAtLeast(0L)
            shouldPlay = state.pendingReloadPlayWhenReady
            state.pendingReloadPosMs = null
        } else if (isStream) {
            state.abRepeatState = AbRepeatState()
            state.subtitleDisabled = false
            state.selectedSubtitleKey = null
            state.subtitleDelayMs = 0L
            state.selectedAudioKey = null
            state.audioDelayMs = 0L
            state.externalSubtitleUri = null
            state.lastWorkingEngine = null

            val manualOverride = state.manualEngineOverrideForVideoId?.takeIf { it.first == video.id }?.second
            val desiredEngine = manualOverride ?: VideoEngineFactory.resolveForVideo(
                preference = state.videoPreferences.enginePreference,
                displayName = video.displayName,
                filePath = video.filePath,
                contentUri = video.contentUri,
                rememberedEngine = null
            )
            state.attemptedEnginesForCurrentVideo = setOf(desiredEngine)
            if (desiredEngine != state.activeEngineType) {
                state.replaceEngineInstance(desiredEngine)
            }
            startPositionMs = 0L
            shouldPlay = true
        } else {
            state.onRecordVideoPlayed(video.id)
            state.abRepeatState = AbRepeatState()
            val savedPrefs = runCatching { state.onLoadTrackPrefs(video.id) }.getOrNull()
            state.subtitleDisabled = savedPrefs?.subtitleDisabled ?: false
            state.selectedSubtitleKey = savedPrefs?.subtitleTrackKey
            state.subtitleDelayMs = savedPrefs?.subtitleDelayMs ?: 0L
            state.selectedAudioKey = savedPrefs?.audioTrackKey
            state.audioDelayMs = savedPrefs?.audioDelayMs ?: 0L

            val rememberedEngine = EngineType.fromKey(savedPrefs?.lastWorkingEngine)
            state.lastWorkingEngine = rememberedEngine
            val manualOverride = state.manualEngineOverrideForVideoId?.takeIf { it.first == video.id }?.second
            val desiredEngine = manualOverride ?: VideoEngineFactory.resolveForVideo(
                preference = state.videoPreferences.enginePreference,
                displayName = video.displayName,
                filePath = video.filePath,
                contentUri = video.contentUri,
                rememberedEngine = rememberedEngine
            )
            state.attemptedEnginesForCurrentVideo = setOf(desiredEngine)
            if (desiredEngine != state.activeEngineType) {
                state.replaceEngineInstance(desiredEngine)
            }

            var resolvedExtSub = savedPrefs?.externalSubtitleUri
            if (resolvedExtSub == null && !state.subtitleDisabled) {
                val companion = SubtitleFileHelper.findCompanionSubtitleUri(state.context, video)
                if (companion != null) {
                    resolvedExtSub = companion
                    state.selectedSubtitleKey = "external"
                    state.showTransientFeedback(
                        VideoGestureFeedback.StatusBadge(
                            state.context.getString(R.string.video_subtitles_autoloaded)
                        )
                    )
                }
            }
            state.externalSubtitleUri = resolvedExtSub

            if (state.videoPreferences.rememberPlaybackPosition) {
                val savedFromDb = runCatching { state.onLoadWatchProgress(video.id) }
                    .getOrDefault(video.watchedPositionMs)
                val resolved = resolveResumePositionMs(
                    savedPositionMs = savedFromDb,
                    durationMs = video.durationMs
                )
                startPositionMs = resolved
                if (resolved > 0L) {
                    state.showTransientFeedback(
                        VideoGestureFeedback.StatusBadge(
                            state.context.getString(
                                R.string.video_player_resumed_from,
                                formatVideoTimestamp(resolved)
                            )
                        )
                    )
                }
            } else {
                startPositionMs = 0L
            }
            shouldPlay = true
        }

        val activeEngine = state.engine
        state.positionMs = startPositionMs
        activeEngine.setAudioDelayMs(state.audioDelayMs, flushPipeline = false)
        activeEngine.setSubtitleDelayMs(state.subtitleDelayMs, reloadIfExternalActive = false)
        activeEngine.addExternalSubtitle(
            uri = state.externalSubtitleUri?.let(Uri::parse),
            videoId = video.id,
            reloadCurrentMedia = false
        )
        activeEngine.selectAudioTrack(state.selectedAudioKey)
        activeEngine.selectSubtitleTrack(state.subtitleDisabled, state.selectedSubtitleKey)
        activeEngine.setSpeed(state.playbackSpeed)
        activeEngine.setMuted(state.isMuted)
        activeEngine.setAspectRatio(state.aspectRatioMode)
        activeEngine.setMirrored(state.isMirrored)
        activeEngine.setSubtitleStyle(state.videoPreferences.subtitleStyle)
        activeEngine.applyEqualizer(
            enabled = appSettings.equalizerEnabled,
            bandLevelsMb = appSettings.equalizerBandsMb,
            bassBoostStrength = appSettings.bassBoostStrength
        )
        activeEngine.prepare(
            uri = Uri.parse(video.contentUri),
            startPositionMs = startPositionMs,
            playWhenReady = shouldPlay,
            mediaId = video.id.toString(),
            allowNetworkStream = isStream,
            allowInsecureHttp = state.videoPreferences.allowInsecureHttpStreams
        )
    }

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
        engine.setSubtitleStyle(state.videoPreferences.subtitleStyle)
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
                if (!state.isSeekBarDragging) {
                    state.positionMs = pos
                }
                if (dur > 0L) {
                    state.durationMs = dur
                }
                val jumpTarget = resolveAbRepeatJumpTargetMs(state.abRepeatState, pos)
                if (jumpTarget != null && state.isPlaying) {
                    engine.seekTo(jumpTarget)
                    state.positionMs = jumpTarget
                }
                if (!shouldContinuouslyPoll) break
                delay(if (state.abRepeatState.isLooping) 120L else 250L)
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

    // Long-press fast-forward (right half) and stepped rewind (left half)
    LaunchedEffect(state.activeLongPressDirection, engine) {
        val direction = state.activeLongPressDirection ?: return@LaunchedEffect
        val startedAtMs = SystemClock.elapsedRealtime()
        when (direction) {
            LongPressSeekDirection.FAST_FORWARD -> {
                var appliedSpeed = resolveLongPressSpeed(
                    configuredMaxSpeed = state.configuredLongPressSpeed,
                    rampUpEnabled = state.longPressRampUp,
                    heldDurationMs = 0L
                )
                state.onPauseMusicPlayer()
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
                        engine.setSpeed(appliedSpeed)
                        state.gestureFeedback = VideoGestureFeedback.LongPressFastForward(appliedSpeed)
                    }
                }
            }

            LongPressSeekDirection.REWIND -> {
                engine.pause()
                var rewindPosMs = engine.currentPositionMs
                while (isActive) {
                    val heldMs = SystemClock.elapsedRealtime() - startedAtMs
                    val targetSpeed = resolveLongPressSpeed(
                        configuredMaxSpeed = state.configuredLongPressSpeed,
                        rampUpEnabled = state.longPressRampUp,
                        heldDurationMs = heldMs
                    )
                    state.gestureFeedback = VideoGestureFeedback.LongPressRewind(targetSpeed)
                    val nextPos = calculateRewindStepPositionMs(
                        currentPositionMs = rewindPosMs,
                        speedMultiplier = targetSpeed,
                        stepIntervalMs = LONG_PRESS_REWIND_STEP_INTERVAL_MS
                    )
                    if (nextPos != rewindPosMs) {
                        rewindPosMs = nextPos
                        engine.seekTo(nextPos)
                        state.positionMs = nextPos
                    }
                    delay(LONG_PRESS_REWIND_STEP_INTERVAL_MS)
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
        if (
            !isInPipMode &&
            !state.showEqualizerOverlay &&
            (state.activeSheet == ActivePlayerSheet.NONE || state.activeSheet == ActivePlayerSheet.TOOLS_DRAWER)
        ) {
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

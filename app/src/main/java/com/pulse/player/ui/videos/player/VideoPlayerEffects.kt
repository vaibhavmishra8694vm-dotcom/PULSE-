package com.pulse.player.ui.videos.player

import android.net.Uri
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.pulse.player.R
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.domain.model.formatVideoTimestamp
import com.pulse.player.domain.model.isHttpsStreamUrl
import com.pulse.player.domain.model.isNetworkStream
import com.pulse.player.domain.model.resolveResumePositionMs
import com.pulse.player.domain.model.selectNextVideoIndex
import com.pulse.player.player.VideoBackgroundSessionBridge
import com.pulse.player.security.LocalPlaybackLog
import com.pulse.player.security.UrlValidator
import com.pulse.player.security.runCatchingCancellable
import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.SubtitleFileHelper
import com.pulse.player.ui.videos.player.engine.VideoEngineEvent
import com.pulse.player.ui.videos.player.engine.VideoEngineFactory
import com.pulse.player.ui.videos.player.engine.VideoPlaybackState
import com.pulse.player.ui.videos.player.engine.decideFallbackEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun VideoPlayerEffects(
    state: VideoPlayerState,
    availableVideoIds: Set<Long>,
    appSettings: AppSettings,
    isInPipMode: Boolean
) {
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

    // Release active VideoEngine, DSP, sleep timer, PiP, background snapshot, and Activity reference cleanly on exit
    DisposableEffect(state) {
        onDispose {
            state.saveCurrentProgressNow()
            if (!state.isHandingOffToBackground) {
                VideoBackgroundSessionBridge.consumeActiveSessionSnapshot()
                VideoPipController.updatePlaybackState(
                    activity = state.activity,
                    isPlaying = false,
                    width = 0,
                    height = 0,
                    autoEnterOnHome = false
                )
            }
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
                if (engineState.playbackState == VideoPlaybackState.READY) {
                    state.terminalErrorReason = null
                    state.terminalErrorVideoTitle = null
                    state.isEnded = false
                }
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
                    val isNonHttpsStream = state.currentVideo?.isNetworkStream() == true &&
                        !isHttpsStreamUrl(state.currentVideo?.contentUri)
                    val fallbackTarget = if (isNonHttpsStream) {
                        null
                    } else {
                        decideFallbackEngine(
                            preference = state.videoPreferences.enginePreference,
                            currentEngine = state.activeEngineType,
                            attemptedEnginesForVideo = state.attemptedEnginesForCurrentVideo,
                            reason = event.reason,
                            isVlcAvailable = VideoEngineFactory.isEngineAvailable(EngineType.VLC)
                        )
                    }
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
                    state.lastKnownGoodPositionMs = 0L
                    if (state.sleepTimerState.mode == SleepTimerMode.END_OF_TRACK) {
                        if (state.isSleepTimerInitialized) state.sleepTimerManager.cancel()
                        state.isEnded = true
                        state.isPlaying = false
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
                        nextIdx == null -> {
                            state.isEnded = true
                            state.isPlaying = false
                            state.controlsVisible = true
                            VideoPipController.updatePlaybackState(
                                activity = state.activity,
                                isPlaying = false,
                                width = state.videoWidth,
                                height = state.videoHeight,
                                autoEnterOnHome = false
                            )
                        }
                        nextIdx == state.currentIndex -> {
                            state.isEnded = false
                            state.recordSeekTarget(0L)
                            engine.restartFromStart()
                        }
                        else -> {
                            state.isEnded = false
                            state.abRepeatState = AbRepeatState()
                            state.currentIndex = nextIdx
                        }
                    }
                }

                is VideoEngineEvent.Error -> {
                    val activeVideo = state.currentVideo
                    val isStream = activeVideo?.isNetworkStream() == true
                    val isNonHttpsStream = isStream && !isHttpsStreamUrl(activeVideo?.contentUri)
                    if (isStream && !isDeviceOnline(state.context)) {
                        state.isBuffering = false
                        state.isStreamOfflineError = true
                        state.streamErrorMessage = state.context.getString(R.string.videos_network_offline_body)
                        state.controlsVisible = true
                        return@collect
                    }

                    val canSwitchEngine = VideoEngineFactory.isEngineAvailable(state.activeEngineType.other()) &&
                        !(state.activeEngineType.other() == EngineType.EXO && isNonHttpsStream)

                    val decision = state.errorRecoveryPolicy.onError(
                        currentEngine = state.activeEngineType,
                        lastKnownGoodPositionMs = if (isStream) 0L else state.lastKnownGoodPositionMs,
                        error = event.error,
                        isNonHttpsRemoteStream = isNonHttpsStream,
                        canSwitchToAlternateEngine = canSwitchEngine
                    )

                    when (decision) {
                        is RecoveryDecision.RetrySameEngine -> {
                            state.isBuffering = true
                            state.retryJob?.cancel()
                            state.retryJob = state.coroutineScope.launch {
                                delay(decision.delayMs)
                                val current = state.currentVideo ?: return@launch
                                if (current.id != activeVideo?.id || state.activeEngineType != decision.engine) {
                                    return@launch
                                }
                                LocalPlaybackLog.record(
                                    context = state.context,
                                    engine = decision.engine.name,
                                    event = "retry",
                                    positionMs = decision.positionMs,
                                    durationMs = state.durationMs,
                                    extension = LocalPlaybackLog.extractSafeExtension(current.contentUri.let(Uri::parse))
                                )
                                val activeEngine = state.engine
                                activeEngine.selectAudioTrack(state.selectedAudioKey)
                                activeEngine.selectSubtitleTrack(state.subtitleDisabled, state.selectedSubtitleKey)
                                activeEngine.prepare(
                                    uri = Uri.parse(current.contentUri),
                                    startPositionMs = decision.positionMs,
                                    playWhenReady = true,
                                    mediaId = current.id.toString(),
                                    allowNetworkStream = isStream,
                                    allowInsecureStreams = state.videoPreferences.allowInsecureStreams
                                )
                            }
                        }

                        is RecoveryDecision.SwitchEngine -> {
                            state.attemptedEnginesForCurrentVideo =
                                state.attemptedEnginesForCurrentVideo + state.activeEngineType + decision.targetEngine
                            state.switchEngine(
                                targetType = decision.targetEngine,
                                preservePosition = !isStream,
                                showSwitchedToast = true,
                                isManualSwitch = false,
                                explicitPositionMs = if (isStream) 0L else decision.positionMs
                            )
                        }

                        is RecoveryDecision.GiveUp -> {
                            state.isBuffering = false
                            state.isPlaying = false
                            if (isStream) {
                                state.isStreamOfflineError = !isDeviceOnline(state.context)
                                state.streamErrorMessage = event.error.message.ifBlank {
                                    state.context.getString(R.string.videos_network_stream_error_title)
                                }
                                state.controlsVisible = true
                                return@collect
                            }
                            val brokenVideo = activeVideo ?: return@collect
                            state.failedVideoIds = state.failedVideoIds + brokenVideo.id
                            state.terminalErrorReason = decision.reason
                            state.terminalErrorVideoTitle = brokenVideo.title
                            state.controlsVisible = true
                        }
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
        state.isSeekBarDragging = false
        state.clearPendingSeek()
        if (state.isScrubPreviewLoaderInitialized) {
            state.scrubPreviewLoader.onMediaChanged(
                newSourceKey = "${video.id}:${video.contentUri}",
                cleanupScope = state.persistScope
            )
        }
        state.streamErrorMessage = null
        state.isStreamOfflineError = false
        state.terminalErrorReason = null
        state.terminalErrorVideoTitle = null
        state.isEnded = false
        state.retryJob?.cancel()
        state.retryJob = null
        if (state.pendingReloadPosMs == null) {
            state.errorRecoveryPolicy.reset()
            state.lastKnownGoodPositionMs = 0L
        }
        state.onPauseMusicPlayer()
        state.durationMs = video.durationMs
        state.videoWidth = video.width
        state.videoHeight = video.height

        if (isStream) {
            val streamValidation = UrlValidator.validate(
                rawInput = video.contentUri,
                allowInsecureStreams = state.videoPreferences.allowInsecureStreams,
                allowEmbeddedCredentials = true
            )
            if (streamValidation is StreamUrlValidationResult.Invalid) {
                state.isBuffering = false
                state.isStreamOfflineError = false
                state.streamErrorMessage = when (streamValidation.error) {
                    StreamUrlValidationError.INSECURE_STREAM_BLOCKED ->
                        state.context.getString(R.string.videos_network_error_insecure_blocked)
                    StreamUrlValidationError.TOO_LONG ->
                        state.context.getString(R.string.videos_network_error_too_long)
                    else ->
                        state.context.getString(R.string.videos_network_error_malformed)
                }
                state.controlsVisible = true
                return@LaunchedEffect
            }
            if (!isHttpsStreamUrl(video.contentUri) && !VideoEngineFactory.isEngineAvailable(EngineType.VLC)) {
                state.isBuffering = false
                state.isStreamOfflineError = false
                state.streamErrorMessage = state.context.getString(R.string.videos_network_error_vlc_required)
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
            val isNonHttps = !isHttpsStreamUrl(video.contentUri)
            val desiredEngine = if (isNonHttps) {
                EngineType.VLC
            } else {
                manualOverride ?: VideoEngineFactory.resolveForVideo(
                    preference = state.videoPreferences.enginePreference,
                    displayName = video.displayName,
                    filePath = video.filePath,
                    contentUri = video.contentUri,
                    rememberedEngine = null
                )
            }
            state.attemptedEnginesForCurrentVideo = setOf(desiredEngine)
            if (desiredEngine != state.activeEngineType) {
                state.replaceEngineInstance(desiredEngine)
            }
            startPositionMs = 0L
            shouldPlay = true
        } else {
            state.onRecordVideoPlayed(video.id)
            state.abRepeatState = AbRepeatState()
            val savedPrefs = runCatchingCancellable { state.onLoadTrackPrefs(video.id) }.getOrNull()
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
                val savedFromDb = runCatchingCancellable { state.onLoadWatchProgress(video.id) }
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
            allowInsecureStreams = state.videoPreferences.allowInsecureStreams
        )
        if (!isStream) {
            state.currentScrubPreviewSource?.let { previewSource ->
                state.scrubPreviewLoader.warmUp(previewSource, state.persistScope)
            }
        }
    }

    VideoPlayerRuntimeEffects(
        state = state,
        availableVideoIds = availableVideoIds,
        isInPipMode = isInPipMode
    )
}

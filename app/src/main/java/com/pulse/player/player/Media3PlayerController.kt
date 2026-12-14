package com.pulse.player.player

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.pulse.player.R
import com.pulse.player.data.local.QueueDao
import com.pulse.player.data.preferences.PlaybackPreferencesRepository
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.data.repository.ListeningHistoryRepository
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.RemovedQueueItem
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.SongRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class Media3PlayerController(
    context: Context,
    internal val playbackPreferencesRepository: PlaybackPreferencesRepository,
    internal val queueDao: QueueDao,
    internal val settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    listeningHistoryRepository: ListeningHistoryRepository? = null,
    internal val songRepository: SongRepository? = null
) : PlayerController {

    internal val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    internal val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    internal val playerStateFlow = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = playerStateFlow.asStateFlow()

    internal val playbackPositionFlow = MutableStateFlow(0L)
    override val playbackPositionMs: StateFlow<Long> = playbackPositionFlow.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    internal var mediaController: MediaController? = null
    internal var pendingAction: ((MediaController) -> Unit)? = null
    internal var hasInitializedSession = false
    private var lastPeriodicPersistMs = 0L
    internal var latestSettings: AppSettings = AppSettings()
    internal var autoplayTriggeredForSongId: Long? = null
    private var sleepTimerInitialized = false

    internal val queueManager by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackQueueManager(controllerScope, queueDao)
    }

    internal val historyTracker by lazy(LazyThreadSafetyMode.NONE) {
        ListeningHistoryTracker(
            scope = controllerScope,
            listeningHistoryRepository = listeningHistoryRepository,
            isPrivateSession = { latestSettings.privateSession }
        )
    }

    private val sleepTimerManager by lazy(LazyThreadSafetyMode.NONE) {
        sleepTimerInitialized = true
        SleepTimerManager(
            scope = controllerScope,
            onStateUpdate = { transform ->
                playerStateFlow.update { it.copy(sleepTimer = transform(it.sleepTimer)) }
            },
            onTimerExpired = {
                mediaController?.pause()
                mediaController?.volume = 1.0f
                persistSnapshotOnlyInternal()
            },
            onFadeVolume = { volume ->
                mediaController?.let { ctrl ->
                    runCatching { ctrl.volume = volume.coerceIn(0f, 1f) }
                }
            }
        )
    }

    init {
        settingsPreferencesRepository?.let { repo ->
            controllerScope.launch {
                repo.settings.collect { settings ->
                    latestSettings = settings
                    mediaController?.let { applySettingsToController(it, settings) }
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromControllerInternal()
            if (isPlaying) {
                historyTracker.markPlaybackTickNow()
                queueManager.resolveCurrentSong(mediaController)?.let { activeSong ->
                    historyTracker.recordTrackStarted(activeSong)
                }
            } else {
                historyTracker.flush()
                persistSnapshotOnlyInternal()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                historyTracker.flush()
                if (playerStateFlow.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK) {
                    mediaController?.pause()
                    sleepTimerManager.cancel()
                } else if (latestSettings.autoplaySimilarTracks &&
                    mediaController?.repeatMode == Player.REPEAT_MODE_OFF
                ) {
                    triggerAutoplaySimilarTracksIfNeededInternal()
                }
            }
            syncStateFromControllerInternal()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            historyTracker.flush()
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                playerStateFlow.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK
            ) {
                mediaController?.let { controller ->
                    controller.pause()
                    controller.seekTo(0L)
                }
                sleepTimerManager.cancel()
            }
            syncStateFromControllerInternal()
            val activeSong = queueManager.resolveCurrentSong(mediaController)
            if (activeSong != null && mediaController?.isPlaying == true) {
                historyTracker.markPlaybackTickNow()
                historyTracker.recordTrackStarted(activeSong)
            }
            persistSnapshotOnlyInternal()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) = syncStateFromControllerInternal()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = syncStateFromControllerInternal()
        override fun onRepeatModeChanged(repeatMode: Int) = syncStateFromControllerInternal()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) = syncStateFromControllerInternal()

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController
            val currentSong = queueManager.resolveCurrentSong(controller)
            val failedTitle = currentSong?.title
                ?: controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                ?: "track"
            val isRepeatOne = controller?.repeatMode == Player.REPEAT_MODE_ONE
            val hasNext = (controller?.hasNextMediaItem() == true) &&
                (controller.mediaItemCount > 1) &&
                !isRepeatOne
            val isStreamFailure = (currentSong?.id ?: 0L) < 0L || isNetworkStreamError(error)
            val message = when {
                isStreamFailure && hasNext -> appContext.getString(R.string.playback_error_stream_skip, failedTitle)
                isStreamFailure -> appContext.getString(R.string.playback_error_stream_failed, failedTitle)
                hasNext -> appContext.getString(R.string.playback_error_skip, failedTitle)
                else -> appContext.getString(R.string.playback_error_generic, failedTitle)
            }
            if (!hasNext && controller != null) {
                controller.playWhenReady = false
            }
            playerStateFlow.update {
                it.copy(
                    errorMessage = message,
                    isBuffering = false,
                    isPlaying = if (hasNext) it.isPlaying else false
                )
            }
            syncStateFromControllerInternal()
        }
    }

    override fun connect() {
        runOnMainThread {
            if (mediaController != null || controllerFuture != null) return@runOnMainThread
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, sessionToken)
                .setListener(object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        controller.removeListener(playerListener)
                        if (mediaController === controller) {
                            mediaController = null
                        }
                        controllerFuture = null
                    }
                })
                .buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { controller ->
                            mediaController = controller
                            controller.addListener(playerListener)
                            val action = pendingAction
                            pendingAction = null
                            restoreSessionOnConnectInternal(controller, action)
                        }
                        .onFailure {
                            controllerFuture = null
                            pendingAction = null
                        }
                },
                mainExecutor
            )
        }
    }

    override fun play(song: Song, queue: List<Song>, playbackSource: String) {
        val validatedTarget = when (val outcome = AudioPlaybackUrlGuard.validateForPlayback(song)) {
            is AudioStreamValidationOutcome.Valid -> outcome.song
            is AudioStreamValidationOutcome.Rejected -> {
                reportValidationError(outcome.reason)
                return
            }
        }
        val safeQueue = AudioPlaybackUrlGuard.filterPlayableQueue(queue)
            .map { if (it.id == validatedTarget.id) validatedTarget else it }
        val effectiveQueue = if (safeQueue.any { it.id == validatedTarget.id }) {
            safeQueue
        } else {
            listOf(validatedTarget) + safeQueue
        }
        val startIndex = effectiveQueue.indexOfFirst { it.id == validatedTarget.id }.coerceAtLeast(0)
        val normalizedSource = playbackSource.trim().ifEmpty { PlayerState.DEFAULT_PLAYBACK_SOURCE }

        executeWhenConnected { controller ->
            VideoBackgroundSessionBridge.stopIfRunning()
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            queueManager.replaceAll(effectiveQueue)
            playerStateFlow.update { it.copy(playbackSource = normalizedSource) }
            controller.setMediaItems(effectiveQueue.map { it.toMediaItem() }, startIndex, 0L)
            if (controller.shuffleModeEnabled && effectiveQueue.size > 1) {
                sendCustomShuffleOrder(
                    controller,
                    ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(effectiveQueue.size, startIndex)
                )
            }
            applySettingsToController(controller, latestSettings)
            controller.prepare()
            controller.play()

            syncStateFromControllerInternal()
            historyTracker.markPlaybackTickNow()
            historyTracker.recordTrackStarted(validatedTarget)
            queueManager.persistFullQueueState(startIndex, 0L, normalizedSource)
        }
    }

    override fun playNext(song: Song) {
        val validatedSong = when (val outcome = AudioPlaybackUrlGuard.validateForPlayback(song)) {
            is AudioStreamValidationOutcome.Valid -> outcome.song
            is AudioStreamValidationOutcome.Rejected -> {
                reportValidationError(outcome.reason)
                return
            }
        }
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || queueManager.isEmpty) {
                play(validatedSong, listOf(validatedSong))
                return@executeWhenConnected
            }
            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val currentMediaIdx = controller.currentMediaItemIndex
                .coerceIn(0, (controller.mediaItemCount - 1).coerceAtLeast(0))
            val insertRawIdx = (currentMediaIdx + 1).coerceIn(0, controller.mediaItemCount)
            val currentDisplayPos = preOrder.indexOf(currentMediaIdx)

            val newShuffleOrder = queueManager.insertPlayNext(
                song = validatedSong,
                insertRawIdx = insertRawIdx,
                preOrder = preOrder,
                currentDisplayPos = currentDisplayPos,
                shuffleEnabled = controller.shuffleModeEnabled
            )
            controller.addMediaItem(insertRawIdx, validatedSong.toMediaItem())
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromControllerInternal()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = playerStateFlow.value.playbackSource
            )
        }
    }

    override fun addToQueue(song: Song) {
        val validatedSong = when (val outcome = AudioPlaybackUrlGuard.validateForPlayback(song)) {
            is AudioStreamValidationOutcome.Valid -> outcome.song
            is AudioStreamValidationOutcome.Rejected -> {
                reportValidationError(outcome.reason)
                return
            }
        }
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || queueManager.isEmpty) {
                play(validatedSong, listOf(validatedSong))
                return@executeWhenConnected
            }
            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val newShuffleOrder = queueManager.appendToQueue(validatedSong, preOrder, controller.shuffleModeEnabled)
            controller.addMediaItem(validatedSong.toMediaItem())
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromControllerInternal()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = playerStateFlow.value.playbackSource
            )
        }
    }

    override fun pause() {
        runOnMainThread {
            mediaController?.pause()
            persistSnapshotOnlyInternal()
        }
    }

    override fun resume() {
        executeWhenConnected { controller ->
            VideoBackgroundSessionBridge.stopIfRunning()
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            } else if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    override fun togglePlayPause() {
        runOnMainThread {
            val controller = mediaController
            if (controller == null) {
                pendingAction = { ready ->
                    if (ready.isPlaying) {
                        ready.pause()
                    } else {
                        VideoBackgroundSessionBridge.stopIfRunning()
                        if (ready.playbackState == Player.STATE_IDLE && ready.mediaItemCount > 0) {
                            ready.prepare()
                        } else if (ready.playbackState == Player.STATE_ENDED && ready.mediaItemCount > 0) {
                            ready.seekTo(0L)
                        }
                        ready.play()
                    }
                }
                connect()
                return@runOnMainThread
            }
            if (controller.isPlaying) {
                controller.pause()
            } else {
                VideoBackgroundSessionBridge.stopIfRunning()
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                } else if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                    controller.seekTo(0L)
                }
                controller.play()
            }
        }
    }

    override fun next() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (controller.hasNextMediaItem()) {
                VideoBackgroundSessionBridge.stopIfRunning()
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            }
        }
    }

    override fun previous() {
        runOnMainThread {
            mediaController?.seekToPrevious()
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            val clamped = positionMs.coerceAtLeast(0L)
            controller.seekTo(clamped)
            playbackPositionFlow.value = clamped
            playerStateFlow.update { it.copy(positionMs = clamped) }
            persistSnapshotOnlyInternal(explicitPositionMs = clamped)
        }
    }

    override fun toggleShuffle() {
        executeWhenConnected { controller ->
            val newShuffle = !controller.shuffleModeEnabled
            controller.shuffleModeEnabled = newShuffle
            if (newShuffle && controller.mediaItemCount > 1) {
                sendCustomShuffleOrder(
                    controller,
                    ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(
                        count = controller.mediaItemCount,
                        currentIndex = controller.currentMediaItemIndex
                    )
                )
            }
            controllerScope.launch { playbackPreferencesRepository.setShuffleEnabled(newShuffle) }
            syncStateFromControllerInternal()
        }
    }

    override fun cycleRepeatMode() {
        executeWhenConnected { controller ->
            val nextMode = controller.repeatMode.toDomainRepeatMode().next()
            controller.repeatMode = nextMode.toMedia3RepeatMode()
            controllerScope.launch { playbackPreferencesRepository.setRepeatMode(nextMode) }
            syncStateFromControllerInternal()
        }
    }

    override fun playQueueItem(queueId: Long) {
        executeWhenConnected { controller ->
            val rawIndex = queueManager.indexOfQueueId(queueId)
            if (rawIndex !in 0 until controller.mediaItemCount) return@executeWhenConnected
            VideoBackgroundSessionBridge.stopIfRunning()
            controller.seekTo(rawIndex, 0L)
            controller.prepare()
            controller.play()
            syncStateFromControllerInternal()
            persistSnapshotOnlyInternal(explicitIndex = rawIndex, explicitPositionMs = 0L)
        }
    }

    override fun moveQueueItem(fromOrderedIndex: Int, toOrderedIndex: Int) {
        if (fromOrderedIndex == toOrderedIndex) return
        executeWhenConnected { controller ->
            if (controller.mediaItemCount <= 1 || queueManager.size <= 1) return@executeWhenConnected
            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val newShuffleOrder = queueManager.moveItem(
                fromOrderedIndex = fromOrderedIndex,
                toOrderedIndex = toOrderedIndex,
                preOrder = preOrder,
                shuffleEnabled = controller.shuffleModeEnabled,
                onMoveMediaItem = { fromRaw, toRaw -> controller.moveMediaItem(fromRaw, toRaw) }
            )
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromControllerInternal()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = playerStateFlow.value.playbackSource
            )
        }
    }

    override fun removeQueueItem(queueId: Long): RemovedQueueItem? {
        val controller = mediaController ?: return null
        if (queueManager.isEmpty || controller.mediaItemCount == 0) return null

        val preOrder = queueManager.buildOrderedMediaIndices(controller)
        val wasPlaying = controller.isPlaying
        val isLastItem = queueManager.size <= 1
        val plan = queueManager.removeItem(
            queueId = queueId,
            preOrder = preOrder,
            currentRawIdx = controller.currentMediaItemIndex,
            currentPositionMs = controller.currentPosition,
            shuffleEnabled = controller.shuffleModeEnabled
        ) ?: return null

        if (isLastItem) {
            stop()
            return plan.removedItem
        }

        controller.removeMediaItem(plan.rawIndex)
        plan.updatedShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

        if (plan.removedItem.wasCurrent && plan.nextQueueIdToPlay != null) {
            val nextRawIdx = queueManager.indexOfQueueId(plan.nextQueueIdToPlay)
            if (nextRawIdx in 0 until controller.mediaItemCount) {
                if (controller.currentMediaItemIndex != nextRawIdx) {
                    controller.seekTo(nextRawIdx, 0L)
                }
                if (wasPlaying) {
                    controller.prepare()
                    controller.play()
                }
            }
        }

        syncStateFromControllerInternal()
        queueManager.persistFullQueueState(
            currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            playbackSource = playerStateFlow.value.playbackSource
        )
        return plan.removedItem
    }

    override fun restoreQueueItem(removed: RemovedQueueItem) {
        val validatedSong = when (val outcome = AudioPlaybackUrlGuard.validateForPlayback(removed.song)) {
            is AudioStreamValidationOutcome.Valid -> outcome.song
            is AudioStreamValidationOutcome.Rejected -> {
                reportValidationError(outcome.reason)
                return
            }
        }
        val safeRemoved = if (validatedSong == removed.song) removed else removed.copy(song = validatedSong)
        executeWhenConnected { controller ->
            if (queueManager.isEmpty || controller.mediaItemCount == 0) {
                queueManager.replaceAll(listOf(safeRemoved.song))
                val posMs = safeRemoved.previousPositionMs.coerceAtLeast(0L)
                controller.playWhenReady = safeRemoved.wasCurrent
                controller.setMediaItems(listOf(safeRemoved.song.toMediaItem()), 0, posMs)
                controller.prepare()
                if (safeRemoved.wasCurrent) controller.play()
                syncStateFromControllerInternal()
                queueManager.persistFullQueueState(0, posMs, playerStateFlow.value.playbackSource)
                return@executeWhenConnected
            }

            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val newShuffleOrder = queueManager.restoreItem(
                removed = safeRemoved,
                preOrder = preOrder,
                shuffleEnabled = controller.shuffleModeEnabled,
                onInsertLinearMediaItem = { idx, song -> controller.addMediaItem(idx, song.toMediaItem()) },
                onAppendShuffledMediaItem = { song -> controller.addMediaItem(song.toMediaItem()) }
            )
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromControllerInternal()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = playerStateFlow.value.playbackSource
            )
        }
    }

    override fun clearQueue() = stop()

    override fun setSleepTimerMinutes(minutes: Int) = sleepTimerManager.startMinutes(minutes)

    override fun setSleepTimerEndOfTrack() = sleepTimerManager.setEndOfTrack()

    override fun cancelSleepTimer() {
        if (sleepTimerInitialized) sleepTimerManager.cancel()
    }

    override fun setAudioOutputDevice(deviceId: Int?) {
        playerStateFlow.update { it.copy(activeAudioDeviceId = deviceId) }
        executeWhenConnected { sendAudioOutputCommand(it, deviceId) }
    }

    override fun persistCurrentState() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (queueManager.isEmpty || controller.mediaItemCount == 0) return@runOnMainThread
            persistSnapshotOnlyInternal(
                explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                explicitPositionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun stop() {
        runOnMainThread {
            historyTracker.flush()
            pendingAction = null
            if (sleepTimerInitialized) sleepTimerManager.cancel()
            queueManager.clearEntries()
            val preservedShuffle = mediaController?.shuffleModeEnabled ?: playerStateFlow.value.shuffleEnabled
            val preservedRepeat = mediaController?.repeatMode?.toDomainRepeatMode()
                ?: playerStateFlow.value.repeatMode
            val preservedDeviceId = playerStateFlow.value.activeAudioDeviceId
            mediaController?.let { controller ->
                controller.stop()
                controller.clearMediaItems()
            }
            playbackPositionFlow.value = 0L
            playerStateFlow.value = PlayerState(
                shuffleEnabled = preservedShuffle,
                repeatMode = preservedRepeat,
                activeAudioDeviceId = preservedDeviceId
            )
            queueManager.clearPersistedState()
        }
    }

    override fun refreshPosition() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (controller.mediaItemCount == 0) return@runOnMainThread
            val currentPos = controller.currentPosition.coerceAtLeast(0L)
            val controllerDuration = controller.duration.takeIf { it > 0L }
            playbackPositionFlow.value = currentPos
            if (controllerDuration != null && controllerDuration != playerStateFlow.value.durationMs) {
                playerStateFlow.update { state ->
                    state.copy(durationMs = controllerDuration)
                }
            }
            val now = System.currentTimeMillis()
            if (controller.isPlaying) {
                historyTracker.accumulateTick(queueManager.resolveCurrentSong(controller), now)
                if (now - lastPeriodicPersistMs >= 5_000L) {
                    lastPeriodicPersistMs = now
                    persistSnapshotOnlyInternal(
                        explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                        explicitPositionMs = currentPos
                    )
                }
            }
        }
    }

    override fun reconcileLibrarySongs(validSongIds: Set<Long>) =
        reconcileLibrarySongsInternal(validSongIds)

    override fun removeSongFromQueuePermanently(songId: Long) =
        removeSongFromQueuePermanentlyInternal(songId)

    override fun clearError() {
        playerStateFlow.update { it.copy(errorMessage = null) }
    }

    override fun release() {
        runOnMainThread {
            pendingAction = null
            if (sleepTimerInitialized) sleepTimerManager.cancel()
            mainHandler.removeCallbacksAndMessages(null)
            mediaController?.removeListener(playerListener)
            mediaController = null
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controllerFuture = null
            controllerScope.cancel()
        }
    }

    private fun executeWhenConnected(action: (MediaController) -> Unit) {
        runOnMainThread {
            val controller = mediaController
            if (controller != null) {
                action(controller)
            } else {
                pendingAction = action
                connect()
            }
        }
    }

    internal fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun reportValidationError(reason: com.pulse.player.domain.model.StreamUrlValidationError) {
        val message = appContext.getString(AudioPlaybackUrlGuard.validationErrorMessageRes(reason))
        playerStateFlow.update { it.copy(errorMessage = message, isBuffering = false) }
    }

    private fun isNetworkStreamError(error: PlaybackException): Boolean {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> true
            else -> false
        }
    }
}

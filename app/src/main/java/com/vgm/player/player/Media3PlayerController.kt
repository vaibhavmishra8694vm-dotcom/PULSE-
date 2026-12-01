package com.vgm.player.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.vgm.player.R
import com.vgm.player.data.local.QueueDao
import com.vgm.player.data.preferences.PlaybackPreferencesRepository
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.repository.SongRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Media3PlayerController(
    context: Context,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val queueDao: QueueDao,
    private val settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    listeningHistoryRepository: ListeningHistoryRepository? = null,
    private val songRepository: SongRepository? = null
) : PlayerController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val _playbackPositionMs = MutableStateFlow(0L)
    override val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var hasInitializedSession = false
    private var lastPeriodicPersistMs = 0L
    private var latestSettings: AppSettings = AppSettings()
    private var autoplayTriggeredForSongId: Long? = null
    private var sleepTimerInitialized = false

    private val queueManager by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackQueueManager(controllerScope, queueDao)
    }

    private val historyTracker by lazy(LazyThreadSafetyMode.NONE) {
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
                _playerState.update { it.copy(sleepTimer = transform(it.sleepTimer)) }
            },
            onTimerExpired = {
                mediaController?.pause()
                mediaController?.volume = 1.0f
                persistSnapshotOnly()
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
            syncStateFromController()
            if (isPlaying) {
                historyTracker.markPlaybackTickNow()
                queueManager.resolveCurrentSong(mediaController)?.let { activeSong ->
                    historyTracker.recordTrackStarted(activeSong)
                }
            } else {
                historyTracker.flush()
                persistSnapshotOnly()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                historyTracker.flush()
                if (_playerState.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK) {
                    mediaController?.pause()
                    sleepTimerManager.cancel()
                } else if (latestSettings.autoplaySimilarTracks &&
                    mediaController?.repeatMode == Player.REPEAT_MODE_OFF
                ) {
                    triggerAutoplaySimilarTracksIfNeeded()
                }
            }
            syncStateFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            historyTracker.flush()
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                _playerState.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK
            ) {
                mediaController?.let { controller ->
                    controller.pause()
                    controller.seekTo(0L)
                }
                sleepTimerManager.cancel()
            }
            syncStateFromController()
            val activeSong = queueManager.resolveCurrentSong(mediaController)
            if (activeSong != null && mediaController?.isPlaying == true) {
                historyTracker.markPlaybackTickNow()
                historyTracker.recordTrackStarted(activeSong)
            }
            persistSnapshotOnly()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) = syncStateFromController()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = syncStateFromController()
        override fun onRepeatModeChanged(repeatMode: Int) = syncStateFromController()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) = syncStateFromController()

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController
            val currentSong = queueManager.resolveCurrentSong(controller)
            val failedTitle = currentSong?.title
                ?: controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                ?: "track"
            val hasNext = (controller?.hasNextMediaItem() == true) && (controller.mediaItemCount > 1)
            val message = if (hasNext) {
                appContext.getString(R.string.playback_error_skip, failedTitle)
            } else {
                appContext.getString(R.string.playback_error_generic, failedTitle)
            }
            if (!hasNext && controller != null) {
                controller.playWhenReady = false
            }
            _playerState.update {
                it.copy(
                    errorMessage = message,
                    isBuffering = false,
                    isPlaying = if (hasNext) it.isPlaying else false
                )
            }
            syncStateFromController()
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
                            restoreSessionOnConnect(controller, action)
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

    private fun restoreSessionOnConnect(
        controller: MediaController,
        pendingOnConnect: ((MediaController) -> Unit)?
    ) {
        controllerScope.launch {
            if (!hasInitializedSession || controller.mediaItemCount == 0) {
                hasInitializedSession = true
                runCatching { playbackPreferencesRepository.getPlaybackPreferences() }.getOrNull()?.let { prefs ->
                    controller.shuffleModeEnabled = prefs.shuffleEnabled
                    controller.repeatMode = prefs.repeatMode.toMedia3RepeatMode()
                }
            }

            settingsPreferencesRepository?.let { repo ->
                runCatching { repo.getSettings() }.getOrNull()?.let { loaded ->
                    latestSettings = loaded
                }
            }
            applySettingsToController(controller, latestSettings)

            if (controller.mediaItemCount == 0) {
                val memorySongs = queueManager.entries.map { it.song }
                if (memorySongs.isNotEmpty()) {
                    val savedPos = _playerState.value.positionMs.coerceAtLeast(0L)
                    val currentId = _playerState.value.currentSong?.id
                    val rawIdx = memorySongs.indexOfFirst { it.id == currentId }
                        .takeIf { it >= 0 }
                        ?: _playerState.value.currentQueueIndex.coerceIn(0, memorySongs.lastIndex)
                    controller.playWhenReady = false
                    controller.setMediaItems(memorySongs.map { it.toMediaItem() }, rawIdx, savedPos)
                    controller.prepare()
                    if (controller.shuffleModeEnabled && memorySongs.size > 1) {
                        sendCustomShuffleOrder(
                            controller,
                            ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(memorySongs.size, rawIdx)
                        )
                    }
                } else if (queueManager.isEmpty) {
                    val (savedItems, snapshot) = withContext(Dispatchers.IO) {
                        queueDao.getSavedQueueItems() to queueDao.getSnapshot()
                    }

                    val plan = QueueRestorePlanner.buildPlan(
                        savedItems = savedItems,
                        snapshot = snapshot,
                        shuffleEnabled = controller.shuffleModeEnabled,
                        repeatMode = controller.repeatMode.toDomainRepeatMode()
                    )
                    if (plan != null &&
                        controller.mediaItemCount == 0 &&
                        queueManager.isEmpty &&
                        pendingAction == null
                    ) {
                        queueManager.replaceAll(plan.songs)
                        _playerState.update { it.copy(playbackSource = plan.playbackSource) }
                        controller.playWhenReady = plan.playWhenReady
                        controller.setMediaItems(
                            plan.songs.map { it.toMediaItem() },
                            plan.startIndex,
                            plan.startPositionMs
                        )
                        controller.prepare()
                        if (plan.shuffleEnabled && plan.songs.size > 1) {
                            sendCustomShuffleOrder(
                                controller,
                                ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(
                                    plan.songs.size,
                                    plan.startIndex
                                )
                            )
                        }
                    }
                }
            }

            _playerState.value.activeAudioDeviceId?.let { sendAudioOutputCommand(controller, it) }
            if (pendingOnConnect != null) {
                pendingOnConnect(controller)
            } else {
                syncStateFromController()
            }
        }
    }

    override fun play(song: Song, queue: List<Song>, playbackSource: String) {
        val effectiveQueue = if (queue.any { it.id == song.id }) queue else listOf(song) + queue
        val startIndex = effectiveQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val normalizedSource = playbackSource.trim().ifEmpty { PlayerState.DEFAULT_PLAYBACK_SOURCE }

        executeWhenConnected { controller ->
            VideoBackgroundSessionBridge.stopIfRunning()
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            queueManager.replaceAll(effectiveQueue)
            _playerState.update { it.copy(playbackSource = normalizedSource) }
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

            syncStateFromController()
            historyTracker.markPlaybackTickNow()
            historyTracker.recordTrackStarted(song)
            queueManager.persistFullQueueState(startIndex, 0L, normalizedSource)
        }
    }

    override fun playNext(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || queueManager.isEmpty) {
                play(song, listOf(song))
                return@executeWhenConnected
            }
            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val currentMediaIdx = controller.currentMediaItemIndex
                .coerceIn(0, (controller.mediaItemCount - 1).coerceAtLeast(0))
            val insertRawIdx = (currentMediaIdx + 1).coerceIn(0, controller.mediaItemCount)
            val currentDisplayPos = preOrder.indexOf(currentMediaIdx)

            val newShuffleOrder = queueManager.insertPlayNext(
                song = song,
                insertRawIdx = insertRawIdx,
                preOrder = preOrder,
                currentDisplayPos = currentDisplayPos,
                shuffleEnabled = controller.shuffleModeEnabled
            )
            controller.addMediaItem(insertRawIdx, song.toMediaItem())
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromController()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = _playerState.value.playbackSource
            )
        }
    }

    override fun addToQueue(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || queueManager.isEmpty) {
                play(song, listOf(song))
                return@executeWhenConnected
            }
            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val newShuffleOrder = queueManager.appendToQueue(song, preOrder, controller.shuffleModeEnabled)
            controller.addMediaItem(song.toMediaItem())
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromController()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = _playerState.value.playbackSource
            )
        }
    }

    override fun pause() {
        runOnMainThread {
            mediaController?.pause()
            persistSnapshotOnly()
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
            _playbackPositionMs.value = clamped
            _playerState.update { it.copy(positionMs = clamped) }
            persistSnapshotOnly(explicitPositionMs = clamped)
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
            syncStateFromController()
        }
    }

    override fun cycleRepeatMode() {
        executeWhenConnected { controller ->
            val nextMode = controller.repeatMode.toDomainRepeatMode().next()
            controller.repeatMode = nextMode.toMedia3RepeatMode()
            controllerScope.launch { playbackPreferencesRepository.setRepeatMode(nextMode) }
            syncStateFromController()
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
            syncStateFromController()
            persistSnapshotOnly(explicitIndex = rawIndex, explicitPositionMs = 0L)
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

            syncStateFromController()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = _playerState.value.playbackSource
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

        syncStateFromController()
        queueManager.persistFullQueueState(
            currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            playbackSource = _playerState.value.playbackSource
        )
        return plan.removedItem
    }

    override fun restoreQueueItem(removed: RemovedQueueItem) {
        executeWhenConnected { controller ->
            if (queueManager.isEmpty || controller.mediaItemCount == 0) {
                queueManager.replaceAll(listOf(removed.song))
                val posMs = removed.previousPositionMs.coerceAtLeast(0L)
                controller.playWhenReady = removed.wasCurrent
                controller.setMediaItems(listOf(removed.song.toMediaItem()), 0, posMs)
                controller.prepare()
                if (removed.wasCurrent) controller.play()
                syncStateFromController()
                queueManager.persistFullQueueState(0, posMs, _playerState.value.playbackSource)
                return@executeWhenConnected
            }

            val preOrder = queueManager.buildOrderedMediaIndices(controller)
            val newShuffleOrder = queueManager.restoreItem(
                removed = removed,
                preOrder = preOrder,
                shuffleEnabled = controller.shuffleModeEnabled,
                onInsertLinearMediaItem = { idx, song -> controller.addMediaItem(idx, song.toMediaItem()) },
                onAppendShuffledMediaItem = { song -> controller.addMediaItem(song.toMediaItem()) }
            )
            newShuffleOrder?.let { sendCustomShuffleOrder(controller, it) }

            syncStateFromController()
            queueManager.persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                playbackSource = _playerState.value.playbackSource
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
        _playerState.update { it.copy(activeAudioDeviceId = deviceId) }
        executeWhenConnected { sendAudioOutputCommand(it, deviceId) }
    }

    override fun persistCurrentState() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (queueManager.isEmpty || controller.mediaItemCount == 0) return@runOnMainThread
            persistSnapshotOnly(
                explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                explicitPositionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun stop() {
        runOnMainThread {
            pendingAction = null
            if (sleepTimerInitialized) sleepTimerManager.cancel()
            queueManager.clearEntries()
            val preservedShuffle = mediaController?.shuffleModeEnabled ?: _playerState.value.shuffleEnabled
            val preservedRepeat = mediaController?.repeatMode?.toDomainRepeatMode()
                ?: _playerState.value.repeatMode
            val preservedDeviceId = _playerState.value.activeAudioDeviceId
            mediaController?.let { controller ->
                controller.stop()
                controller.clearMediaItems()
            }
            _playbackPositionMs.value = 0L
            _playerState.value = PlayerState(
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
            _playbackPositionMs.value = currentPos
            if (controllerDuration != null && controllerDuration != _playerState.value.durationMs) {
                _playerState.update { state ->
                    state.copy(durationMs = controllerDuration)
                }
            }
            val now = System.currentTimeMillis()
            if (controller.isPlaying) {
                historyTracker.accumulateTick(queueManager.resolveCurrentSong(controller), now)
                if (now - lastPeriodicPersistMs >= 5_000L) {
                    lastPeriodicPersistMs = now
                    persistSnapshotOnly(
                        explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                        explicitPositionMs = currentPos
                    )
                }
            }
        }
    }

    override fun reconcileLibrarySongs(validSongIds: Set<Long>) {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (queueManager.isEmpty || controller.mediaItemCount == 0) return@runOnMainThread

            val entries = queueManager.entries
            val missingEntries = entries.filter { it.song.id !in validSongIds }
            if (missingEntries.isEmpty()) return@runOnMainThread

            val currentSong = queueManager.resolveCurrentSong(controller)
            val currentMissing = currentSong != null && currentSong.id !in validSongIds

            if (!currentMissing) {
                // Only upcoming/previous tracks were deleted; prune cleanly without interrupting active audio
                missingEntries.asReversed().forEach { missing ->
                    removeQueueItem(missing.queueId)
                }
                return@runOnMainThread
            }

            val orderedQueue = _playerState.value.orderedQueue
            val currentOrdIdx = _playerState.value.currentQueueIndex
            val nextValidSong = (
                orderedQueue.drop((currentOrdIdx + 1).coerceAtLeast(0)) +
                    orderedQueue.take(currentOrdIdx.coerceAtLeast(0))
                )
                .map { it.song }
                .firstOrNull { it.id in validSongIds }

            val remainingSongs = entries.map { it.song }.filter { it.id in validSongIds }
            if (remainingSongs.isEmpty() || nextValidSong == null) {
                val removedTitle = currentSong?.title ?: "Track"
                stop()
                _playerState.update {
                    it.copy(
                        errorMessage = appContext.getString(
                            R.string.playback_error_removed_stopped,
                            removedTitle
                        )
                    )
                }
                return@runOnMainThread
            }

            val wasPlaying = controller.isPlaying || controller.playWhenReady
            val nextRawIdx = remainingSongs.indexOfFirst { it.id == nextValidSong.id }.coerceAtLeast(0)
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            queueManager.replaceAll(remainingSongs)
            controller.playWhenReady = wasPlaying
            controller.setMediaItems(remainingSongs.map { it.toMediaItem() }, nextRawIdx, 0L)
            if (controller.shuffleModeEnabled && remainingSongs.size > 1) {
                sendCustomShuffleOrder(
                    controller,
                    ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(remainingSongs.size, nextRawIdx)
                )
            }
            controller.prepare()
            if (wasPlaying) {
                controller.play()
            }
            syncStateFromController()
            queueManager.persistFullQueueState(nextRawIdx, 0L, _playerState.value.playbackSource)
            _playerState.update {
                it.copy(
                    errorMessage = appContext.getString(
                        R.string.playback_error_removed_skipped,
                        currentSong?.title ?: "Track"
                    )
                )
            }
        }
    }

    override fun removeSongFromQueuePermanently(songId: Long) {
        runOnMainThread {
            val entries = queueManager.entries
            val matchingEntries = entries.filter { it.song.id == songId }
            if (matchingEntries.isEmpty()) return@runOnMainThread

            val controller = mediaController
            if (controller == null || controller.mediaItemCount == 0) {
                val remaining = entries.map { it.song }.filterNot { it.id == songId }
                if (remaining.isEmpty()) {
                    stop()
                } else {
                    queueManager.replaceAll(remaining)
                    queueManager.persistFullQueueState(
                        currentIndex = 0,
                        positionMs = 0L,
                        playbackSource = _playerState.value.playbackSource
                    )
                }
                return@runOnMainThread
            }

            val currentSong = queueManager.resolveCurrentSong(controller)
            val isDeletingCurrent = currentSong?.id == songId

            if (!isDeletingCurrent) {
                matchingEntries.asReversed().forEach { entry ->
                    removeQueueItem(entry.queueId)
                }
                return@runOnMainThread
            }

            val orderedQueue = _playerState.value.orderedQueue
            val currentOrdIdx = _playerState.value.currentQueueIndex
            val nextValidSong = (
                orderedQueue.drop((currentOrdIdx + 1).coerceAtLeast(0)) +
                    orderedQueue.take(currentOrdIdx.coerceAtLeast(0))
                )
                .map { it.song }
                .firstOrNull { it.id != songId }

            val remainingSongs = entries.map { it.song }.filterNot { it.id == songId }
            if (remainingSongs.isEmpty() || nextValidSong == null) {
                stop()
                return@runOnMainThread
            }

            val wasPlaying = controller.isPlaying || controller.playWhenReady
            val nextRawIdx = remainingSongs.indexOfFirst { it.id == nextValidSong.id }.coerceAtLeast(0)
            historyTracker.resetTrackDeduplication()
            autoplayTriggeredForSongId = null
            queueManager.replaceAll(remainingSongs)
            controller.playWhenReady = wasPlaying
            controller.setMediaItems(remainingSongs.map { it.toMediaItem() }, nextRawIdx, 0L)
            if (controller.shuffleModeEnabled && remainingSongs.size > 1) {
                sendCustomShuffleOrder(
                    controller,
                    ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(remainingSongs.size, nextRawIdx)
                )
            }
            controller.prepare()
            if (wasPlaying) {
                controller.play()
            }
            syncStateFromController()
            queueManager.persistFullQueueState(nextRawIdx, 0L, _playerState.value.playbackSource)
        }
    }

    override fun clearError() {
        _playerState.update { it.copy(errorMessage = null) }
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

    private fun applySettingsToController(controller: MediaController, settings: AppSettings) {
        if (controller.playbackParameters.speed != settings.playbackSpeed) {
            controller.setPlaybackSpeed(settings.playbackSpeed)
        }
        controller.sendCustomCommand(
            SessionCommand(PlaybackDspHelper.ACTION_UPDATE_AUDIO_BEHAVIOR, Bundle.EMPTY),
            PlaybackDspHelper.buildAudioBehaviorArgs(
                gaplessPlayback = settings.gaplessPlayback,
                crossfadeSeconds = settings.crossfadeSeconds,
                audioFocusAndHeadset = settings.audioFocusAndHeadset
            )
        )
        controller.sendCustomCommand(
            SessionCommand(PlaybackDspHelper.ACTION_APPLY_DSP, Bundle.EMPTY),
            PlaybackDspHelper.buildApplyDspArgs(
                enabled = settings.equalizerEnabled,
                bandLevelsMb = settings.equalizerBandsMb,
                bassBoostStrength = settings.bassBoostStrength
            )
        )
    }

    private fun triggerAutoplaySimilarTracksIfNeeded() {
        val repo = songRepository ?: return
        val currentSong = queueManager.resolveCurrentSong(mediaController) ?: return
        if (autoplayTriggeredForSongId == currentSong.id) return
        autoplayTriggeredForSongId = currentSong.id
        val queuedIds = queueManager.entries.map { it.song.id }.toSet()

        controllerScope.launch {
            val allLibrarySongs = runCatching { repo.observeSongs().first() }.getOrNull().orEmpty()
            if (allLibrarySongs.isEmpty()) return@launch
            val sameArtist = allLibrarySongs.filter {
                it.id !in queuedIds && it.artist.equals(currentSong.artist, ignoreCase = true)
            }
            val sameAlbum = allLibrarySongs.filter {
                it.id !in queuedIds && it.album.equals(currentSong.album, ignoreCase = true)
            }
            val remaining = allLibrarySongs.filter { it.id !in queuedIds }.shuffled()
            val candidates = (sameArtist + sameAlbum + remaining).distinctBy { it.id }.take(15)
            if (candidates.isEmpty()) return@launch

            play(song = candidates.first(), queue = candidates, playbackSource = "Autoplay Similar")
        }
    }

    private fun sendAudioOutputCommand(controller: MediaController, deviceId: Int?) {
        val args = Bundle().apply {
            putInt(AudioOutputHelper.EXTRA_AUDIO_DEVICE_ID, deviceId ?: AudioOutputHelper.DEVICE_ID_DEFAULT)
        }
        controller.sendCustomCommand(
            SessionCommand(AudioOutputHelper.ACTION_SET_AUDIO_OUTPUT, Bundle.EMPTY),
            args
        )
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

    private fun sendCustomShuffleOrder(controller: MediaController, orderedRawIndices: IntArray) {
        val args = Bundle().apply {
            putIntArray(ExplicitShuffleOrder.EXTRA_SHUFFLE_ORDER, orderedRawIndices)
        }
        controller.sendCustomCommand(
            SessionCommand(ExplicitShuffleOrder.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY),
            args
        )
    }

    private fun syncStateFromController() {
        val controller = mediaController ?: return
        val shuffleEnabled = controller.shuffleModeEnabled
        val repeatMode = controller.repeatMode.toDomainRepeatMode()

        if (controller.mediaItemCount == 0) {
            queueManager.clearEntries()
            _playbackPositionMs.value = 0L
            _playerState.update { state ->
                PlayerState(
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    sleepTimer = state.sleepTimer,
                    activeAudioDeviceId = state.activeAudioDeviceId,
                    errorMessage = state.errorMessage
                )
            }
            return
        }

        queueManager.reconcileFromControllerIfNeeded(controller)
        val orderedRawIndices = queueManager.buildOrderedMediaIndices(controller)
        val orderedQueue = queueManager.buildOrderedQueueItems(orderedRawIndices)

        val currentMediaIdx = controller.currentMediaItemIndex
        val currentOrderedIdx = orderedQueue.indexOfFirst { it.mediaIndex == currentMediaIdx }
        val currentSong = if (currentOrderedIdx in orderedQueue.indices) {
            orderedQueue[currentOrderedIdx].song
        } else {
            queueManager.resolveCurrentSong(controller)
        }

        val controllerDuration = controller.duration.takeIf { it > 0L }
            ?: currentSong?.durationMs
            ?: 0L
        val currentPos = controller.currentPosition.coerceAtLeast(0L)
        _playbackPositionMs.value = currentPos

        _playerState.update { state ->
            state.copy(
                currentSong = currentSong,
                isPlaying = controller.isPlaying,
                positionMs = currentPos,
                durationMs = controllerDuration,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                queue = queueManager.entries.map { it.song },
                orderedQueue = orderedQueue,
                currentQueueIndex = currentOrderedIdx,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode
            )
        }
    }

    private fun persistSnapshotOnly(explicitIndex: Int? = null, explicitPositionMs: Long? = null) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) return
        queueManager.persistSnapshotOnly(
            currentIndex = (explicitIndex ?: controller.currentMediaItemIndex).coerceAtLeast(0),
            positionMs = (explicitPositionMs ?: controller.currentPosition).coerceAtLeast(0L),
            playbackSource = _playerState.value.playbackSource
        )
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }
}

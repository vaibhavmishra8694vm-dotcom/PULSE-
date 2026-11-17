package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.R
import com.example.data.local.PlaybackSnapshotEntity
import com.example.data.local.QueueDao
import com.example.data.local.toQueueEntity
import com.example.data.preferences.PlaybackPreferencesRepository
import com.example.data.preferences.SettingsPreferencesRepository
import com.example.data.repository.ListeningHistoryRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.PlayerState
import com.example.domain.model.QueueItem
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.RepeatMode
import com.example.domain.model.SleepTimerMode
import com.example.domain.model.SleepTimerState
import com.example.domain.model.Song
import com.example.domain.repository.SongRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface PlayerController {
    val playerState: StateFlow<PlayerState>
    fun connect()
    fun play(
        song: Song,
        queue: List<Song>,
        playbackSource: String = PlayerState.DEFAULT_PLAYBACK_SOURCE
    )
    fun playNext(song: Song)
    fun addToQueue(song: Song)
    fun pause()
    fun resume()
    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun playQueueItem(queueId: Long)
    fun moveQueueItem(fromOrderedIndex: Int, toOrderedIndex: Int)
    fun removeQueueItem(queueId: Long): RemovedQueueItem?
    fun restoreQueueItem(removed: RemovedQueueItem)
    fun clearQueue()
    fun setSleepTimerMinutes(minutes: Int)
    fun setSleepTimerEndOfTrack()
    fun cancelSleepTimer()
    fun setAudioOutputDevice(deviceId: Int?)
    fun persistCurrentState()
    fun stop()
    fun refreshPosition()
    fun clearError()
    fun release()
}

class Media3PlayerController(
    context: Context,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val queueDao: QueueDao,
    private val settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    private val listeningHistoryRepository: ListeningHistoryRepository? = null,
    private val songRepository: SongRepository? = null
) : PlayerController {

    private data class QueueEntry(
        val queueId: Long,
        val song: Song
    )

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var activeQueueEntries: MutableList<QueueEntry> = mutableListOf()
    private var nextQueueId = 1L
    private var hasInitializedSession = false
    private var lastPeriodicPersistMs = 0L
    private var sleepTimerJob: Job? = null

    private var latestSettings: AppSettings = AppSettings()
    private var lastRecordedPlaySongId: Long? = null
    private var pendingHistorySong: Song? = null
    private var pendingListenedMs: Long = 0L
    private var lastTickTimestampMs: Long = 0L
    private var autoplayTriggeredForSongId: Long? = null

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
                lastTickTimestampMs = System.currentTimeMillis()
                val activeSong = resolveCurrentSong(mediaController)
                if (activeSong != null) {
                    maybeRecordTrackStart(activeSong)
                }
            } else {
                flushPendingListeningTime()
                persistSnapshotOnly()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                flushPendingListeningTime()
                if (_playerState.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK) {
                    mediaController?.pause()
                    clearSleepTimerInternal()
                } else if (latestSettings.autoplaySimilarTracks &&
                    mediaController?.repeatMode == Player.REPEAT_MODE_OFF
                ) {
                    triggerAutoplaySimilarTracksIfNeeded()
                }
            }
            syncStateFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushPendingListeningTime()
            lastRecordedPlaySongId = null
            autoplayTriggeredForSongId = null
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                _playerState.value.sleepTimer.mode == SleepTimerMode.END_OF_TRACK
            ) {
                mediaController?.let { controller ->
                    controller.pause()
                    controller.seekTo(0L)
                }
                clearSleepTimerInternal()
            }
            syncStateFromController()
            val activeSong = resolveCurrentSong(mediaController)
            if (activeSong != null && mediaController?.isPlaying == true) {
                lastTickTimestampMs = System.currentTimeMillis()
                maybeRecordTrackStart(activeSong)
            }
            persistSnapshotOnly()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            syncStateFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncStateFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncStateFromController()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            syncStateFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController
            val currentSong = resolveCurrentSong(controller)
            val failedTitle = currentSong?.title
                ?: controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                ?: "track"
            val hasNext = (controller?.hasNextMediaItem() == true) &&
                ((controller.mediaItemCount) > 1)
            val message = if (hasNext) {
                appContext.getString(R.string.playback_error_skip, failedTitle)
            } else {
                appContext.getString(R.string.playback_error_generic, failedTitle)
            }
            _playerState.update { it.copy(errorMessage = message, isBuffering = false) }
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
                        mediaController = null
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
                            if (!hasInitializedSession) {
                                hasInitializedSession = true
                                restorePreferencesAndSavedQueue(controller, action)
                            } else if (action != null) {
                                action(controller)
                            } else {
                                syncStateFromController()
                            }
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

    private fun restorePreferencesAndSavedQueue(
        controller: MediaController,
        pendingOnConnect: ((MediaController) -> Unit)?
    ) {
        controllerScope.launch {
            val prefs = runCatching {
                playbackPreferencesRepository.getPlaybackPreferences()
            }.getOrNull()

            if (prefs != null) {
                controller.shuffleModeEnabled = prefs.shuffleEnabled
                controller.repeatMode = prefs.repeatMode.toMedia3RepeatMode()
            }

            settingsPreferencesRepository?.let { repo ->
                runCatching { repo.getSettings() }.getOrNull()?.let { loaded ->
                    latestSettings = loaded
                    applySettingsToController(controller, loaded)
                }
            }

            if (pendingOnConnect != null) {
                pendingOnConnect(controller)
                return@launch
            }

            // Only restore saved queue if service isn't already holding active items
            if (controller.mediaItemCount == 0 && activeQueueEntries.isEmpty()) {
                val (savedItems, snapshot) = withContext(Dispatchers.IO) {
                    val items = queueDao.getSavedQueueItems()
                    val snap = queueDao.getSnapshot()
                    items to snap
                }

                if (savedItems.isNotEmpty() &&
                    controller.mediaItemCount == 0 &&
                    activeQueueEntries.isEmpty() &&
                    pendingAction == null
                ) {
                    val songs = savedItems.map { it.toDomain() }
                    val startIndex = (snapshot?.currentIndex ?: 0).coerceIn(0, songs.lastIndex)
                    val startPosition = (snapshot?.positionMs ?: 0L).coerceAtLeast(0L)
                    val restoredSource = snapshot?.playbackSource
                        ?.takeIf { it.isNotBlank() }
                        ?: PlayerState.DEFAULT_PLAYBACK_SOURCE

                    activeQueueEntries = songs.map { QueueEntry(nextQueueId++, it) }.toMutableList()
                    _playerState.update { it.copy(playbackSource = restoredSource) }
                    controller.playWhenReady = false
                    controller.setMediaItems(
                        songs.map { it.toMediaItem() },
                        startIndex,
                        startPosition
                    )
                    controller.prepare()
                    if (controller.shuffleModeEnabled && songs.size > 1) {
                        sendCustomShuffleOrder(
                            controller,
                            ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(
                                count = songs.size,
                                currentIndex = startIndex
                            )
                        )
                    }
                }
            }

            _playerState.value.activeAudioDeviceId?.let { preferredId ->
                sendAudioOutputCommand(controller, preferredId)
            }
            syncStateFromController()
        }
    }

    override fun play(song: Song, queue: List<Song>, playbackSource: String) {
        val effectiveQueue = if (queue.any { it.id == song.id }) {
            queue
        } else {
            listOf(song) + queue
        }
        val startIndex = effectiveQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val normalizedSource = playbackSource.trim().ifEmpty { PlayerState.DEFAULT_PLAYBACK_SOURCE }

        executeWhenConnected { controller ->
            lastRecordedPlaySongId = null
            autoplayTriggeredForSongId = null
            activeQueueEntries = effectiveQueue.map { QueueEntry(nextQueueId++, it) }.toMutableList()
            _playerState.update { it.copy(playbackSource = normalizedSource) }
            val mediaItems = effectiveQueue.map { it.toMediaItem() }
            controller.setMediaItems(mediaItems, startIndex, 0L)
            if (controller.shuffleModeEnabled && effectiveQueue.size > 1) {
                sendCustomShuffleOrder(
                    controller,
                    ExplicitShuffleOrder.createShuffledKeepingCurrentFirst(
                        count = effectiveQueue.size,
                        currentIndex = startIndex
                    )
                )
            }
            applySettingsToController(controller, latestSettings)
            controller.prepare()
            controller.play()

            syncStateFromController()
            lastTickTimestampMs = System.currentTimeMillis()
            maybeRecordTrackStart(song)
            persistFullQueueState(
                currentIndex = startIndex,
                positionMs = 0L,
                playbackSource = normalizedSource
            )
        }
    }

    override fun playNext(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || activeQueueEntries.isEmpty()) {
                play(song, listOf(song))
                return@executeWhenConnected
            }

            val preOrder = buildOrderedMediaIndices(controller)
            val currentMediaIdx = controller.currentMediaItemIndex
                .coerceIn(0, (controller.mediaItemCount - 1).coerceAtLeast(0))
            val insertRawIdx = (currentMediaIdx + 1).coerceIn(0, controller.mediaItemCount)

            val currentDisplayPos = preOrder.indexOf(currentMediaIdx)
            activeQueueEntries.add(
                insertRawIdx.coerceIn(0, activeQueueEntries.size),
                QueueEntry(nextQueueId++, song)
            )
            controller.addMediaItem(insertRawIdx, song.toMediaItem())

            if (controller.shuffleModeEnabled) {
                val updatedOrder = preOrder
                    .map { if (it >= insertRawIdx) it + 1 else it }
                    .toMutableList()
                val targetDisplayPos = if (currentDisplayPos >= 0) currentDisplayPos + 1 else 0
                updatedOrder.add(targetDisplayPos.coerceIn(0, updatedOrder.size), insertRawIdx)
                sendCustomShuffleOrder(controller, updatedOrder.toIntArray())
            }

            syncStateFromController()
            persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun addToQueue(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || activeQueueEntries.isEmpty()) {
                play(song, listOf(song))
                return@executeWhenConnected
            }

            val preOrder = buildOrderedMediaIndices(controller)
            val newRawIdx = activeQueueEntries.size
            activeQueueEntries.add(QueueEntry(nextQueueId++, song))
            controller.addMediaItem(song.toMediaItem())

            if (controller.shuffleModeEnabled) {
                val updatedOrder = (preOrder + newRawIdx).toIntArray()
                sendCustomShuffleOrder(controller, updatedOrder)
            }

            syncStateFromController()
            persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L)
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
                pendingAction = { readyController ->
                    if (readyController.isPlaying) readyController.pause() else readyController.play()
                }
                connect()
                return@runOnMainThread
            }
            if (controller.isPlaying) {
                controller.pause()
            } else {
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
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            }
        }
    }

    override fun previous() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            controller.seekToPrevious()
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            val clamped = positionMs.coerceAtLeast(0L)
            controller.seekTo(clamped)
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
            controllerScope.launch {
                playbackPreferencesRepository.setShuffleEnabled(newShuffle)
            }
            syncStateFromController()
        }
    }

    override fun cycleRepeatMode() {
        executeWhenConnected { controller ->
            val currentMode = controller.repeatMode.toDomainRepeatMode()
            val nextMode = currentMode.next()
            controller.repeatMode = nextMode.toMedia3RepeatMode()
            controllerScope.launch {
                playbackPreferencesRepository.setRepeatMode(nextMode)
            }
            syncStateFromController()
        }
    }

    override fun playQueueItem(queueId: Long) {
        executeWhenConnected { controller ->
            val rawIndex = activeQueueEntries.indexOfFirst { it.queueId == queueId }
            if (rawIndex !in 0 until controller.mediaItemCount) return@executeWhenConnected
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
            if (controller.mediaItemCount <= 1 || activeQueueEntries.size <= 1) return@executeWhenConnected
            val preOrder = buildOrderedMediaIndices(controller)
            if (fromOrderedIndex !in preOrder.indices || toOrderedIndex !in preOrder.indices) {
                return@executeWhenConnected
            }

            if (!controller.shuffleModeEnabled) {
                val moved = activeQueueEntries.removeAt(fromOrderedIndex)
                activeQueueEntries.add(toOrderedIndex, moved)
                controller.moveMediaItem(fromOrderedIndex, toOrderedIndex)
            } else {
                val desiredQueueIds = preOrder
                    .map { activeQueueEntries[it].queueId }
                    .toMutableList()
                val movedId = desiredQueueIds.removeAt(fromOrderedIndex)
                desiredQueueIds.add(toOrderedIndex, movedId)

                val fromRaw = preOrder[fromOrderedIndex]
                val toRaw = preOrder[toOrderedIndex]
                val movedEntry = activeQueueEntries.removeAt(fromRaw)
                activeQueueEntries.add(toRaw, movedEntry)
                controller.moveMediaItem(fromRaw, toRaw)

                val newRawOrder = desiredQueueIds.mapNotNull { targetId ->
                    activeQueueEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
                }.toIntArray()
                if (newRawOrder.size == activeQueueEntries.size) {
                    sendCustomShuffleOrder(controller, newRawOrder)
                }
            }

            syncStateFromController()
            persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun removeQueueItem(queueId: Long): RemovedQueueItem? {
        val controller = mediaController ?: return null
        if (activeQueueEntries.isEmpty() || controller.mediaItemCount == 0) return null

        val preOrder = buildOrderedMediaIndices(controller)
        val orderedIdx = preOrder.indexOfFirst { rawIdx ->
            rawIdx in activeQueueEntries.indices && activeQueueEntries[rawIdx].queueId == queueId
        }
        if (orderedIdx !in preOrder.indices) return null

        val rawIdx = preOrder[orderedIdx]
        val removedEntry = activeQueueEntries[rawIdx]
        val currentRawIdx = controller.currentMediaItemIndex
        val wasCurrent = rawIdx == currentRawIdx
        val prevPositionMs = if (wasCurrent) controller.currentPosition.coerceAtLeast(0L) else 0L
        val wasPlaying = controller.isPlaying

        if (activeQueueEntries.size <= 1) {
            stop()
            return RemovedQueueItem(
                song = removedEntry.song,
                orderedIndex = orderedIdx,
                wasCurrent = wasCurrent,
                previousPositionMs = prevPositionMs
            )
        }

        val remainingOrderedQueueIds = preOrder
            .filterIndexed { index, _ -> index != orderedIdx }
            .map { activeQueueEntries[it].queueId }

        val nextQueueIdToPlay = if (wasCurrent) {
            val nextOrderedIdx = if (orderedIdx < preOrder.lastIndex) orderedIdx + 1 else 0
            activeQueueEntries[preOrder[nextOrderedIdx]].queueId
        } else {
            null
        }

        activeQueueEntries.removeAt(rawIdx)
        controller.removeMediaItem(rawIdx)

        if (controller.shuffleModeEnabled) {
            val newRawOrder = remainingOrderedQueueIds.mapNotNull { targetId ->
                activeQueueEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
            }.toIntArray()
            if (newRawOrder.size == activeQueueEntries.size) {
                sendCustomShuffleOrder(controller, newRawOrder)
            }
        }

        if (wasCurrent && nextQueueIdToPlay != null) {
            val nextRawIdx = activeQueueEntries.indexOfFirst { it.queueId == nextQueueIdToPlay }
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
        persistFullQueueState(
            currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = controller.currentPosition.coerceAtLeast(0L)
        )

        return RemovedQueueItem(
            song = removedEntry.song,
            orderedIndex = orderedIdx,
            wasCurrent = wasCurrent,
            previousPositionMs = prevPositionMs
        )
    }

    override fun restoreQueueItem(removed: RemovedQueueItem) {
        executeWhenConnected { controller ->
            if (activeQueueEntries.isEmpty() || controller.mediaItemCount == 0) {
                activeQueueEntries = mutableListOf(QueueEntry(nextQueueId++, removed.song))
                controller.playWhenReady = removed.wasCurrent
                controller.setMediaItems(
                    listOf(removed.song.toMediaItem()),
                    0,
                    removed.previousPositionMs.coerceAtLeast(0L)
                )
                controller.prepare()
                if (removed.wasCurrent) {
                    controller.play()
                }
                syncStateFromController()
                persistFullQueueState(0, removed.previousPositionMs.coerceAtLeast(0L))
                return@executeWhenConnected
            }

            val preOrder = buildOrderedMediaIndices(controller)
            val preOrderQueueIds = preOrder.map { activeQueueEntries[it].queueId }.toMutableList()
            val newEntry = QueueEntry(nextQueueId++, removed.song)

            if (!controller.shuffleModeEnabled) {
                val insertIdx = removed.orderedIndex.coerceIn(0, activeQueueEntries.size)
                activeQueueEntries.add(insertIdx, newEntry)
                controller.addMediaItem(insertIdx, removed.song.toMediaItem())
            } else {
                val insertDisplayIdx = removed.orderedIndex.coerceIn(0, preOrderQueueIds.size)
                activeQueueEntries.add(newEntry)
                controller.addMediaItem(removed.song.toMediaItem())
                preOrderQueueIds.add(insertDisplayIdx, newEntry.queueId)
                val newRawOrder = preOrderQueueIds.mapNotNull { targetId ->
                    activeQueueEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
                }.toIntArray()
                if (newRawOrder.size == activeQueueEntries.size) {
                    sendCustomShuffleOrder(controller, newRawOrder)
                }
            }

            syncStateFromController()
            persistFullQueueState(
                currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun clearQueue() {
        stop()
    }

    override fun setSleepTimerMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        sleepTimerJob?.cancel()
        val totalMs = minutes * 60_000L
        _playerState.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    mode = SleepTimerMode.DURATION,
                    remainingMs = totalMs,
                    totalDurationMs = totalMs
                )
            )
        }
        sleepTimerJob = controllerScope.launch {
            val endTimeMs = System.currentTimeMillis() + totalMs
            while (isActive) {
                val remaining = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _playerState.update { state ->
                    if (state.sleepTimer.mode != SleepTimerMode.DURATION) {
                        state
                    } else {
                        state.copy(
                            sleepTimer = state.sleepTimer.copy(remainingMs = remaining)
                        )
                    }
                }
                if (remaining <= 0L) {
                    mediaController?.pause()
                    persistSnapshotOnly()
                    clearSleepTimerInternal()
                    break
                }
                delay(1_000L)
            }
        }
    }

    override fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _playerState.update {
            it.copy(
                sleepTimer = SleepTimerState(mode = SleepTimerMode.END_OF_TRACK)
            )
        }
    }

    override fun cancelSleepTimer() {
        clearSleepTimerInternal()
    }

    override fun setAudioOutputDevice(deviceId: Int?) {
        _playerState.update { it.copy(activeAudioDeviceId = deviceId) }
        executeWhenConnected { controller ->
            sendAudioOutputCommand(controller, deviceId)
        }
    }

    override fun persistCurrentState() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (activeQueueEntries.isEmpty() || controller.mediaItemCount == 0) return@runOnMainThread
            persistSnapshotOnly(
                explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                explicitPositionMs = controller.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    override fun stop() {
        runOnMainThread {
            pendingAction = null
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            activeQueueEntries.clear()
            val preservedShuffle = mediaController?.shuffleModeEnabled ?: _playerState.value.shuffleEnabled
            val preservedRepeat = mediaController?.repeatMode?.toDomainRepeatMode()
                ?: _playerState.value.repeatMode
            val preservedDeviceId = _playerState.value.activeAudioDeviceId
            mediaController?.let { controller ->
                controller.stop()
                controller.clearMediaItems()
            }
            _playerState.value = PlayerState(
                shuffleEnabled = preservedShuffle,
                repeatMode = preservedRepeat,
                activeAudioDeviceId = preservedDeviceId
            )
            controllerScope.launch(Dispatchers.IO) {
                queueDao.clearAllQueueState()
            }
        }
    }

    override fun refreshPosition() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (controller.mediaItemCount == 0) return@runOnMainThread
            val currentPos = controller.currentPosition.coerceAtLeast(0L)
            val controllerDuration = controller.duration.takeIf { it > 0L }
            _playerState.update { state ->
                state.copy(
                    positionMs = currentPos,
                    durationMs = controllerDuration ?: state.durationMs
                )
            }
            val now = System.currentTimeMillis()
            if (controller.isPlaying) {
                val activeSong = resolveCurrentSong(controller)
                if (activeSong != null && lastTickTimestampMs > 0L) {
                    val delta = (now - lastTickTimestampMs).coerceIn(0L, 2_000L)
                    if (delta > 0L && !latestSettings.privateSession) {
                        pendingHistorySong = activeSong
                        pendingListenedMs += delta
                        if (pendingListenedMs >= 3_000L) {
                            flushPendingListeningTime()
                        }
                    }
                }
                lastTickTimestampMs = now
            }
            if (controller.isPlaying && now - lastPeriodicPersistMs >= 5_000L) {
                lastPeriodicPersistMs = now
                persistSnapshotOnly(
                    explicitIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
                    explicitPositionMs = currentPos
                )
            }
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

    private fun maybeRecordTrackStart(song: Song) {
        if (latestSettings.privateSession) return
        if (lastRecordedPlaySongId == song.id) return
        lastRecordedPlaySongId = song.id
        pendingHistorySong = song
        val repo = listeningHistoryRepository ?: return
        controllerScope.launch {
            repo.recordTrackStarted(song)
        }
    }

    private fun flushPendingListeningTime() {
        val song = pendingHistorySong ?: return
        val delta = pendingListenedMs
        pendingListenedMs = 0L
        if (delta <= 0L || latestSettings.privateSession) return
        val repo = listeningHistoryRepository ?: return
        controllerScope.launch {
            repo.addListeningDuration(song, delta)
        }
    }

    private fun triggerAutoplaySimilarTracksIfNeeded() {
        val repo = songRepository ?: return
        val currentSong = resolveCurrentSong(mediaController) ?: return
        if (autoplayTriggeredForSongId == currentSong.id) return
        autoplayTriggeredForSongId = currentSong.id
        val queuedIds = activeQueueEntries.map { it.song.id }.toSet()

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
            val candidates = (sameArtist + sameAlbum + remaining)
                .distinctBy { it.id }
                .take(15)
            if (candidates.isEmpty()) return@launch

            play(
                song = candidates.first(),
                queue = candidates,
                playbackSource = "Autoplay Similar"
            )
        }
    }

    override fun clearError() {
        _playerState.update { it.copy(errorMessage = null) }
    }

    override fun release() {
        runOnMainThread {
            pendingAction = null
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            mediaController?.removeListener(playerListener)
            mediaController = null
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controllerFuture = null
        }
    }

    private fun clearSleepTimerInternal() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _playerState.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    private fun sendAudioOutputCommand(controller: MediaController, deviceId: Int?) {
        val args = Bundle().apply {
            putInt(
                AudioOutputHelper.EXTRA_AUDIO_DEVICE_ID,
                deviceId ?: AudioOutputHelper.DEVICE_ID_DEFAULT
            )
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

    private fun sendCustomShuffleOrder(
        controller: MediaController,
        orderedRawIndices: IntArray
    ) {
        val args = Bundle().apply {
            putIntArray(ExplicitShuffleOrder.EXTRA_SHUFFLE_ORDER, orderedRawIndices)
        }
        controller.sendCustomCommand(
            SessionCommand(ExplicitShuffleOrder.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY),
            args
        )
    }

    private fun buildOrderedMediaIndices(controller: MediaController): List<Int> {
        val count = controller.mediaItemCount
        if (count == 0) return emptyList()
        val timeline = controller.currentTimeline
        if (timeline.isEmpty || timeline.windowCount != count) {
            return (0 until count).toList()
        }
        val shuffle = controller.shuffleModeEnabled
        val ordered = ArrayList<Int>(count)
        val visited = HashSet<Int>(count)
        var idx = timeline.getFirstWindowIndex(shuffle)
        while (idx != C.INDEX_UNSET && idx in 0 until count && visited.add(idx)) {
            ordered.add(idx)
            idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, shuffle)
        }
        for (i in 0 until count) {
            if (visited.add(i)) {
                ordered.add(i)
            }
        }
        return ordered
    }

    private fun syncStateFromController() {
        val controller = mediaController ?: return
        val shuffleEnabled = controller.shuffleModeEnabled
        val repeatMode = controller.repeatMode.toDomainRepeatMode()

        if (controller.mediaItemCount == 0) {
            activeQueueEntries.clear()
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

        // Reconcile activeQueueEntries if controller has items not yet tracked (e.g., process restart)
        if (activeQueueEntries.size != controller.mediaItemCount) {
            val fallbackSongs = buildQueueFromController(controller)
            activeQueueEntries = fallbackSongs.map { QueueEntry(nextQueueId++, it) }.toMutableList()
        }

        val orderedRawIndices = buildOrderedMediaIndices(controller)
        val orderedQueue = orderedRawIndices.mapNotNull { rawIdx ->
            activeQueueEntries.getOrNull(rawIdx)?.let { entry ->
                QueueItem(
                    queueId = entry.queueId,
                    mediaIndex = rawIdx,
                    song = entry.song
                )
            }
        }

        val currentMediaIdx = controller.currentMediaItemIndex
        val currentOrderedIdx = orderedQueue.indexOfFirst { it.mediaIndex == currentMediaIdx }
        val currentSong = if (currentOrderedIdx in orderedQueue.indices) {
            orderedQueue[currentOrderedIdx].song
        } else {
            resolveCurrentSong(controller)
        }

        val controllerDuration = controller.duration.takeIf { it > 0L }
            ?: currentSong?.durationMs
            ?: 0L
        val currentPos = controller.currentPosition.coerceAtLeast(0L)

        _playerState.update { state ->
            state.copy(
                currentSong = currentSong,
                isPlaying = controller.isPlaying,
                positionMs = currentPos,
                durationMs = controllerDuration,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                queue = activeQueueEntries.map { it.song },
                orderedQueue = orderedQueue,
                currentQueueIndex = currentOrderedIdx,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode
            )
        }
    }

    private fun persistFullQueueState(
        currentIndex: Int,
        positionMs: Long,
        playbackSource: String = _playerState.value.playbackSource
    ) {
        val snapshotSongs = activeQueueEntries.map { it.song }
        val safeIndex = if (snapshotSongs.isEmpty()) 0 else currentIndex.coerceIn(0, snapshotSongs.lastIndex)
        val safePos = positionMs.coerceAtLeast(0L)
        controllerScope.launch(Dispatchers.IO) {
            if (snapshotSongs.isEmpty()) {
                queueDao.clearAllQueueState()
            } else {
                val entities = snapshotSongs.mapIndexed { idx, song -> song.toQueueEntity(idx) }
                queueDao.saveQueueState(
                    items = entities,
                    snapshot = PlaybackSnapshotEntity(
                        id = 0,
                        currentIndex = safeIndex,
                        positionMs = safePos,
                        playbackSource = playbackSource
                    )
                )
            }
        }
    }

    private fun persistSnapshotOnly(
        explicitIndex: Int? = null,
        explicitPositionMs: Long? = null
    ) {
        val controller = mediaController ?: return
        if (activeQueueEntries.isEmpty() || controller.mediaItemCount == 0) return
        val safeIndex = (explicitIndex ?: controller.currentMediaItemIndex)
            .coerceIn(0, activeQueueEntries.lastIndex)
        val safePos = (explicitPositionMs ?: controller.currentPosition).coerceAtLeast(0L)
        val playbackSource = _playerState.value.playbackSource
        controllerScope.launch(Dispatchers.IO) {
            queueDao.upsertSnapshot(
                PlaybackSnapshotEntity(
                    id = 0,
                    currentIndex = safeIndex,
                    positionMs = safePos,
                    playbackSource = playbackSource
                )
            )
        }
    }

    private fun resolveCurrentSong(controller: MediaController?): Song? {
        if (controller == null || controller.mediaItemCount == 0) return null
        val index = controller.currentMediaItemIndex
        val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()

        if (index in activeQueueEntries.indices) {
            val candidate = activeQueueEntries[index].song
            if (mediaId == null || candidate.id == mediaId) {
                return candidate
            }
        }
        if (mediaId != null) {
            activeQueueEntries.firstOrNull { it.song.id == mediaId }?.song?.let { return it }
        }
        return controller.currentMediaItem?.toSongFallback()
    }

    private fun buildQueueFromController(controller: MediaController): List<Song> {
        val items = mutableListOf<Song>()
        for (i in 0 until controller.mediaItemCount) {
            controller.getMediaItemAt(i).toSongFallback()?.let { items.add(it) }
        }
        return items
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

private fun RepeatMode.toMedia3RepeatMode(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}

private fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

private fun Song.toMediaItem(): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setIsPlayable(true)
        .setIsBrowsable(false)

    albumArtUri?.let { art ->
        metadataBuilder.setArtworkUri(Uri.parse(art))
    }

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(Uri.parse(contentUri))
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

private fun MediaItem.toSongFallback(): Song? {
    val songId = mediaId.toLongOrNull() ?: return null
    val meta = mediaMetadata
    return Song(
        id = songId,
        title = meta.title?.toString() ?: "Track #$songId",
        artist = meta.artist?.toString() ?: "Unknown Artist",
        album = meta.albumTitle?.toString() ?: "Unknown Album",
        durationMs = 0L,
        albumArtUri = meta.artworkUri?.toString(),
        contentUri = localConfiguration?.uri?.toString().orEmpty()
    )
}

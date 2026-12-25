package com.pulse.player.player

import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import com.pulse.player.R
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Media3PlayerController.restoreSessionOnConnectInternal(
    controller: MediaController,
    pendingOnConnect: ((MediaController) -> Unit)?
) {
    controllerScope.launch {
        if (!hasInitializedSession || controller.mediaItemCount == 0) {
            hasInitializedSession = true
            runCatchingCancellable { playbackPreferencesRepository.getPlaybackPreferences() }.getOrNull()?.let { prefs ->
                controller.shuffleModeEnabled = prefs.shuffleEnabled
                controller.repeatMode = prefs.repeatMode.toMedia3RepeatMode()
            }
        }

        settingsPreferencesRepository?.let { repo ->
            runCatchingCancellable { repo.getSettings() }.getOrNull()?.let { loaded ->
                latestSettings = loaded
            }
        }
        applySettingsToController(controller, latestSettings)

        if (controller.mediaItemCount == 0) {
            val memorySongs = queueManager.entries.map { it.song }
            if (memorySongs.isNotEmpty()) {
                val savedPos = playerStateFlow.value.positionMs.coerceAtLeast(0L)
                val currentId = playerStateFlow.value.currentSong?.id
                val rawIdx = memorySongs.indexOfFirst { it.id == currentId }
                    .takeIf { it >= 0 }
                    ?: playerStateFlow.value.currentQueueIndex.coerceIn(0, memorySongs.lastIndex)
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
                    playerStateFlow.update { it.copy(playbackSource = plan.playbackSource) }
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

        playerStateFlow.value.activeAudioDeviceId?.let { sendAudioOutputCommand(controller, it) }
        if (pendingOnConnect != null) {
            pendingOnConnect(controller)
        } else {
            syncStateFromControllerInternal()
        }
    }
}

internal fun Media3PlayerController.reconcileLibrarySongsInternal(validSongIds: Set<Long>) {
    runOnMainThread {
        val controller = mediaController ?: return@runOnMainThread
        if (queueManager.isEmpty || controller.mediaItemCount == 0) return@runOnMainThread

        val entries = queueManager.entries
        val missingEntries = entries.filter { it.song.id >= 0L && it.song.id !in validSongIds }
        if (missingEntries.isEmpty()) return@runOnMainThread

        val currentSong = queueManager.resolveCurrentSong(controller)
        val currentMissing = currentSong != null && currentSong.id >= 0L && currentSong.id !in validSongIds

        if (!currentMissing) {
            // Only upcoming/previous tracks were deleted; prune cleanly without interrupting active audio
            missingEntries.asReversed().forEach { missing ->
                removeQueueItem(missing.queueId)
            }
            return@runOnMainThread
        }

        val orderedQueue = playerStateFlow.value.orderedQueue
        val currentOrdIdx = playerStateFlow.value.currentQueueIndex
        val nextValidSong = (
            orderedQueue.drop((currentOrdIdx + 1).coerceAtLeast(0)) +
                orderedQueue.take(currentOrdIdx.coerceAtLeast(0))
            )
            .map { it.song }
            .firstOrNull { it.id < 0L || it.id in validSongIds }

        val remainingSongs = entries.map { it.song }.filter { it.id < 0L || it.id in validSongIds }
        if (remainingSongs.isEmpty() || nextValidSong == null) {
            val removedTitle = currentSong?.title ?: "Track"
            stop()
            playerStateFlow.update {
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
        syncStateFromControllerInternal()
        queueManager.persistFullQueueState(nextRawIdx, 0L, playerStateFlow.value.playbackSource)
        playerStateFlow.update {
            it.copy(
                errorMessage = appContext.getString(
                    R.string.playback_error_removed_skipped,
                    currentSong?.title ?: "Track"
                )
            )
        }
    }
}

internal fun Media3PlayerController.removeSongFromQueuePermanentlyInternal(songId: Long) {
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
                    playbackSource = playerStateFlow.value.playbackSource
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

        val orderedQueue = playerStateFlow.value.orderedQueue
        val currentOrdIdx = playerStateFlow.value.currentQueueIndex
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
        syncStateFromControllerInternal()
        queueManager.persistFullQueueState(nextRawIdx, 0L, playerStateFlow.value.playbackSource)
    }
}

internal fun Media3PlayerController.applySettingsToController(
    controller: MediaController,
    settings: AppSettings
) {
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

internal fun Media3PlayerController.triggerAutoplaySimilarTracksIfNeededInternal() {
    val repo = songRepository ?: return
    val currentSong = queueManager.resolveCurrentSong(mediaController) ?: return
    if (currentSong.id < 0L) return
    if (autoplayTriggeredForSongId == currentSong.id) return
    autoplayTriggeredForSongId = currentSong.id
    val queuedIds = queueManager.entries.map { it.song.id }.toSet()

    controllerScope.launch {
        val allLibrarySongs = runCatchingCancellable { repo.observeSongs().first() }.getOrNull().orEmpty()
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

internal fun sendAudioOutputCommand(controller: MediaController, deviceId: Int?) {
    val args = Bundle().apply {
        putInt(AudioOutputHelper.EXTRA_AUDIO_DEVICE_ID, deviceId ?: AudioOutputHelper.DEVICE_ID_DEFAULT)
    }
    controller.sendCustomCommand(
        SessionCommand(AudioOutputHelper.ACTION_SET_AUDIO_OUTPUT, Bundle.EMPTY),
        args
    )
}

internal fun sendCustomShuffleOrder(controller: MediaController, orderedRawIndices: IntArray) {
    val args = Bundle().apply {
        putIntArray(ExplicitShuffleOrder.EXTRA_SHUFFLE_ORDER, orderedRawIndices)
    }
    controller.sendCustomCommand(
        SessionCommand(ExplicitShuffleOrder.ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY),
        args
    )
}

internal fun Media3PlayerController.syncStateFromControllerInternal() {
    val controller = mediaController ?: return
    val shuffleEnabled = controller.shuffleModeEnabled
    val repeatMode = controller.repeatMode.toDomainRepeatMode()

    if (controller.mediaItemCount == 0) {
        queueManager.clearEntries()
        playbackPositionFlow.value = 0L
        playerStateFlow.update { state ->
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
    playbackPositionFlow.value = currentPos

    playerStateFlow.update { state ->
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

internal fun Media3PlayerController.persistSnapshotOnlyInternal(
    explicitIndex: Int? = null,
    explicitPositionMs: Long? = null
) {
    val controller = mediaController ?: return
    if (controller.mediaItemCount == 0) return
    queueManager.persistSnapshotOnly(
        currentIndex = (explicitIndex ?: controller.currentMediaItemIndex).coerceAtLeast(0),
        positionMs = (explicitPositionMs ?: controller.currentPosition).coerceAtLeast(0L),
        playbackSource = playerStateFlow.value.playbackSource
    )
}

package com.vgm.player.player

import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.Song
import kotlinx.coroutines.flow.StateFlow

interface PlayerController {
    val playerState: StateFlow<PlayerState>
    val playbackPositionMs: StateFlow<Long>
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
    fun reconcileLibrarySongs(validSongIds: Set<Long>) = Unit
    fun removeSongFromQueuePermanently(songId: Long) = Unit
    fun stop()
    fun refreshPosition()
    fun clearError()
    fun release()
}

package com.pulse.player.player

import com.pulse.player.data.repository.ListeningHistoryRepository
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class ListeningHistoryTracker(
    private val scope: CoroutineScope,
    private val listeningHistoryRepository: ListeningHistoryRepository?,
    private val isPrivateSession: () -> Boolean
) {
    private var lastRecordedPlaySongId: Long? = null
    private var pendingHistorySong: Song? = null
    private var pendingListenedMs: Long = 0L
    private var lastTickTimestampMs: Long = 0L

    fun resetTrackDeduplication() {
        lastRecordedPlaySongId = null
    }

    fun markPlaybackTickNow(nowMs: Long = System.currentTimeMillis()) {
        lastTickTimestampMs = nowMs
    }

    fun recordTrackStarted(song: Song) {
        if (isPrivateSession()) return
        if (lastRecordedPlaySongId == song.id) return
        lastRecordedPlaySongId = song.id
        pendingHistorySong = song
        val repo = listeningHistoryRepository ?: return
        scope.launch {
            repo.recordTrackStarted(song)
        }
    }

    fun accumulateTick(activeSong: Song?, nowMs: Long = System.currentTimeMillis()) {
        if (activeSong != null && lastTickTimestampMs > 0L) {
            val delta = (nowMs - lastTickTimestampMs).coerceIn(0L, 2_000L)
            if (delta > 0L && !isPrivateSession()) {
                pendingHistorySong = activeSong
                pendingListenedMs += delta
                if (pendingListenedMs >= 3_000L) {
                    flush()
                }
            }
        }
        lastTickTimestampMs = nowMs
    }

    fun flush() {
        val song = pendingHistorySong ?: return
        val delta = pendingListenedMs
        pendingListenedMs = 0L
        if (delta <= 0L || isPrivateSession()) return
        val repo = listeningHistoryRepository ?: return
        scope.launch {
            repo.addListeningDuration(song, delta)
        }
    }
}

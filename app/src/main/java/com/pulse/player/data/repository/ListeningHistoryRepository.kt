package com.pulse.player.data.repository

import com.pulse.player.data.local.HistoryDao
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.domain.model.ListeningStats
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface ListeningHistoryRepository {
    fun observeRecentPlays(limit: Int = 50): Flow<List<RecentPlayRecord>> = emptyFlow()
    fun observeListeningStats(librarySongsCountFlow: Flow<Int>): Flow<ListeningStats> = emptyFlow()
    suspend fun recordTrackStarted(song: Song) = Unit
    suspend fun addListeningDuration(song: Song, deltaMs: Long) = Unit
    suspend fun clearAllHistoryAndStats() = Unit
}

class RoomListeningHistoryRepository(
    private val historyDao: HistoryDao,
    private val settingsPreferencesRepository: SettingsPreferencesRepository,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ListeningHistoryRepository {

    override fun observeRecentPlays(limit: Int): Flow<List<RecentPlayRecord>> {
        return historyDao.observeRecentPlays(limit).map { rows ->
            rows.map { it.toRecentPlayRecord() }
        }
    }

    override fun observeListeningStats(librarySongsCountFlow: Flow<Int>): Flow<ListeningStats> {
        return combine(
            librarySongsCountFlow,
            historyDao.observeTotalListeningMs(),
            historyDao.observeTotalPlayCount(),
            historyDao.observeMostPlayedSongs(10),
            historyDao.observeTopArtists(8)
        ) { totalLibraryTracks, totalListeningMs, totalPlays, topSongs, topArtists ->
            ListeningStats(
                totalTracksInLibrary = totalLibraryTracks,
                totalListeningMs = totalListeningMs,
                totalPlays = totalPlays,
                mostPlayedSongs = topSongs.map { it.toMostPlayedSongStat() },
                topArtists = topArtists.map { it.toDomain() }
            )
        }
    }

    override suspend fun recordTrackStarted(song: Song) {
        val isPrivate = settingsPreferencesRepository.getSettings().privateSession
        if (isPrivate) return
        withContext(Dispatchers.IO) {
            historyDao.recordTrackStart(song = song, timestampMs = clockMs())
        }
    }

    override suspend fun addListeningDuration(song: Song, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val isPrivate = settingsPreferencesRepository.getSettings().privateSession
        if (isPrivate) return
        withContext(Dispatchers.IO) {
            historyDao.addListeningDuration(song = song, deltaMs = deltaMs, timestampMs = clockMs())
        }
    }

    override suspend fun clearAllHistoryAndStats() {
        withContext(Dispatchers.IO) {
            historyDao.clearAllHistoryAndStats()
        }
    }
}

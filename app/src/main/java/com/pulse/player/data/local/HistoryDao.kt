package com.pulse.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.TopArtistStat
import kotlinx.coroutines.flow.Flow

data class ArtistStatsRow(
    val artist: String,
    val playCount: Int,
    val totalListenedMs: Long,
    val sampleArtUri: String?
) {
    fun toDomain(): TopArtistStat = TopArtistStat(
        artist = artist,
        playCount = playCount,
        totalListenedMs = totalListenedMs,
        sampleArtUri = sampleArtUri
    )
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY playedAtMs DESC LIMIT :limit")
    fun observeRecentPlays(limit: Int = 50): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM song_play_stats ORDER BY playCount DESC, totalListenedMs DESC LIMIT :limit")
    fun observeMostPlayedSongs(limit: Int = 10): Flow<List<SongPlayStatsEntity>>

    @Query(
        """
        SELECT MAX(artist) AS artist,
               SUM(playCount) AS playCount,
               SUM(totalListenedMs) AS totalListenedMs,
               MAX(albumArtUri) AS sampleArtUri
        FROM song_play_stats
        GROUP BY LOWER(artist)
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
        """
    )
    fun observeTopArtists(limit: Int = 8): Flow<List<ArtistStatsRow>>

    @Query("SELECT COALESCE(SUM(totalListenedMs), 0) FROM song_play_stats")
    fun observeTotalListeningMs(): Flow<Long>

    @Query("SELECT COALESCE(SUM(playCount), 0) FROM song_play_stats")
    fun observeTotalPlayCount(): Flow<Int>

    @Query("SELECT * FROM song_play_stats WHERE songId = :songId LIMIT 1")
    suspend fun getSongStat(songId: Long): SongPlayStatsEntity?

    @Insert
    suspend fun insertHistoryEntry(entry: PlaybackHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongStat(stat: SongPlayStatsEntity)

    @Query("DELETE FROM playback_history WHERE id NOT IN (SELECT id FROM playback_history ORDER BY playedAtMs DESC LIMIT :keepLimit)")
    suspend fun trimOldHistory(keepLimit: Int = 200)

    @Query("DELETE FROM playback_history WHERE songId = :songId")
    suspend fun deleteHistoryForSong(songId: Long)

    @Query("DELETE FROM song_play_stats WHERE songId = :songId")
    suspend fun deleteStatsForSong(songId: Long)

    @Transaction
    suspend fun deleteSongHistoryAndStats(songId: Long) {
        deleteHistoryForSong(songId)
        deleteStatsForSong(songId)
    }

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Query("DELETE FROM song_play_stats")
    suspend fun clearStats()

    @Transaction
    suspend fun recordTrackStart(song: Song, timestampMs: Long) {
        insertHistoryEntry(
            PlaybackHistoryEntity(
                songId = song.id,
                title = song.title,
                artist = song.artist,
                album = song.album,
                albumArtUri = song.albumArtUri,
                contentUri = song.contentUri,
                durationMs = song.durationMs,
                playedAtMs = timestampMs
            )
        )
        trimOldHistory(keepLimit = 200)

        val existing = getSongStat(song.id)
        upsertSongStat(
            SongPlayStatsEntity(
                songId = song.id,
                title = song.title,
                artist = song.artist,
                album = song.album,
                albumArtUri = song.albumArtUri ?: existing?.albumArtUri,
                playCount = (existing?.playCount ?: 0) + 1,
                totalListenedMs = existing?.totalListenedMs ?: 0L,
                lastPlayedAtMs = timestampMs
            )
        )
    }

    @Transaction
    suspend fun addListeningDuration(song: Song, deltaMs: Long, timestampMs: Long) {
        if (deltaMs <= 0L) return
        val existing = getSongStat(song.id)
        upsertSongStat(
            SongPlayStatsEntity(
                songId = song.id,
                title = song.title,
                artist = song.artist,
                album = song.album,
                albumArtUri = song.albumArtUri ?: existing?.albumArtUri,
                playCount = existing?.playCount ?: 1,
                totalListenedMs = (existing?.totalListenedMs ?: 0L) + deltaMs,
                lastPlayedAtMs = timestampMs
            )
        )
    }

    @Transaction
    suspend fun clearAllHistoryAndStats() {
        clearHistory()
        clearStats()
    }
}

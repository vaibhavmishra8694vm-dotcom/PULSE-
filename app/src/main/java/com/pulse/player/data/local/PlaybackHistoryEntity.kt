package com.pulse.player.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.RecentPlayRecord

@Entity(
    tableName = "playback_history",
    indices = [
        Index(value = ["songId"]),
        Index(value = ["playedAtMs"])
    ]
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: String?,
    val contentUri: String,
    val durationMs: Long,
    val playedAtMs: Long
) {
    fun toRecentPlayRecord(): RecentPlayRecord = RecentPlayRecord(
        historyId = id,
        songId = songId,
        title = title,
        artist = artist,
        album = album,
        albumArtUri = albumArtUri,
        contentUri = contentUri,
        durationMs = durationMs,
        playedAtMs = playedAtMs
    )
}

@Entity(
    tableName = "song_play_stats",
    indices = [
        Index(value = ["lastPlayedAtMs"])
    ]
)
data class SongPlayStatsEntity(
    @PrimaryKey val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: String?,
    val playCount: Int,
    val totalListenedMs: Long,
    val lastPlayedAtMs: Long
) {
    fun toMostPlayedSongStat(): MostPlayedSongStat = MostPlayedSongStat(
        songId = songId,
        title = title,
        artist = artist,
        album = album,
        albumArtUri = albumArtUri,
        playCount = playCount,
        totalListenedMs = totalListenedMs
    )
}

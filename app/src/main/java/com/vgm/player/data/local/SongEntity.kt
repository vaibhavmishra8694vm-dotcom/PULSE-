package com.vgm.player.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.vgm.player.domain.model.Song

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val albumArtUri: String?,
    val contentUri: String,
    val dateAddedSeconds: Long,
    val sizeBytes: Long = 0L,
    val mimeType: String? = null,
    val bitrateBps: Int? = null,
    val filePath: String? = null,
    val lastScannedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): Song = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        albumArtUri = albumArtUri,
        contentUri = contentUri,
        dateAddedSeconds = dateAddedSeconds,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        bitrateBps = bitrateBps,
        filePath = filePath
    )
}

fun Song.toEntity(scanTimestamp: Long = System.currentTimeMillis()): SongEntity = SongEntity(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    albumArtUri = albumArtUri,
    contentUri = contentUri,
    dateAddedSeconds = dateAddedSeconds,
    sizeBytes = sizeBytes,
    mimeType = mimeType,
    bitrateBps = bitrateBps,
    filePath = filePath,
    lastScannedAt = scanTimestamp
)

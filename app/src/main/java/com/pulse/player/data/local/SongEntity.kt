package com.pulse.player.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pulse.player.domain.model.Song

data class SongScanMeta(
    val id: Long,
    val dateModifiedSeconds: Long,
    val sizeBytes: Long
)

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["artistId"]),
        Index(value = ["dateAddedSeconds"]),
        Index(value = ["folderPath"])
    ]
)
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
    val lastScannedAt: Long = System.currentTimeMillis(),
    val albumId: Long = 0L,
    val artistId: Long = 0L,
    val folderPath: String = "",
    val dateModifiedSeconds: Long = 0L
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
        filePath = filePath,
        albumId = albumId,
        artistId = artistId,
        folderPath = folderPath,
        dateModifiedSeconds = dateModifiedSeconds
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
    lastScannedAt = scanTimestamp,
    albumId = albumId,
    artistId = artistId,
    folderPath = folderPath,
    dateModifiedSeconds = dateModifiedSeconds
)

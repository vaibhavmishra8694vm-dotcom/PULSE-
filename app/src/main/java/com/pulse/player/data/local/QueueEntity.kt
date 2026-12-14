package com.pulse.player.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.Song

@Entity(tableName = "saved_queue_items")
data class QueueItemEntity(
    @PrimaryKey
    val position: Int,
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val albumArtUri: String?,
    val contentUri: String,
    val dateAddedSeconds: Long,
    val sizeBytes: Long,
    val mimeType: String?,
    val bitrateBps: Int?,
    val filePath: String?
) {
    fun toDomain(): Song = Song(
        id = songId,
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

fun Song.toQueueEntity(position: Int): QueueItemEntity = QueueItemEntity(
    position = position,
    songId = id,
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

@Entity(tableName = "playback_snapshot")
data class PlaybackSnapshotEntity(
    @PrimaryKey
    val id: Int = 0,
    val currentIndex: Int,
    val positionMs: Long,
    val playbackSource: String = PlayerState.DEFAULT_PLAYBACK_SOURCE
)

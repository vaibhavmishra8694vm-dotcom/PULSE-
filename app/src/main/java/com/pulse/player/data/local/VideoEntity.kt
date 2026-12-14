package com.pulse.player.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoBookmark
import com.pulse.player.domain.model.VideoTrackPrefs

data class VideoScanMeta(
    val id: Long,
    val dateModifiedSeconds: Long,
    val sizeBytes: Long
)

@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["folderPath"]),
        Index(value = ["dateAddedSeconds"])
    ]
)
data class VideoEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val folderName: String,
    val folderPath: String,
    val dateAddedSeconds: Long,
    val contentUri: String,
    val mimeType: String? = null,
    val filePath: String? = null,
    val dateModifiedSeconds: Long = 0L
)

@Entity(tableName = "video_progress")
data class VideoProgressEntity(
    @PrimaryKey val videoId: Long,
    val positionMs: Long
)

@Entity(
    tableName = "video_bookmarks",
    indices = [Index(value = ["videoId"])]
)
data class VideoBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoId: Long,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "video_favorites",
    indices = [Index(value = ["favoritedAtMs"])]
)
data class VideoFavoriteEntity(
    @PrimaryKey val videoId: Long,
    val favoritedAtMs: Long
)

@Entity(tableName = "video_track_prefs")
data class VideoTrackPrefsEntity(
    @PrimaryKey val videoId: Long,
    val subtitleDisabled: Boolean = false,
    val subtitleTrackKey: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val audioTrackKey: String? = null,
    val audioDelayMs: Long = 0L,
    val lastWorkingEngine: String? = null
)

@Entity(
    tableName = "video_history",
    indices = [Index(value = ["lastPlayedAt"])]
)
data class VideoHistoryEntity(
    @PrimaryKey val videoId: Long,
    val lastPlayedAt: Long
)

@Entity(tableName = "network_streams")
data class NetworkStreamEntity(
    @PrimaryKey val url: String,
    val title: String,
    val lastPlayedAt: Long
)

fun VideoEntity.toDomain(watchedPositionMs: Long = 0L): Video = Video(
    id = id,
    title = title,
    displayName = displayName,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    width = width,
    height = height,
    folderName = folderName,
    folderPath = folderPath,
    dateAddedSeconds = dateAddedSeconds,
    contentUri = contentUri,
    mimeType = mimeType,
    filePath = filePath,
    watchedPositionMs = watchedPositionMs,
    dateModifiedSeconds = dateModifiedSeconds
)

fun Video.toEntity(): VideoEntity = VideoEntity(
    id = id,
    title = title,
    displayName = displayName,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    width = width,
    height = height,
    folderName = folderName,
    folderPath = folderPath,
    dateAddedSeconds = dateAddedSeconds,
    contentUri = contentUri,
    mimeType = mimeType,
    filePath = filePath,
    dateModifiedSeconds = dateModifiedSeconds
)

fun VideoBookmarkEntity.toDomain(): VideoBookmark = VideoBookmark(
    id = id,
    videoId = videoId,
    positionMs = positionMs,
    label = label,
    createdAtMs = createdAtMs
)

fun VideoBookmark.toEntity(): VideoBookmarkEntity = VideoBookmarkEntity(
    id = id,
    videoId = videoId,
    positionMs = positionMs,
    label = label,
    createdAtMs = createdAtMs
)

fun VideoTrackPrefsEntity.toDomain(): VideoTrackPrefs = VideoTrackPrefs(
    videoId = videoId,
    subtitleDisabled = subtitleDisabled,
    subtitleTrackKey = subtitleTrackKey,
    externalSubtitleUri = externalSubtitleUri,
    subtitleDelayMs = subtitleDelayMs,
    audioTrackKey = audioTrackKey,
    audioDelayMs = audioDelayMs,
    lastWorkingEngine = lastWorkingEngine
)

fun VideoTrackPrefs.toEntity(): VideoTrackPrefsEntity = VideoTrackPrefsEntity(
    videoId = videoId,
    subtitleDisabled = subtitleDisabled,
    subtitleTrackKey = subtitleTrackKey,
    externalSubtitleUri = externalSubtitleUri,
    subtitleDelayMs = subtitleDelayMs,
    audioTrackKey = audioTrackKey,
    audioDelayMs = audioDelayMs,
    lastWorkingEngine = lastWorkingEngine
)

fun VideoHistoryEntity.toDomain(): com.pulse.player.domain.model.VideoHistoryEntry =
    com.pulse.player.domain.model.VideoHistoryEntry(
        videoId = videoId,
        lastPlayedAtMs = lastPlayedAt
    )

fun NetworkStreamEntity.toDomain(): com.pulse.player.domain.model.NetworkStreamItem =
    com.pulse.player.domain.model.NetworkStreamItem(
        url = url,
        title = title,
        lastPlayedAtMs = lastPlayedAt
    )

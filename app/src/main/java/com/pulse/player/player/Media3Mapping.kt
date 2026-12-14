package com.pulse.player.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song

internal fun RepeatMode.toMedia3RepeatMode(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}

internal fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

internal fun Song.toMediaItem(): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setIsPlayable(true)
        .setIsBrowsable(false)

    albumArtUri?.let { art ->
        metadataBuilder.setArtworkUri(Uri.parse(art))
    }

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(Uri.parse(contentUri))
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

internal fun MediaItem.toSongFallback(): Song? {
    val songId = mediaId.toLongOrNull() ?: return null
    val meta = mediaMetadata
    return Song(
        id = songId,
        title = meta.title?.toString() ?: "Track #$songId",
        artist = meta.artist?.toString() ?: "Unknown Artist",
        album = meta.albumTitle?.toString() ?: "Unknown Album",
        durationMs = 0L,
        albumArtUri = meta.artworkUri?.toString(),
        contentUri = localConfiguration?.uri?.toString().orEmpty()
    )
}

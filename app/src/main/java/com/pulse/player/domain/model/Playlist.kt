package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val songs: List<Song>
) {
    val songCount: Int
        get() = songs.size

    val totalDurationMs: Long
        get() = songs.sumOf { it.durationMs }

    val formattedTotalDuration: String
        get() = Song.formatDuration(totalDurationMs)

    val collageArtUris: List<String>
        get() = songs
            .mapNotNull { it.albumArtUri?.takeIf { uri -> uri.isNotBlank() } }
            .distinct()
            .take(4)
}

@Immutable
data class RemovedPlaylistSong(
    val playlistId: Long,
    val playlistName: String,
    val song: Song,
    val originalPosition: Int
)

enum class AddToPlaylistOutcome {
    ADDED,
    ALREADY_EXISTS,
    PLAYLIST_NOT_FOUND
}

@Immutable
data class AddToPlaylistResult(
    val playlistId: Long,
    val playlistName: String,
    val outcome: AddToPlaylistOutcome
)

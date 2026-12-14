package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Album(
    val key: String,
    val name: String,
    val artist: String,
    val albumArtUri: String?,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
    val formattedTotalDuration: String get() = Song.formatDuration(totalDurationMs)
}

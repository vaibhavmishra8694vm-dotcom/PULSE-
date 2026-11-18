package com.vgm.player.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class LyricLine(
    val timestampMs: Long,
    val text: String
)

@Immutable
sealed interface SongLyrics {
    data object Loading : SongLyrics
    data object None : SongLyrics

    @Immutable
    data class Synced(
        val lines: List<LyricLine>,
        val sourceLabel: String
    ) : SongLyrics

    @Immutable
    data class Plain(
        val text: String,
        val lines: List<String>,
        val sourceLabel: String
    ) : SongLyrics
}

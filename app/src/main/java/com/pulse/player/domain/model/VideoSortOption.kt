package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

enum class VideoSortField(val key: String) {
    NAME("name"),
    DATE("date"),
    SIZE("size"),
    DURATION("duration");

    companion object {
        fun fromKey(raw: String?): VideoSortField {
            return entries.firstOrNull { it.key == raw } ?: DATE
        }
    }
}

enum class VideoSortDirection(val key: String) {
    ASC("asc"),
    DESC("desc");

    companion object {
        fun fromKey(raw: String?): VideoSortDirection {
            return entries.firstOrNull { it.key == raw } ?: DESC
        }
    }
}

@Immutable
data class VideoSortPreference(
    val field: VideoSortField = VideoSortField.DATE,
    val direction: VideoSortDirection = VideoSortDirection.DESC
)

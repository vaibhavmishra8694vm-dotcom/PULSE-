package com.vgm.player.domain.model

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

data class VideoSortPreference(
    val field: VideoSortField = VideoSortField.DATE,
    val direction: VideoSortDirection = VideoSortDirection.DESC
)

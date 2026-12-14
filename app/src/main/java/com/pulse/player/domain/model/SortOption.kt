package com.pulse.player.domain.model

enum class SortOption {
    TITLE_ASC,
    TITLE_DESC,
    ARTIST,
    ALBUM,
    DATE_ADDED,
    DURATION;

    val isTitleSort: Boolean
        get() = this == TITLE_ASC || this == TITLE_DESC
}

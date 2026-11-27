package com.vgm.player.domain.model

data class VideoFolder(
    val key: String,
    val name: String,
    val path: String,
    val videos: List<Video>,
    val hasNewVideos: Boolean
) {
    val videoCount: Int
        get() = videos.size

    val latestDateAddedSeconds: Long
        get() = videos.maxOfOrNull { it.dateAddedSeconds } ?: 0L
}

package com.pulse.player.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "liked_songs")
data class LikedSongEntity(
    @PrimaryKey
    val songId: Long,
    val likedAt: Long = System.currentTimeMillis()
)

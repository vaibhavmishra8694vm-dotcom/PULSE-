package com.vgm.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {

    @Query("SELECT * FROM videos ORDER BY dateAddedSeconds DESC")
    fun observeAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM video_progress")
    fun observeAllProgress(): Flow<List<VideoProgressEntity>>

    @Query("SELECT COUNT(*) FROM videos")
    suspend fun getVideoCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoEntity>)

    @Query("DELETE FROM videos")
    suspend fun clearAllVideos()

    @Transaction
    suspend fun replaceAllVideos(videos: List<VideoEntity>) {
        clearAllVideos()
        if (videos.isNotEmpty()) {
            insertVideos(videos)
        }
    }

    @Query("UPDATE videos SET title = :title, displayName = :displayName WHERE id = :videoId")
    suspend fun updateVideoName(videoId: Long, title: String, displayName: String)

    @Query("DELETE FROM videos WHERE id IN (:videoIds)")
    suspend fun deleteVideosByIds(videoIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: VideoProgressEntity)

    @Query("SELECT positionMs FROM video_progress WHERE videoId = :videoId LIMIT 1")
    suspend fun getProgressForVideo(videoId: Long): Long?

    @Query("DELETE FROM video_progress WHERE videoId IN (:videoIds)")
    suspend fun deleteProgressByVideoIds(videoIds: List<Long>)

    // Bookmarks
    @Query("SELECT * FROM video_bookmarks WHERE videoId = :videoId ORDER BY positionMs ASC, createdAtMs ASC")
    fun observeBookmarks(videoId: Long): Flow<List<VideoBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: VideoBookmarkEntity): Long

    @Query("DELETE FROM video_bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: Long)

    @Query("DELETE FROM video_bookmarks WHERE videoId IN (:videoIds)")
    suspend fun deleteBookmarksByVideoIds(videoIds: List<Long>)

    // Favorites
    @Query("SELECT videoId FROM video_favorites ORDER BY favoritedAtMs DESC")
    fun observeFavoriteVideoIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM video_favorites WHERE videoId = :videoId)")
    suspend fun isFavoriteVideo(videoId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteVideo(favorite: VideoFavoriteEntity)

    @Query("DELETE FROM video_favorites WHERE videoId = :videoId")
    suspend fun removeFavoriteVideo(videoId: Long)

    @Query("DELETE FROM video_favorites WHERE videoId IN (:videoIds)")
    suspend fun deleteFavoritesByVideoIds(videoIds: List<Long>)

    // Per-video subtitle & audio track/delay preferences
    @Query("SELECT * FROM video_track_prefs WHERE videoId = :videoId LIMIT 1")
    suspend fun getTrackPrefs(videoId: Long): VideoTrackPrefsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackPrefs(prefs: VideoTrackPrefsEntity)

    @Query("DELETE FROM video_track_prefs WHERE videoId IN (:videoIds)")
    suspend fun deleteTrackPrefsByVideoIds(videoIds: List<Long>)

    @Transaction
    suspend fun purgeDeletedVideos(videoIds: List<Long>) {
        if (videoIds.isEmpty()) return
        deleteVideosByIds(videoIds)
        deleteProgressByVideoIds(videoIds)
        deleteBookmarksByVideoIds(videoIds)
        deleteFavoritesByVideoIds(videoIds)
        deleteTrackPrefsByVideoIds(videoIds)
    }
}

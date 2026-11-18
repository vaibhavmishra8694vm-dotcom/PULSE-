package com.vgm.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface QueueDao {
    @Query("SELECT * FROM saved_queue_items ORDER BY position ASC")
    suspend fun getSavedQueueItems(): List<QueueItemEntity>

    @Query("SELECT * FROM playback_snapshot WHERE id = 0 LIMIT 1")
    suspend fun getSnapshot(): PlaybackSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: PlaybackSnapshotEntity)

    @Query("DELETE FROM saved_queue_items")
    suspend fun clearQueueItems()

    @Query("DELETE FROM playback_snapshot")
    suspend fun clearSnapshot()

    @Transaction
    suspend fun saveQueueState(
        items: List<QueueItemEntity>,
        snapshot: PlaybackSnapshotEntity
    ) {
        clearQueueItems()
        if (items.isNotEmpty()) {
            insertQueueItems(items)
            upsertSnapshot(snapshot)
        } else {
            clearSnapshot()
        }
    }

    @Transaction
    suspend fun clearAllQueueState() {
        clearQueueItems()
        clearSnapshot()
    }
}

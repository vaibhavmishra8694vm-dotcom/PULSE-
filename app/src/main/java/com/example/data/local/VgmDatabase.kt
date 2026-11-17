package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SongEntity::class,
        LikedSongEntity::class,
        QueueItemEntity::class,
        PlaybackSnapshotEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class VgmDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun queueDao(): QueueDao

    companion object {
        private const val DATABASE_NAME = "vgm_player_library.db"

        @Volatile
        private var INSTANCE: VgmDatabase? = null

        fun getInstance(context: Context): VgmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VgmDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

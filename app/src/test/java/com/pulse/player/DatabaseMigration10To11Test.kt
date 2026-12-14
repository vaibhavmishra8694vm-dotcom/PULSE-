package com.pulse.player

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulse.player.data.local.SongEntity
import com.pulse.player.data.local.PulseDatabase
import com.pulse.player.data.local.VideoEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigration10To11Test {

    @Test
    fun `room migration 10 to 11 preserves all data adds metadata columns creates all 12 indexes and supports incremental sync`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_10_11_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val v10Helper = object : SQLiteOpenHelper(context, dbName, null, 10) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `songs` (
                        `id` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `albumArtUri` TEXT,
                        `contentUri` TEXT NOT NULL,
                        `dateAddedSeconds` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `mimeType` TEXT,
                        `bitrateBps` INTEGER,
                        `filePath` TEXT,
                        `lastScannedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `liked_songs` (`songId` INTEGER NOT NULL, `likedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_queue_items` (
                        `position` INTEGER NOT NULL,
                        `songId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `albumArtUri` TEXT,
                        `contentUri` TEXT NOT NULL,
                        `dateAddedSeconds` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `mimeType` TEXT,
                        `bitrateBps` INTEGER,
                        `filePath` TEXT,
                        PRIMARY KEY(`position`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `playback_snapshot` (`id` INTEGER NOT NULL, `currentIndex` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `playbackSource` TEXT NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `songId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `albumArtUri` TEXT,
                        `contentUri` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `playedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_play_stats` (
                        `songId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `albumArtUri` TEXT,
                        `playCount` INTEGER NOT NULL,
                        `totalListenedMs` INTEGER NOT NULL,
                        `lastPlayedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`songId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_songs` (
                        `playlistId` INTEGER NOT NULL,
                        `songId` INTEGER NOT NULL,
                        `position` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `songId`),
                        FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_playlistId` ON `playlist_songs` (`playlistId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_songId` ON `playlist_songs` (`songId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `videos` (
                        `id` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `dateAddedSeconds` INTEGER NOT NULL,
                        `contentUri` TEXT NOT NULL,
                        `mimeType` TEXT,
                        `filePath` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_progress` (`videoId` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `videoId` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `label` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_video_bookmarks_videoId` ON `video_bookmarks` (`videoId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_favorites` (`videoId` INTEGER NOT NULL, `favoritedAtMs` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `video_track_prefs` (
                        `videoId` INTEGER NOT NULL,
                        `subtitleDisabled` INTEGER NOT NULL,
                        `subtitleTrackKey` TEXT,
                        `externalSubtitleUri` TEXT,
                        `subtitleDelayMs` INTEGER NOT NULL,
                        `audioTrackKey` TEXT,
                        `audioDelayMs` INTEGER NOT NULL,
                        `lastWorkingEngine` TEXT,
                        PRIMARY KEY(`videoId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_history` (`videoId` INTEGER NOT NULL, `lastPlayedAt` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `network_streams` (`url` TEXT NOT NULL, `title` TEXT NOT NULL, `lastPlayedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))")

                // Seed v10 user data across tables
                db.execSQL(
                    """
                    INSERT INTO `songs` VALUES (
                        1101, 'Chemical Plant', 'Masato Nakamura', 'Sonic 2', 145000, NULL,
                        'content://media/external/audio/media/1101', 1700000100, 4100000,
                        'audio/mpeg', 320000, '/Music/Sonic/chemical_plant.mp3', 1000
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO `playlists` (`id`, `name`, `createdAt`) VALUES (1, 'Retro', 1000)")
                db.execSQL("INSERT INTO `playlist_songs` VALUES (1, 1101, 0)")
                db.execSQL(
                    """
                    INSERT INTO `videos` VALUES (
                        2101, 'Trailer HD', 'trailer_hd.mp4', 120000, 35000000, 1920, 1080,
                        'Movies', 'Movies', 1700000200, 'content://media/external/video/media/2101',
                        'video/mp4', '/storage/emulated/0/Movies/trailer_hd.mp4'
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO `video_favorites` VALUES (2101, 5000)")
                db.execSQL("INSERT INTO `video_history` VALUES (2101, 6000)")
                db.execSQL("INSERT INTO `network_streams` VALUES ('https://cdn.example.com/a.m3u8', 'Stream A', 7000)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v10Helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, PulseDatabase::class.java, dbName)
            .addMigrations(PulseDatabase.MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()

        try {
            // 1. Existing songs & default values for new columns
            val songs = migratedDb.songDao().observeAllSongs().first()
            assertEquals(1, songs.size)
            val song = songs.first()
            assertEquals(1101L, song.id)
            assertEquals("Chemical Plant", song.title)
            assertEquals(0L, song.albumId)
            assertEquals(0L, song.artistId)
            assertEquals("", song.folderPath)
            assertEquals(0L, song.dateModifiedSeconds)

            // 2. Existing videos, favorites, history, network streams, playlists preserved
            val videos = migratedDb.videoDao().observeAllVideos().first()
            assertEquals(1, videos.size)
            assertEquals(2101L, videos.first().id)
            assertEquals(0L, videos.first().dateModifiedSeconds)
            assertTrue(migratedDb.videoDao().isFavoriteVideo(2101L))
            assertEquals(listOf(2101L), migratedDb.videoDao().observeVideoHistory().first().map { it.videoId })
            assertEquals(1, migratedDb.videoDao().observeNetworkStreams().first().size)
            assertEquals(listOf(1101L), migratedDb.playlistDao().getSongsForPlaylist(1L).map { it.songId })

            // 3. Verify all 12 new indexes exist in sqlite_master
            val existingIndexes = mutableSetOf<String>()
            migratedDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'index'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    existingIndexes.add(cursor.getString(0))
                }
            }
            val expectedIndexes = listOf(
                "index_songs_albumId",
                "index_songs_artistId",
                "index_songs_dateAddedSeconds",
                "index_songs_folderPath",
                "index_playback_history_songId",
                "index_playback_history_playedAtMs",
                "index_song_play_stats_lastPlayedAtMs",
                "index_playlist_songs_playlistId_position",
                "index_videos_folderPath",
                "index_videos_dateAddedSeconds",
                "index_video_favorites_favoritedAtMs",
                "index_video_history_lastPlayedAt"
            )
            for (indexName in expectedIndexes) {
                assertTrue("Expected index $indexName to exist", indexName in existingIndexes)
            }

            // 4. Verify lean scan meta projections & batched incremental sync work cleanly
            val songMeta = migratedDb.songDao().getAllScanMeta()
            assertEquals(1, songMeta.size)
            assertEquals(1101L, songMeta.first().id)

            val updatedSong = SongEntity(
                id = 1102L,
                title = "Emerald Hill",
                artist = "Masato Nakamura",
                album = "Sonic 2",
                durationMs = 130_000L,
                albumArtUri = null,
                contentUri = "content://media/external/audio/media/1102",
                dateAddedSeconds = 1_700_000_500L,
                sizeBytes = 3_900_000L,
                albumId = 42L,
                artistId = 7L,
                folderPath = "/Music/Sonic",
                dateModifiedSeconds = 1_700_000_600L
            )
            migratedDb.songDao().applyIncrementalSync(
                toUpsert = listOf(updatedSong),
                toDeleteIds = listOf(1101L)
            )
            val syncedSongs = migratedDb.songDao().observeAllSongs().first()
            assertEquals(listOf(1102L), syncedSongs.map { it.id })
            assertEquals(42L, syncedSongs.first().albumId)
            assertEquals(1_700_000_600L, syncedSongs.first().dateModifiedSeconds)

            val videoMeta = migratedDb.videoDao().getAllScanMeta()
            assertEquals(1, videoMeta.size)
            val newVideo = VideoEntity(
                id = 2102L,
                title = "Gameplay 60fps",
                displayName = "gameplay.mp4",
                durationMs = 90_000L,
                sizeBytes = 25_000_000L,
                width = 1920,
                height = 1080,
                folderName = "Captures",
                folderPath = "Captures",
                dateAddedSeconds = 1_700_000_700L,
                dateModifiedSeconds = 1_700_000_800L,
                contentUri = "content://media/external/video/media/2102"
            )
            migratedDb.videoDao().applyIncrementalSync(
                toUpsert = listOf(newVideo),
                toDeleteIds = listOf(2101L)
            )
            val syncedVideos = migratedDb.videoDao().observeAllVideos().first()
            assertEquals(listOf(2102L), syncedVideos.map { it.id })
            assertEquals(1_700_000_800L, syncedVideos.first().dateModifiedSeconds)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}

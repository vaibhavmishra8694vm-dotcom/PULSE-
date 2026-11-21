package com.vgm.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vgm.player.data.local.PlaybackSnapshotEntity
import com.vgm.player.data.local.SongEntity
import com.vgm.player.data.local.VgmDatabase
import com.vgm.player.data.local.toQueueEntity
import com.vgm.player.data.preferences.DataStorePlaybackPreferencesRepository
import com.vgm.player.data.preferences.DataStoreSortPreferencesRepository
import com.vgm.player.data.repository.RoomPlaylistRepository
import com.vgm.player.data.repository.SongRepositoryImpl
import com.vgm.player.data.scanner.DeleteAudioOutcome
import com.vgm.player.data.scanner.DeviceAudioDeleter
import com.vgm.player.data.scanner.MediaStoreAudioObserver
import com.vgm.player.data.scanner.MediaStoreAudioScanner
import com.vgm.player.domain.model.AddToPlaylistOutcome
import com.vgm.player.domain.model.RepeatMode
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SortOption
import com.vgm.player.player.PlaybackService
import com.vgm.player.ui.permission.AudioPermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VGM Player", appName)
    }

    @Test
    fun `required audio permission on Android 13 plus is READ_MEDIA_AUDIO`() {
        assertEquals(
            Manifest.permission.READ_MEDIA_AUDIO,
            AudioPermissionHelper.getRequiredAudioPermission()
        )
    }

    @Test
    fun `playback service is declared with mediaPlayback foreground service type`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val serviceInfo = context.packageManager.getServiceInfo(
            ComponentName(context, PlaybackService::class.java),
            0
        )
        assertNotNull(serviceInfo)
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            serviceInfo.foregroundServiceType
        )
    }

    @Test
    fun `datastore persists sort option across reads`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = DataStoreSortPreferencesRepository(context)
        prefs.setSortOption(SortOption.DATE_ADDED)
        assertEquals(SortOption.DATE_ADDED, prefs.sortOption.first())
    }

    @Test
    fun `room database caches and observes scanned songs with file metadata`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dao = db.songDao()
        val songs = listOf(
            SongEntity(
                id = 101L,
                title = "Stickerbrush Symphony",
                artist = "David Wise",
                album = "Donkey Kong Country 2",
                durationMs = 264_000L,
                albumArtUri = "content://media/external/audio/albumart/12",
                contentUri = "content://media/external/audio/media/101",
                dateAddedSeconds = 1700000100L,
                sizeBytes = 6_400_000L,
                mimeType = "audio/flac",
                bitrateBps = 960_000,
                filePath = "/storage/emulated/0/Music/stickerbrush.flac"
            )
        )

        dao.replaceAllSongs(songs)
        val cached = dao.observeAllSongs().first()
        assertEquals(1, cached.size)
        assertEquals("Stickerbrush Symphony", cached.first().title)
        assertEquals("audio/flac", cached.first().mimeType)
        assertEquals(960_000, cached.first().bitrateBps)

        db.close()
    }

    @Test
    fun `datastore persists shuffle and repeat preferences across reads`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = DataStorePlaybackPreferencesRepository(context)
        prefsRepo.setShuffleEnabled(true)
        prefsRepo.setRepeatMode(RepeatMode.ONE)

        val restored = prefsRepo.getPlaybackPreferences()
        assertTrue(restored.shuffleEnabled)
        assertEquals(RepeatMode.ONE, restored.repeatMode)
    }

    @Test
    fun `room queueDao saves and restores ordered queue and playback snapshot`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val queueDao = db.queueDao()
        val songs = listOf(
            Song(10L, "Track A", "Artist", "Album", 120_000L, null, "content://audio/10"),
            Song(20L, "Track B", "Artist", "Album", 240_000L, null, "content://audio/20")
        )

        queueDao.saveQueueState(
            items = songs.mapIndexed { idx, s -> s.toQueueEntity(idx) },
            snapshot = PlaybackSnapshotEntity(id = 0, currentIndex = 1, positionMs = 42_500L)
        )

        val restoredItems = queueDao.getSavedQueueItems()
        val restoredSnapshot = queueDao.getSnapshot()

        assertEquals(2, restoredItems.size)
        assertEquals("Track B", restoredItems[1].title)
        assertNotNull(restoredSnapshot)
        assertEquals(1, restoredSnapshot?.currentIndex)
        assertEquals(42_500L, restoredSnapshot?.positionMs)
        assertEquals("Library", restoredSnapshot?.playbackSource)

        queueDao.upsertSnapshot(
            PlaybackSnapshotEntity(
                id = 0,
                currentIndex = 0,
                positionMs = 12_000L,
                playbackSource = "Album OST"
            )
        )
        assertEquals("Album OST", queueDao.getSnapshot()?.playbackSource)

        queueDao.clearAllQueueState()
        assertTrue(queueDao.getSavedQueueItems().isEmpty())
        assertNull(queueDao.getSnapshot())

        db.close()
    }

    @Test
    fun `likedSongs persist across library rescan replacement in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.songDao()

        val initialSong = SongEntity(
            id = 505L,
            title = "Corridors of Time",
            artist = "Yasunori Mitsuda",
            album = "Chrono Trigger",
            durationMs = 180_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/505",
            dateAddedSeconds = 1700000200L
        )
        dao.replaceAllSongs(listOf(initialSong))
        dao.likeSong(com.vgm.player.data.local.LikedSongEntity(songId = 505L, likedAt = 1000L))
        assertTrue(dao.isSongLiked(505L))

        // Simulate MediaStore rescan replacing all songs
        dao.replaceAllSongs(listOf(initialSong))
        assertTrue(dao.isSongLiked(505L))
        assertEquals(listOf(505L), dao.observeLikedSongIds().first())

        dao.unlikeSong(505L)
        assertTrue(dao.observeLikedSongIds().first().isEmpty())
        db.close()
    }

    @Test
    fun `localLyricsLoader loads sidecar lrc file and audioOutputHelper lists default`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = java.io.File(context.cacheDir, "lyrics_test").apply { mkdirs() }
        val audioFile = java.io.File(tempDir, "test_track.mp3").apply { writeText("stub") }
        val lrcFile = java.io.File(tempDir, "test_track.lrc").apply {
            writeText("[00:02.00]Wave hello\n[00:08.50]Offline lyrics work")
        }

        try {
            val loader = com.vgm.player.data.lyrics.LocalLyricsLoader(context)
            val song = Song(
                id = 777L,
                title = "Test Track",
                artist = "Composer",
                album = "OST",
                durationMs = 60_000L,
                albumArtUri = null,
                contentUri = "content://media/external/audio/media/777",
                filePath = audioFile.absolutePath
            )

            val loaded = loader.loadLyrics(song)
            assertTrue(loaded is com.vgm.player.domain.model.SongLyrics.Synced)
            val synced = loaded as com.vgm.player.domain.model.SongLyrics.Synced
            assertEquals(2, synced.lines.size)
            assertEquals("Wave hello", synced.lines[0].text)

            val devices = com.vgm.player.player.AudioOutputHelper.getAvailableOutputDevices(context, null)
            assertTrue(devices.isNotEmpty())
            assertEquals("System Default", devices.first().name)
            assertTrue(devices.first().isSelected)
        } finally {
            lrcFile.delete()
            audioFile.delete()
            tempDir.delete()
        }
    }

    @Test
    fun `datastore persists all app settings including profile, crossfade, equalizer, theme, and blur`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.vgm.player.data.preferences.DataStoreSettingsPreferencesRepository(context)

        assertEquals(com.vgm.player.domain.model.AppThemeMode.SYSTEM, repo.getSettings().themeMode)

        repo.setDisplayName("Koji Fan")
        repo.setAvatarAccentIndex(2)
        repo.setGaplessPlayback(false)
        repo.setCrossfadeSeconds(8)
        repo.setAutoplaySimilarTracks(false)
        repo.setAudioFocusAndHeadset(false)
        repo.setPlaybackSpeed(1.5f)
        repo.setMinTrackDurationSeconds(30)
        repo.toggleExcludedFolder("/storage/emulated/0/Recordings")
        repo.setThemeMode(com.vgm.player.domain.model.AppThemeMode.LIGHT)
        repo.setDynamicSystemColors(true)
        repo.setBlurIntensity(com.vgm.player.domain.model.BlurIntensity.HIGH)
        repo.setDynamicAlbumArtColors(false)
        repo.setKeepScreenOnNowPlaying(true)
        repo.setPrivateSession(true)
        repo.setEqualizerEnabled(true)
        repo.setEqualizerPreset(com.vgm.player.domain.model.EqualizerPresetOption.VGM_ARCADE)
        repo.setBassBoostStrength(720)

        val restored = repo.getSettings()
        assertEquals("Koji Fan", restored.displayName)
        assertEquals(2, restored.avatarAccentIndex)
        assertEquals(false, restored.gaplessPlayback)
        assertEquals(8, restored.crossfadeSeconds)
        assertEquals(false, restored.autoplaySimilarTracks)
        assertEquals(false, restored.audioFocusAndHeadset)
        assertEquals(1.5f, restored.playbackSpeed, 0.01f)
        assertEquals(30, restored.minTrackDurationSeconds)
        assertTrue("/storage/emulated/0/Recordings" in restored.excludedFolders)
        assertEquals(com.vgm.player.domain.model.AppThemeMode.LIGHT, restored.themeMode)
        assertTrue(restored.dynamicSystemColors)
        assertEquals(com.vgm.player.domain.model.BlurIntensity.HIGH, restored.blurIntensity)
        assertEquals(false, restored.dynamicAlbumArtColors)
        assertTrue(restored.keepScreenOnNowPlaying)
        assertTrue(restored.privateSession)
        assertTrue(restored.equalizerEnabled)
        assertEquals(com.vgm.player.domain.model.EqualizerPresetOption.VGM_ARCADE, restored.equalizerPreset)
        assertEquals(720, restored.bassBoostStrength)

        repo.setThemeMode(com.vgm.player.domain.model.AppThemeMode.DARK)
        assertEquals(com.vgm.player.domain.model.AppThemeMode.DARK, repo.getSettings().themeMode)
    }

    @Test
    fun `private session prevents recording recents and listening stats in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val historyDao = db.historyDao()
        val settingsRepo = com.vgm.player.data.preferences.DataStoreSettingsPreferencesRepository(context)
        val historyRepo = com.vgm.player.data.repository.RoomListeningHistoryRepository(
            historyDao = historyDao,
            settingsPreferencesRepository = settingsRepo,
            clockMs = { 1_000_000L }
        )

        val trackA = Song(
            id = 11L,
            title = "Dire, Dire Docks",
            artist = "Koji Kondo",
            album = "Super Mario 64",
            durationMs = 186_000L,
            albumArtUri = null,
            contentUri = "content://audio/11"
        )
        val trackB = Song(
            id = 22L,
            title = "Silent Track",
            artist = "Secret Artist",
            album = "Hidden Album",
            durationMs = 140_000L,
            albumArtUri = null,
            contentUri = "content://audio/22"
        )

        // Private session OFF -> records normally
        settingsRepo.setPrivateSession(false)
        historyRepo.recordTrackStarted(trackA)
        historyRepo.addListeningDuration(trackA, 45_000L)

        assertEquals(1, historyRepo.observeRecentPlays().first().size)
        val statsBeforePrivate = historyRepo.observeListeningStats(kotlinx.coroutines.flow.flowOf(2)).first()
        assertEquals(1, statsBeforePrivate.totalPlays)
        assertEquals(45_000L, statsBeforePrivate.totalListeningMs)

        // Private session ON -> skips recording trackB
        settingsRepo.setPrivateSession(true)
        historyRepo.recordTrackStarted(trackB)
        historyRepo.addListeningDuration(trackB, 90_000L)

        val recentsAfterPrivate = historyRepo.observeRecentPlays().first()
        assertEquals(1, recentsAfterPrivate.size)
        assertEquals(trackA.id, recentsAfterPrivate.first().songId)

        val statsAfterPrivate = historyRepo.observeListeningStats(kotlinx.coroutines.flow.flowOf(2)).first()
        assertEquals(1, statsAfterPrivate.totalPlays)
        assertEquals(45_000L, statsAfterPrivate.totalListeningMs)

        // Clear all history & stats wipes everything
        historyRepo.clearAllHistoryAndStats()
        assertTrue(historyRepo.observeRecentPlays().first().isEmpty())
        val statsAfterClear = historyRepo.observeListeningStats(kotlinx.coroutines.flow.flowOf(2)).first()
        assertEquals(0, statsAfterClear.totalPlays)
        assertEquals(0L, statsAfterClear.totalListeningMs)

        db.close()
    }

    @Test
    fun `room migration 5 to 6 preserves existing songs and adds playlist tables`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val v5Helper = object : SQLiteOpenHelper(context, dbName, null, 5) {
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `liked_songs` (
                        `songId` INTEGER NOT NULL,
                        `likedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`songId`)
                    )
                    """.trimIndent()
                )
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_snapshot` (
                        `id` INTEGER NOT NULL,
                        `currentIndex` INTEGER NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `playbackSource` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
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
                db.execSQL(
                    """
                    INSERT INTO `songs` VALUES (
                        901, 'Green Hill Zone', 'Masato Nakamura', 'Sonic 1', 150000, NULL,
                        'content://media/external/audio/media/901', 1700000000, 3000000,
                        'audio/mpeg', 320000, '/Music/green_hill.mp3', 1000
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v5Helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, VgmDatabase::class.java, dbName)
            .addMigrations(VgmDatabase.MIGRATION_4_5, VgmDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()

        try {
            val existingSongs = migratedDb.songDao().observeAllSongs().first()
            assertEquals(1, existingSongs.size)
            assertEquals("Green Hill Zone", existingSongs.first().title)

            val repo = RoomPlaylistRepository(migratedDb.playlistDao())
            val playlistId = repo.createPlaylist("Mega Drive")!!
            val addResult = repo.addSongToPlaylist(playlistId, 901L)
            assertEquals(AddToPlaylistOutcome.ADDED, addResult?.outcome)

            val playlists = repo.observePlaylists(
                kotlinx.coroutines.flow.flowOf(existingSongs.map { it.toDomain() })
            ).first()
            assertEquals(1, playlists.size)
            assertEquals(listOf(901L), playlists.first().songs.map { it.id })
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `roomPlaylistRepository handles crud duplicate guard reorder undo and missing songs cleanup`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val songDao = db.songDao()
        val playlistDao = db.playlistDao()
        val repo = RoomPlaylistRepository(playlistDao)

        val e1 = SongEntity(1L, "Track 1", "A", "Alb1", 120_000L, "art://1", "u1", 10L)
        val e2 = SongEntity(2L, "Track 2", "B", "Alb2", 180_000L, "art://2", "u2", 20L)
        songDao.replaceAllSongs(listOf(e1, e2))

        val songsFlow = MutableStateFlow(listOf(e1.toDomain(), e2.toDomain()))

        // Duplicate playlist names allowed, trimmed, empty ignored
        assertNull(repo.createPlaylist("   "))
        val p1 = repo.createPlaylist("  OST Favorites  ")!!
        val p2 = repo.createPlaylist("OST Favorites")!!
        assertTrue(p1 != p2)

        // Add & duplicate check
        assertEquals(AddToPlaylistOutcome.ADDED, repo.addSongToPlaylist(p1, 1L)?.outcome)
        assertEquals(AddToPlaylistOutcome.ALREADY_EXISTS, repo.addSongToPlaylist(p1, 1L)?.outcome)
        assertEquals(AddToPlaylistOutcome.ADDED, repo.addSongToPlaylist(p1, 2L)?.outcome)

        // Rename & Reorder
        assertTrue(repo.renamePlaylist(p1, "  Top OST  "))
        repo.reorderPlaylistSongs(p1, listOf(2L, 1L))
        var current = repo.observePlaylists(songsFlow).first().first { it.id == p1 }
        assertEquals("Top OST", current.name)
        assertEquals(listOf(2L, 1L), current.songs.map { it.id })

        // Remove & restore at exact index
        val removed = repo.removeSongFromPlaylist(p1, e2.toDomain())!!
        assertEquals(0, removed.originalPosition)
        current = repo.observePlaylists(songsFlow).first().first { it.id == p1 }
        assertEquals(listOf(1L), current.songs.map { it.id })

        repo.restoreSongToPlaylist(removed)
        current = repo.observePlaylists(songsFlow).first().first { it.id == p1 }
        assertEquals(listOf(2L, 1L), current.songs.map { it.id })

        // Missing/deleted song hidden immediately & cleaned on rescan
        songsFlow.value = listOf(e1.toDomain())
        current = repo.observePlaylists(songsFlow).first().first { it.id == p1 }
        assertEquals(listOf(1L), current.songs.map { it.id })

        songDao.replaceAllSongs(listOf(e1))
        val deletedOrphans = repo.cleanupOrphanedSongs()
        assertEquals(1, deletedOrphans)

        // Delete cascade removes playlist & entries
        repo.deletePlaylist(p1)
        assertNull(playlistDao.getPlaylistById(p1))

        db.close()
    }

    @Test
    fun `mediaStoreAudioObserver debounces burst changes and cleans up on stop`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var triggerCount = 0
        val observer = MediaStoreAudioObserver(
            contentResolver = context.contentResolver,
            scope = this,
            debounceMs = 1_000L,
            onMediaStoreChanged = { triggerCount++ }
        )

        observer.startObserving()
        // Burst of 3 MediaStore updates within debounce window -> coalesced to 1 trigger
        observer.scheduleDebouncedCallback()
        testScheduler.advanceTimeBy(300L)
        observer.scheduleDebouncedCallback()
        testScheduler.advanceTimeBy(300L)
        observer.scheduleDebouncedCallback()
        testScheduler.advanceTimeBy(999L)
        assertEquals(0, triggerCount)

        testScheduler.advanceTimeBy(2L)
        assertEquals(1, triggerCount)

        // Pending debounce cancelled cleanly when stopped
        observer.scheduleDebouncedCallback()
        testScheduler.advanceTimeBy(200L)
        observer.stopObserving()
        testScheduler.advanceTimeBy(2_000L)
        assertEquals(1, triggerCount)
    }

    @Test
    fun `app declares wake lock permission and non empty BuildConfig version metadata`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        assertTrue(Manifest.permission.WAKE_LOCK in (pkgInfo.requestedPermissions ?: emptyArray()))
        assertTrue(Manifest.permission.WRITE_EXTERNAL_STORAGE in (pkgInfo.requestedPermissions ?: emptyArray()))
        assertTrue(BuildConfig.VERSION_NAME.isNotBlank())
        assertTrue(BuildConfig.VERSION_CODE >= 1)
    }

    @Test
    fun `purgeDeletedSong cleans songs liked history stats playlists and saved queue in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val songDao = db.songDao()
        val historyDao = db.historyDao()
        val playlistDao = db.playlistDao()
        val queueDao = db.queueDao()
        val repo = SongRepositoryImpl(
            appContext = context,
            songDao = songDao,
            mediaStoreScanner = MediaStoreAudioScanner(context.contentResolver),
            playlistDao = playlistDao,
            historyDao = historyDao,
            queueDao = queueDao
        )

        val e1 = SongEntity(101L, "Delete Me", "Composer A", "Album A", 120_000L, null, "content://media/external/audio/media/101", 10L)
        val e2 = SongEntity(102L, "Keep Me", "Composer B", "Album B", 150_000L, null, "content://media/external/audio/media/102", 20L)
        songDao.replaceAllSongs(listOf(e1, e2))
        songDao.likeSong(com.vgm.player.data.local.LikedSongEntity(songId = 101L, likedAt = 1_000L))
        songDao.likeSong(com.vgm.player.data.local.LikedSongEntity(songId = 102L, likedAt = 2_000L))
        historyDao.recordTrackStart(e1.toDomain(), 5_000L)
        historyDao.recordTrackStart(e2.toDomain(), 6_000L)

        val playlistId = playlistDao.insertPlaylist(
            com.vgm.player.data.local.PlaylistEntity(name = "Boss Mix", createdAt = 1_000L)
        )
        playlistDao.addSongToPlaylist(playlistId, 101L)
        playlistDao.addSongToPlaylist(playlistId, 102L)

        queueDao.saveQueueState(
            items = listOf(e1.toDomain().toQueueEntity(0), e2.toDomain().toQueueEntity(1)),
            snapshot = PlaybackSnapshotEntity(id = 0, currentIndex = 0, positionMs = 30_000L, playbackSource = "Library")
        )

        // Purge song 101 -> removed from all tables, remaining entries reindexed cleanly
        repo.purgeDeletedSong(101L)

        assertEquals(listOf(102L), songDao.observeAllSongs().first().map { it.id })
        assertEquals(listOf(102L), songDao.observeLikedSongIds().first())
        assertEquals(listOf(102L), historyDao.observeRecentPlays().first().map { it.songId })
        assertNull(historyDao.getSongStat(101L))
        assertNotNull(historyDao.getSongStat(102L))

        val remainingPlaylistEntries = playlistDao.getSongsForPlaylist(playlistId)
        assertEquals(listOf(102L), remainingPlaylistEntries.map { it.songId })
        assertEquals(listOf(0), remainingPlaylistEntries.map { it.position })

        val remainingQueue = queueDao.getSavedQueueItems()
        assertEquals(listOf(102L), remainingQueue.map { it.songId })
        assertEquals(listOf(0), remainingQueue.map { it.position })
        assertEquals(0, queueDao.getSnapshot()?.currentIndex)
        assertEquals(0L, queueDao.getSnapshot()?.positionMs)

        // Purge final song 102 -> saved queue & snapshot cleared completely
        repo.purgeDeletedSong(102L)
        assertTrue(queueDao.getSavedQueueItems().isEmpty())
        assertNull(queueDao.getSnapshot())

        db.close()
    }

    @Test
    fun `deviceAudioDeleter requests write permission on API 28 and resolves content URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val deleter = DeviceAudioDeleter(context = context, sdkIntProvider = { 28 })
        val song = Song(
            id = 42L,
            title = "Legacy Track",
            artist = "Artist",
            album = "Album",
            durationMs = 120_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/42"
        )

        assertEquals(
            "content://media/external/audio/media/42",
            deleter.resolveMediaUri(song).toString()
        )
        assertEquals(DeleteAudioOutcome.RequiresWritePermission, deleter.attemptDelete(song))
    }
}

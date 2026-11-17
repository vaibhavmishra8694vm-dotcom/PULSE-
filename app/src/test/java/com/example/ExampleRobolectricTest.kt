package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlaybackSnapshotEntity
import com.example.data.local.SongEntity
import com.example.data.local.VgmDatabase
import com.example.data.local.toQueueEntity
import com.example.data.preferences.DataStorePlaybackPreferencesRepository
import com.example.data.preferences.DataStoreSortPreferencesRepository
import com.example.domain.model.RepeatMode
import com.example.domain.model.Song
import com.example.domain.model.SortOption
import com.example.player.PlaybackService
import com.example.ui.permission.AudioPermissionHelper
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
        dao.likeSong(com.example.data.local.LikedSongEntity(songId = 505L, likedAt = 1000L))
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
            val loader = com.example.data.lyrics.LocalLyricsLoader(context)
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
            assertTrue(loaded is com.example.domain.model.SongLyrics.Synced)
            val synced = loaded as com.example.domain.model.SongLyrics.Synced
            assertEquals(2, synced.lines.size)
            assertEquals("Wave hello", synced.lines[0].text)

            val devices = com.example.player.AudioOutputHelper.getAvailableOutputDevices(context, null)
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
        val repo = com.example.data.preferences.DataStoreSettingsPreferencesRepository(context)

        assertEquals(com.example.domain.model.AppThemeMode.SYSTEM, repo.getSettings().themeMode)

        repo.setDisplayName("Koji Fan")
        repo.setAvatarAccentIndex(2)
        repo.setGaplessPlayback(false)
        repo.setCrossfadeSeconds(8)
        repo.setAutoplaySimilarTracks(false)
        repo.setAudioFocusAndHeadset(false)
        repo.setPlaybackSpeed(1.5f)
        repo.setMinTrackDurationSeconds(30)
        repo.toggleExcludedFolder("/storage/emulated/0/Recordings")
        repo.setThemeMode(com.example.domain.model.AppThemeMode.LIGHT)
        repo.setDynamicSystemColors(true)
        repo.setBlurIntensity(com.example.domain.model.BlurIntensity.HIGH)
        repo.setDynamicAlbumArtColors(false)
        repo.setKeepScreenOnNowPlaying(true)
        repo.setPrivateSession(true)
        repo.setEqualizerEnabled(true)
        repo.setEqualizerPreset(com.example.domain.model.EqualizerPresetOption.VGM_ARCADE)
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
        assertEquals(com.example.domain.model.AppThemeMode.LIGHT, restored.themeMode)
        assertTrue(restored.dynamicSystemColors)
        assertEquals(com.example.domain.model.BlurIntensity.HIGH, restored.blurIntensity)
        assertEquals(false, restored.dynamicAlbumArtColors)
        assertTrue(restored.keepScreenOnNowPlaying)
        assertTrue(restored.privateSession)
        assertTrue(restored.equalizerEnabled)
        assertEquals(com.example.domain.model.EqualizerPresetOption.VGM_ARCADE, restored.equalizerPreset)
        assertEquals(720, restored.bassBoostStrength)

        repo.setThemeMode(com.example.domain.model.AppThemeMode.DARK)
        assertEquals(com.example.domain.model.AppThemeMode.DARK, repo.getSettings().themeMode)
    }

    @Test
    fun `private session prevents recording recents and listening stats in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VgmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val historyDao = db.historyDao()
        val settingsRepo = com.example.data.preferences.DataStoreSettingsPreferencesRepository(context)
        val historyRepo = com.example.data.repository.RoomListeningHistoryRepository(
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
}

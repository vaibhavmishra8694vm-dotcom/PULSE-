package com.pulse.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulse.player.data.local.PlaybackSnapshotEntity
import com.pulse.player.data.local.PulseDatabase
import com.pulse.player.data.local.toQueueEntity
import com.pulse.player.data.preferences.DataStorePlaybackPreferencesRepository
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song
import com.pulse.player.player.QueueRestorePlanner
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QueueSaveRestoreTest {

    private lateinit var context: Context
    private lateinit var database: PulseDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `buildPlan restores ordered songs snapshot shuffle and repeat always paused`() {
        val songA = sampleSong(id = 101L, title = "Green Hill")
        val songB = sampleSong(id = 102L, title = "Marble Zone")
        val songC = sampleSong(id = 103L, title = "Spring Yard")

        // Intentionally pass entities out of position order to verify planner sorts by position
        val savedItems = listOf(
            songC.toQueueEntity(position = 2),
            songA.toQueueEntity(position = 0),
            songB.toQueueEntity(position = 1)
        )
        val snapshot = PlaybackSnapshotEntity(
            id = 0,
            currentIndex = 1,
            positionMs = 42_500L,
            playbackSource = "Playlist: Favorites"
        )

        val plan = QueueRestorePlanner.buildPlan(
            savedItems = savedItems,
            snapshot = snapshot,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ALL
        )

        assertNotNull(plan)
        plan!!
        assertEquals(listOf(101L, 102L, 103L), plan.songs.map { it.id })
        assertEquals(1, plan.startIndex)
        assertEquals(42_500L, plan.startPositionMs)
        assertEquals("Playlist: Favorites", plan.playbackSource)
        assertTrue(plan.shuffleEnabled)
        assertEquals(RepeatMode.ALL, plan.repeatMode)
        assertFalse("Restored queue must never auto-play after process death", plan.playWhenReady)
    }

    @Test
    fun `buildPlan handles empty queue out of bounds index negative position and blank source`() {
        assertNull(
            QueueRestorePlanner.buildPlan(
                savedItems = emptyList(),
                snapshot = PlaybackSnapshotEntity(currentIndex = 0, positionMs = 10_000L),
                shuffleEnabled = false,
                repeatMode = RepeatMode.OFF
            )
        )

        val items = listOf(
            sampleSong(id = 1L, title = "Track 1").toQueueEntity(0),
            sampleSong(id = 2L, title = "Track 2").toQueueEntity(1)
        )
        val clampedHigh = QueueRestorePlanner.buildPlan(
            savedItems = items,
            snapshot = PlaybackSnapshotEntity(
                currentIndex = 99,
                positionMs = -5_000L,
                playbackSource = "   "
            ),
            shuffleEnabled = false,
            repeatMode = RepeatMode.ONE
        )
        assertNotNull(clampedHigh)
        assertEquals(1, clampedHigh!!.startIndex)
        assertEquals(0L, clampedHigh.startPositionMs)
        assertEquals(PlayerState.DEFAULT_PLAYBACK_SOURCE, clampedHigh.playbackSource)
        assertFalse(clampedHigh.playWhenReady)

        val clampedLow = QueueRestorePlanner.buildPlan(
            savedItems = items,
            snapshot = PlaybackSnapshotEntity(currentIndex = -3, positionMs = 15_000L),
            shuffleEnabled = false,
            repeatMode = RepeatMode.OFF
        )
        assertEquals(0, clampedLow!!.startIndex)
        assertEquals(15_000L, clampedLow.startPositionMs)
    }

    @Test
    fun `room queueDao and playbackPreferences round trip restores state after process death`() = runTest {
        val queueDao = database.queueDao()
        val playbackPrefs = DataStorePlaybackPreferencesRepository(context)

        val songs = listOf(
            sampleSong(id = 11L, title = "Aquatic Ruin"),
            sampleSong(id = 22L, title = "Casino Night"),
            sampleSong(id = 33L, title = "Hill Top")
        )
        queueDao.saveQueueState(
            items = songs.mapIndexed { idx, song -> song.toQueueEntity(idx) },
            snapshot = PlaybackSnapshotEntity(
                id = 0,
                currentIndex = 2,
                positionMs = 67_890L,
                playbackSource = "Album: Sonic 2"
            )
        )
        playbackPrefs.setShuffleEnabled(true)
        playbackPrefs.setRepeatMode(RepeatMode.ONE)

        // Simulate app restart reading persisted Room queue + DataStore shuffle/repeat
        val restoredItems = queueDao.getSavedQueueItems()
        val restoredSnapshot = queueDao.getSnapshot()
        val restoredPrefs = playbackPrefs.getPlaybackPreferences()
        val plan = QueueRestorePlanner.buildPlan(
            savedItems = restoredItems,
            snapshot = restoredSnapshot,
            shuffleEnabled = restoredPrefs.shuffleEnabled,
            repeatMode = restoredPrefs.repeatMode
        )

        assertNotNull(plan)
        plan!!
        assertEquals(listOf(11L, 22L, 33L), plan.songs.map { it.id })
        assertEquals(2, plan.startIndex)
        assertEquals(67_890L, plan.startPositionMs)
        assertEquals("Album: Sonic 2", plan.playbackSource)
        assertTrue(plan.shuffleEnabled)
        assertEquals(RepeatMode.ONE, plan.repeatMode)
        assertFalse(plan.playWhenReady)

        // Updating snapshot only preserves queue items while moving position
        queueDao.upsertSnapshot(
            PlaybackSnapshotEntity(
                id = 0,
                currentIndex = 0,
                positionMs = 12_345L,
                playbackSource = "Album: Sonic 2"
            )
        )
        val updatedSnapshot = queueDao.getSnapshot()
        assertEquals(0, updatedSnapshot?.currentIndex)
        assertEquals(12_345L, updatedSnapshot?.positionMs)
        assertEquals(3, queueDao.getSavedQueueItems().size)
    }

    @Test
    fun `removeSongFromSavedQueue reindexes adjusts snapshot and clears when empty`() = runTest {
        val queueDao = database.queueDao()
        val songs = listOf(
            sampleSong(id = 1L, title = "First"),
            sampleSong(id = 2L, title = "Second"),
            sampleSong(id = 3L, title = "Third")
        )
        queueDao.saveQueueState(
            items = songs.mapIndexed { idx, song -> song.toQueueEntity(idx) },
            snapshot = PlaybackSnapshotEntity(
                currentIndex = 2,
                positionMs = 30_000L,
                playbackSource = "Songs"
            )
        )

        // Removing song before current shifts currentIndex left and keeps playback position
        queueDao.removeSongFromSavedQueue(songId = 1L)
        assertEquals(listOf(2L, 3L), queueDao.getSavedQueueItems().map { it.songId })
        assertEquals(listOf(0, 1), queueDao.getSavedQueueItems().map { it.position })
        val afterBeforeRemoval = queueDao.getSnapshot()
        assertEquals(1, afterBeforeRemoval?.currentIndex)
        assertEquals(30_000L, afterBeforeRemoval?.positionMs)

        // Removing the current song resets position to 0 and clamps index into remaining items
        queueDao.removeSongFromSavedQueue(songId = 3L)
        assertEquals(listOf(2L), queueDao.getSavedQueueItems().map { it.songId })
        val afterCurrentRemoval = queueDao.getSnapshot()
        assertEquals(0, afterCurrentRemoval?.currentIndex)
        assertEquals(0L, afterCurrentRemoval?.positionMs)

        // Removing the final remaining song clears both queue and snapshot
        queueDao.removeSongFromSavedQueue(songId = 2L)
        assertTrue(queueDao.getSavedQueueItems().isEmpty())
        assertNull(queueDao.getSnapshot())
    }

    @Test
    fun `saveQueueState with empty list clears snapshot`() = runTest {
        val queueDao = database.queueDao()
        queueDao.saveQueueState(
            items = listOf(sampleSong(id = 5L, title = "Solo").toQueueEntity(0)),
            snapshot = PlaybackSnapshotEntity(currentIndex = 0, positionMs = 9_000L)
        )
        assertNotNull(queueDao.getSnapshot())

        queueDao.saveQueueState(
            items = emptyList(),
            snapshot = PlaybackSnapshotEntity(currentIndex = 0, positionMs = 0L)
        )
        assertTrue(queueDao.getSavedQueueItems().isEmpty())
        assertNull(queueDao.getSnapshot())
    }

    private fun sampleSong(id: Long, title: String): Song = Song(
        id = id,
        title = title,
        artist = "Pulse Composer",
        album = "Classic OST",
        durationMs = 180_000L,
        albumArtUri = null,
        contentUri = "content://media/external/audio/media/$id",
        dateAddedSeconds = 1_700_000_000L,
        sizeBytes = 4_200_000L,
        mimeType = "audio/mpeg",
        bitrateBps = 320_000,
        filePath = "/storage/emulated/0/Music/$title.mp3"
    )
}

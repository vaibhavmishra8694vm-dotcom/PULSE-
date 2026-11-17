package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SongEntity
import com.example.data.local.VgmDatabase
import com.example.data.preferences.DataStoreSortPreferencesRepository
import com.example.domain.model.SortOption
import com.example.player.PlaybackService
import com.example.ui.permission.AudioPermissionHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}

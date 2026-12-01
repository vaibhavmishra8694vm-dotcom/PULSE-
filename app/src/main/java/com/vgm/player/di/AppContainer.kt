package com.vgm.player.di

import android.content.Context
import com.vgm.player.data.local.HistoryDao
import com.vgm.player.data.local.PlaylistDao
import com.vgm.player.data.local.QueueDao
import com.vgm.player.data.local.SongDao
import com.vgm.player.data.local.VgmDatabase
import com.vgm.player.data.local.VideoDao
import com.vgm.player.data.lyrics.LocalLyricsLoader
import com.vgm.player.data.preferences.DataStorePlaybackPreferencesRepository
import com.vgm.player.data.preferences.DataStoreSearchHistoryRepository
import com.vgm.player.data.preferences.DataStoreSettingsPreferencesRepository
import com.vgm.player.data.preferences.DataStoreSortPreferencesRepository
import com.vgm.player.data.preferences.DataStoreVideoPreferencesRepository
import com.vgm.player.data.preferences.PlaybackPreferencesRepository
import com.vgm.player.data.preferences.SearchHistoryRepository
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.preferences.SortPreferencesRepository
import com.vgm.player.data.preferences.VideoPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.data.repository.RoomListeningHistoryRepository
import com.vgm.player.data.repository.RoomPlaylistRepository
import com.vgm.player.data.repository.SongRepositoryImpl
import com.vgm.player.data.repository.VideoRepositoryImpl
import com.vgm.player.data.scanner.MediaStoreAudioScanner
import com.vgm.player.data.scanner.MediaStoreVideoScanner
import com.vgm.player.domain.repository.PlaylistRepository
import com.vgm.player.domain.repository.SongRepository
import com.vgm.player.domain.repository.VideoRepository
import com.vgm.player.player.Media3PlayerController
import com.vgm.player.player.PlayerController

interface AppContainer {
    val songDao: SongDao
    val queueDao: QueueDao
    val historyDao: HistoryDao
    val playlistDao: PlaylistDao
    val videoDao: VideoDao
    val mediaStoreAudioScanner: MediaStoreAudioScanner
    val mediaStoreVideoScanner: MediaStoreVideoScanner
    val settingsPreferencesRepository: SettingsPreferencesRepository
    val videoPreferencesRepository: VideoPreferencesRepository
    val songRepository: SongRepository
    val videoRepository: VideoRepository
    val playlistRepository: PlaylistRepository
    val listeningHistoryRepository: ListeningHistoryRepository
    val sortPreferencesRepository: SortPreferencesRepository
    val searchHistoryRepository: SearchHistoryRepository
    val playbackPreferencesRepository: PlaybackPreferencesRepository
    val playerController: PlayerController
    val localLyricsLoader: LocalLyricsLoader
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: VgmDatabase by lazy {
        VgmDatabase.getInstance(appContext)
    }

    override val songDao: SongDao by lazy {
        database.songDao()
    }

    override val queueDao: QueueDao by lazy {
        database.queueDao()
    }

    override val historyDao: HistoryDao by lazy {
        database.historyDao()
    }

    override val playlistDao: PlaylistDao by lazy {
        database.playlistDao()
    }

    override val videoDao: VideoDao by lazy {
        database.videoDao()
    }

    override val mediaStoreAudioScanner: MediaStoreAudioScanner by lazy {
        MediaStoreAudioScanner(appContext.contentResolver)
    }

    override val mediaStoreVideoScanner: MediaStoreVideoScanner by lazy {
        MediaStoreVideoScanner(appContext.contentResolver)
    }

    override val settingsPreferencesRepository: SettingsPreferencesRepository by lazy {
        DataStoreSettingsPreferencesRepository(appContext)
    }

    override val videoPreferencesRepository: VideoPreferencesRepository by lazy {
        DataStoreVideoPreferencesRepository(appContext)
    }

    override val songRepository: SongRepository by lazy {
        SongRepositoryImpl(
            appContext = appContext,
            songDao = songDao,
            mediaStoreScanner = mediaStoreAudioScanner,
            settingsPreferencesRepository = settingsPreferencesRepository,
            playlistDao = playlistDao,
            historyDao = historyDao,
            queueDao = queueDao
        )
    }

    override val videoRepository: VideoRepository by lazy {
        VideoRepositoryImpl(
            videoDao = videoDao,
            mediaStoreVideoScanner = mediaStoreVideoScanner,
            appContext = appContext
        )
    }

    override val playlistRepository: PlaylistRepository by lazy {
        RoomPlaylistRepository(playlistDao = playlistDao)
    }

    override val listeningHistoryRepository: ListeningHistoryRepository by lazy {
        RoomListeningHistoryRepository(
            historyDao = historyDao,
            settingsPreferencesRepository = settingsPreferencesRepository
        )
    }

    override val sortPreferencesRepository: SortPreferencesRepository by lazy {
        DataStoreSortPreferencesRepository(appContext)
    }

    override val searchHistoryRepository: SearchHistoryRepository by lazy {
        DataStoreSearchHistoryRepository(appContext)
    }

    override val playbackPreferencesRepository: PlaybackPreferencesRepository by lazy {
        DataStorePlaybackPreferencesRepository(appContext)
    }

    override val playerController: PlayerController by lazy {
        Media3PlayerController(
            context = appContext,
            playbackPreferencesRepository = playbackPreferencesRepository,
            queueDao = queueDao,
            settingsPreferencesRepository = settingsPreferencesRepository,
            listeningHistoryRepository = listeningHistoryRepository,
            songRepository = songRepository
        )
    }

    override val localLyricsLoader: LocalLyricsLoader by lazy {
        LocalLyricsLoader(appContext)
    }
}

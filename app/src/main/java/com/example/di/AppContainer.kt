package com.example.di

import android.content.Context
import com.example.data.local.HistoryDao
import com.example.data.local.QueueDao
import com.example.data.local.SongDao
import com.example.data.local.VgmDatabase
import com.example.data.lyrics.LocalLyricsLoader
import com.example.data.preferences.DataStorePlaybackPreferencesRepository
import com.example.data.preferences.DataStoreSettingsPreferencesRepository
import com.example.data.preferences.DataStoreSortPreferencesRepository
import com.example.data.preferences.PlaybackPreferencesRepository
import com.example.data.preferences.SettingsPreferencesRepository
import com.example.data.preferences.SortPreferencesRepository
import com.example.data.repository.ListeningHistoryRepository
import com.example.data.repository.RoomListeningHistoryRepository
import com.example.data.repository.SongRepositoryImpl
import com.example.data.scanner.MediaStoreAudioScanner
import com.example.domain.repository.SongRepository
import com.example.player.Media3PlayerController
import com.example.player.PlayerController

interface AppContainer {
    val songDao: SongDao
    val queueDao: QueueDao
    val historyDao: HistoryDao
    val mediaStoreAudioScanner: MediaStoreAudioScanner
    val settingsPreferencesRepository: SettingsPreferencesRepository
    val songRepository: SongRepository
    val listeningHistoryRepository: ListeningHistoryRepository
    val sortPreferencesRepository: SortPreferencesRepository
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

    override val mediaStoreAudioScanner: MediaStoreAudioScanner by lazy {
        MediaStoreAudioScanner(appContext.contentResolver)
    }

    override val settingsPreferencesRepository: SettingsPreferencesRepository by lazy {
        DataStoreSettingsPreferencesRepository(appContext)
    }

    override val songRepository: SongRepository by lazy {
        SongRepositoryImpl(
            appContext = appContext,
            songDao = songDao,
            mediaStoreScanner = mediaStoreAudioScanner,
            settingsPreferencesRepository = settingsPreferencesRepository
        )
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

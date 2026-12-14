package com.pulse.player.di

import android.content.Context
import com.pulse.player.data.local.HistoryDao
import com.pulse.player.data.local.PlaylistDao
import com.pulse.player.data.local.QueueDao
import com.pulse.player.data.local.SongDao
import com.pulse.player.data.local.PulseDatabase
import com.pulse.player.data.local.VideoDao
import com.pulse.player.data.network.AndroidNetworkConnectivityRepository
import com.pulse.player.data.network.OnlineHttpClient
import com.pulse.player.data.network.UrlConnectionOnlineHttpClient
import com.pulse.player.data.online.AudiusMusicProvider
import com.pulse.player.data.online.JamendoMusicProvider
import com.pulse.player.data.online.OnlineMusicRepositoryImpl
import com.pulse.player.data.preferences.DataStoreOnlineApiKeyRepository
import com.pulse.player.data.preferences.DataStorePlaybackPreferencesRepository
import com.pulse.player.data.preferences.DataStoreSearchHistoryRepository
import com.pulse.player.data.preferences.DataStoreSettingsPreferencesRepository
import com.pulse.player.data.preferences.DataStoreSortPreferencesRepository
import com.pulse.player.data.preferences.DataStoreVideoPreferencesRepository
import com.pulse.player.data.preferences.PlaybackPreferencesRepository
import com.pulse.player.data.preferences.SearchHistoryRepository
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.data.preferences.SortPreferencesRepository
import com.pulse.player.data.preferences.VideoPreferencesRepository
import com.pulse.player.data.repository.ListeningHistoryRepository
import com.pulse.player.data.repository.RoomListeningHistoryRepository
import com.pulse.player.data.repository.RoomPlaylistRepository
import com.pulse.player.data.repository.SongRepositoryImpl
import com.pulse.player.data.repository.VideoRepositoryImpl
import com.pulse.player.data.scanner.MediaStoreAudioScanner
import com.pulse.player.data.scanner.MediaStoreVideoScanner
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.domain.repository.PlaylistRepository
import com.pulse.player.domain.repository.SongRepository
import com.pulse.player.domain.repository.VideoRepository
import com.pulse.player.player.Media3PlayerController
import com.pulse.player.player.PlayerController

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
    val networkConnectivityRepository: NetworkConnectivityRepository
    val onlineApiKeyRepository: OnlineApiKeyRepository
    val onlineMusicRepository: OnlineMusicRepository
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: PulseDatabase by lazy {
        PulseDatabase.getInstance(appContext)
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

    private val onlineHttpClient: OnlineHttpClient by lazy {
        UrlConnectionOnlineHttpClient()
    }

    override val networkConnectivityRepository: NetworkConnectivityRepository by lazy {
        AndroidNetworkConnectivityRepository(appContext)
    }

    override val onlineApiKeyRepository: OnlineApiKeyRepository by lazy {
        DataStoreOnlineApiKeyRepository(appContext)
    }

    override val onlineMusicRepository: OnlineMusicRepository by lazy {
        OnlineMusicRepositoryImpl(
            providers = listOf(
                JamendoMusicProvider(
                    httpClient = onlineHttpClient,
                    apiKeyRepository = onlineApiKeyRepository
                ),
                AudiusMusicProvider(
                    httpClient = onlineHttpClient,
                    apiKeyRepository = onlineApiKeyRepository
                )
            ),
            apiKeyRepository = onlineApiKeyRepository,
            connectivityRepository = networkConnectivityRepository
        )
    }
}

package com.example.di

import android.content.Context
import com.example.data.local.SongDao
import com.example.data.local.VgmDatabase
import com.example.data.preferences.DataStoreSortPreferencesRepository
import com.example.data.preferences.SortPreferencesRepository
import com.example.data.repository.SongRepositoryImpl
import com.example.data.scanner.MediaStoreAudioScanner
import com.example.domain.repository.SongRepository
import com.example.player.Media3PlayerController
import com.example.player.PlayerController

interface AppContainer {
    val songDao: SongDao
    val mediaStoreAudioScanner: MediaStoreAudioScanner
    val songRepository: SongRepository
    val sortPreferencesRepository: SortPreferencesRepository
    val playerController: PlayerController
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: VgmDatabase by lazy {
        VgmDatabase.getInstance(appContext)
    }

    override val songDao: SongDao by lazy {
        database.songDao()
    }

    override val mediaStoreAudioScanner: MediaStoreAudioScanner by lazy {
        MediaStoreAudioScanner(appContext.contentResolver)
    }

    override val songRepository: SongRepository by lazy {
        SongRepositoryImpl(
            appContext = appContext,
            songDao = songDao,
            mediaStoreScanner = mediaStoreAudioScanner
        )
    }

    override val sortPreferencesRepository: SortPreferencesRepository by lazy {
        DataStoreSortPreferencesRepository(appContext)
    }

    override val playerController: PlayerController by lazy {
        Media3PlayerController(appContext)
    }
}

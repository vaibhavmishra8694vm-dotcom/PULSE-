package com.pulse.player.domain.repository

import com.pulse.player.domain.model.ApiKeyValidationError
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Provider-specific abstraction implemented by each online audio catalog client
 * (e.g., JioSaavn, Jamendo). Keeps raw HTTP/JSON details isolated from UI and domain layers.
 */
interface OnlineMusicProvider {
    val source: OnlineAudioSource

    suspend fun fetchFeaturedTracks(
        limit: Int = DEFAULT_PAGE_LIMIT,
        offset: Int = 0
    ): OnlineCatalogResult

    suspend fun searchTracks(
        query: String,
        limit: Int = DEFAULT_PAGE_LIMIT,
        offset: Int = 0
    ): OnlineCatalogResult

    suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String>

    suspend fun fetchSongById(songId: String): Result<OnlineTrack> =
        Result.failure(UnsupportedOperationException("${source.displayName} does not support song lookup by ID"))

    suspend fun searchPlaylists(
        query: String,
        limit: Int = DEFAULT_COLLECTION_LIMIT
    ): Result<List<OnlinePlaylist>> = Result.success(emptyList())

    suspend fun fetchPlaylistTracks(
        playlistId: String,
        limit: Int = DEFAULT_PAGE_LIMIT
    ): Result<List<OnlineTrack>> = Result.success(emptyList())

    suspend fun searchAlbums(
        query: String,
        limit: Int = DEFAULT_COLLECTION_LIMIT
    ): Result<List<OnlinePlaylist>> = Result.success(emptyList())

    suspend fun testConnection(rawBaseUrl: String): OnlineConnectionTestResult =
        OnlineConnectionTestResult.Failure("${source.displayName} does not support custom Base URL testing")

    companion object {
        const val DEFAULT_PAGE_LIMIT: Int = 25
        const val DEFAULT_COLLECTION_LIMIT: Int = 10
    }
}

/**
 * Unified repository for querying one or all online audio providers together.
 */
interface OnlineMusicRepository {
    val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>>

    suspend fun fetchFeatured(
        source: OnlineAudioSource? = null,
        limit: Int = OnlineMusicProvider.DEFAULT_PAGE_LIMIT,
        offset: Int = 0
    ): OnlineCatalogResult

    suspend fun search(
        query: String,
        source: OnlineAudioSource? = null,
        limit: Int = OnlineMusicProvider.DEFAULT_PAGE_LIMIT,
        offset: Int = 0
    ): OnlineCatalogResult

    suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String>

    suspend fun searchPlaylists(
        query: String,
        source: OnlineAudioSource? = null,
        limit: Int = OnlineMusicProvider.DEFAULT_COLLECTION_LIMIT
    ): List<OnlinePlaylist> = emptyList()

    suspend fun fetchPlaylistTracks(
        source: OnlineAudioSource,
        playlistId: String,
        limit: Int = OnlineMusicProvider.DEFAULT_PAGE_LIMIT
    ): Result<List<OnlineTrack>> = Result.success(emptyList())

    suspend fun searchAlbums(
        query: String,
        source: OnlineAudioSource? = null,
        limit: Int = OnlineMusicProvider.DEFAULT_COLLECTION_LIMIT
    ): List<OnlinePlaylist> = emptyList()

    suspend fun testProviderConnection(
        source: OnlineAudioSource,
        rawBaseUrl: String
    ): OnlineConnectionTestResult =
        OnlineConnectionTestResult.Failure("Connection test unavailable for ${source.displayName}")
}

sealed interface SaveApiKeyResult {
    data object Saved : SaveApiKeyResult
    data class Invalid(val error: ApiKeyValidationError) : SaveApiKeyResult
}

/**
 * Stores and retrieves user-entered API keys or custom Base URLs for online audio providers,
 * with optional fallback to build-time configuration when present.
 */
interface OnlineApiKeyRepository {
    val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>>

    suspend fun getEffectiveApiKey(source: OnlineAudioSource): String?

    suspend fun saveApiKey(source: OnlineAudioSource, rawKey: String): SaveApiKeyResult

    suspend fun clearApiKey(source: OnlineAudioSource)
}

/**
 * Exposes real-time device network connectivity (online/offline) without active polling.
 */
interface NetworkConnectivityRepository {
    val isOnline: StateFlow<Boolean>
}

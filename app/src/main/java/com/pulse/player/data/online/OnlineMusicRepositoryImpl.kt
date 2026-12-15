package com.pulse.player.data.online

import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicProvider
import com.pulse.player.domain.repository.OnlineMusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates one or more [OnlineMusicProvider] implementations (JioSaavn, Jamendo)
 * behind a single repository abstraction, respecting real-time network connectivity.
 */
class OnlineMusicRepositoryImpl(
    private val providers: List<OnlineMusicProvider>,
    private val apiKeyRepository: OnlineApiKeyRepository,
    private val connectivityRepository: NetworkConnectivityRepository
) : OnlineMusicRepository {

    private val providersBySource: Map<OnlineAudioSource, OnlineMusicProvider> =
        providers.associateBy { it.source }

    override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>>
        get() = apiKeyRepository.providerConfigs

    override suspend fun fetchFeatured(
        source: OnlineAudioSource?,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = queryProviders(source = source) { provider ->
        provider.fetchFeaturedTracks(limit = limit, offset = offset)
    }

    override suspend fun search(
        query: String,
        source: OnlineAudioSource?,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult {
        if (query.trim().isEmpty()) {
            return OnlineCatalogResult.Success(emptyList())
        }
        return queryProviders(source = source) { provider ->
            provider.searchTracks(query = query, limit = limit, offset = offset)
        }
    }

    override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
        val provider = providersBySource[track.source]
        return if (provider != null) {
            provider.resolveValidatedStreamUrl(track)
        } else {
            val validated = OnlineCatalogUrlHelper.validateHttpsUrl(track.streamUrl)
            if (validated != null) {
                Result.success(validated)
            } else {
                Result.failure(IllegalArgumentException("Invalid or unsafe online stream URL"))
            }
        }
    }

    override suspend fun searchPlaylists(
        query: String,
        source: OnlineAudioSource?,
        limit: Int
    ): List<OnlinePlaylist> {
        if (!connectivityRepository.isOnline.value || query.trim().isEmpty()) return emptyList()
        val targetProviders = if (source != null) {
            listOfNotNull(providersBySource[source])
        } else {
            providers
        }
        if (targetProviders.isEmpty()) return emptyList()

        return coroutineScope {
            targetProviders.map { provider ->
                async {
                    runCatching { provider.searchPlaylists(query = query, limit = limit).getOrDefault(emptyList()) }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    override suspend fun fetchPlaylistTracks(
        source: OnlineAudioSource,
        playlistId: String,
        limit: Int
    ): Result<List<OnlineTrack>> {
        if (!connectivityRepository.isOnline.value) {
            return Result.failure(IllegalStateException("Device is currently offline"))
        }
        val provider = providersBySource[source]
            ?: return Result.failure(IllegalStateException("Provider ${source.displayName} is unavailable"))
        return provider.fetchPlaylistTracks(playlistId = playlistId, limit = limit)
    }

    override suspend fun searchAlbums(
        query: String,
        source: OnlineAudioSource?,
        limit: Int
    ): List<OnlinePlaylist> {
        if (!connectivityRepository.isOnline.value || query.trim().isEmpty()) return emptyList()
        val targetProviders = if (source != null) {
            listOfNotNull(providersBySource[source])
        } else {
            providers
        }
        if (targetProviders.isEmpty()) return emptyList()

        return coroutineScope {
            targetProviders.map { provider ->
                async {
                    runCatching { provider.searchAlbums(query = query, limit = limit).getOrDefault(emptyList()) }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    override suspend fun testProviderConnection(
        source: OnlineAudioSource,
        rawBaseUrl: String
    ): OnlineConnectionTestResult {
        if (!connectivityRepository.isOnline.value) {
            return OnlineConnectionTestResult.Failure("Device is offline. Connect to the internet to test.")
        }
        val provider = providersBySource[source]
            ?: return OnlineConnectionTestResult.Failure("Provider ${source.displayName} is unavailable")
        return provider.testConnection(rawBaseUrl)
    }

    private suspend fun queryProviders(
        source: OnlineAudioSource?,
        block: suspend (OnlineMusicProvider) -> OnlineCatalogResult
    ): OnlineCatalogResult {
        if (!connectivityRepository.isOnline.value) {
            val offlineError = OnlineCatalogError.Offline(source = source)
            return OnlineCatalogResult.Failure(
                error = offlineError,
                sourceErrors = if (source != null) mapOf(source to offlineError) else emptyMap()
            )
        }

        if (source != null) {
            val provider = providersBySource[source]
                ?: return OnlineCatalogResult.Failure(
                    OnlineCatalogError.NetworkError(source, "Provider ${source.displayName} is unavailable")
                )
            return block(provider)
        }

        val targetProviders = providers
        if (targetProviders.isEmpty()) {
            return OnlineCatalogResult.Success(emptyList())
        }

        val results = coroutineScope {
            targetProviders.map { provider ->
                async { provider.source to block(provider) }
            }.awaitAll()
        }

        val trackLists = mutableListOf<List<OnlineTrack>>()
        val sourceErrors = linkedMapOf<OnlineAudioSource, OnlineCatalogError>()
        var anySuccess = false

        results.forEach { (providerSource, result) ->
            when (result) {
                is OnlineCatalogResult.Success -> {
                    anySuccess = true
                    if (result.tracks.isNotEmpty()) {
                        trackLists += result.tracks
                    }
                    sourceErrors.putAll(result.sourceErrors)
                }

                is OnlineCatalogResult.Failure -> {
                    sourceErrors[providerSource] = result.error
                }
            }
        }

        val combinedTracks = interleave(trackLists)
        return if (anySuccess || combinedTracks.isNotEmpty()) {
            OnlineCatalogResult.Success(
                tracks = combinedTracks,
                sourceErrors = sourceErrors
            )
        } else {
            val primaryError = sourceErrors.values.firstOrNull { it !is OnlineCatalogError.MissingApiKey }
                ?: sourceErrors.values.firstOrNull()
                ?: OnlineCatalogError.NetworkError(
                    source = providers.firstOrNull()?.source ?: OnlineAudioSource.JIOSAAVN,
                    message = "Unable to load online catalog"
                )
            OnlineCatalogResult.Failure(
                error = primaryError,
                sourceErrors = sourceErrors
            )
        }
    }

    private fun interleave(lists: List<List<OnlineTrack>>): List<OnlineTrack> {
        if (lists.size <= 1) return lists.firstOrNull().orEmpty()
        val maxSize = lists.maxOfOrNull { it.size } ?: 0
        val merged = ArrayList<OnlineTrack>(lists.sumOf { it.size })
        for (i in 0 until maxSize) {
            for (list in lists) {
                if (i < list.size) {
                    merged += list[i]
                }
            }
        }
        return merged
    }
}

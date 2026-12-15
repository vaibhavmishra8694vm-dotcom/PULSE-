package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

/**
 * Supported online audio catalog providers.
 * Public endpoints/portal URLs are pre-configured as constants; personal API keys and
 * self-hosted wrapper Base URLs are never hardcoded in source code.
 */
enum class OnlineAudioSource(
    val id: String,
    val displayName: String,
    val requiresApiKey: Boolean,
    val usesBaseUrlConfig: Boolean,
    val baseUrl: String,
    val portalUrl: String
) {
    JIOSAAVN(
        id = "jiosaavn",
        displayName = "JioSaavn",
        requiresApiKey = true,
        usesBaseUrlConfig = true,
        baseUrl = "",
        portalUrl = "https://github.com/sumitkolhe/jiosaavn-api"
    ),
    JAMENDO(
        id = "jamendo",
        displayName = "Jamendo",
        requiresApiKey = true,
        usesBaseUrlConfig = false,
        baseUrl = "https://api.jamendo.com/v3.0",
        portalUrl = "https://devportal.jamendo.com/"
    );

    companion object {
        fun fromId(id: String?): OnlineAudioSource? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

/**
 * Unified domain model for tracks fetched from online audio catalogs.
 */
@Immutable
data class OnlineTrack(
    val id: String,
    val sourceTrackId: String,
    val source: OnlineAudioSource,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val streamUrl: String,
    val downloadUrl: String? = null,
    val isDownloadAllowed: Boolean = false,
    val licenseName: String? = null,
    val licenseUrl: String? = null,
    val permalinkUrl: String? = null
)

/**
 * Domain model for online playlists or albums returned by catalog search (e.g., JioSaavn).
 */
@Immutable
data class OnlinePlaylist(
    val id: String,
    val sourcePlaylistId: String,
    val source: OnlineAudioSource,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val songCount: Int = 0,
    val songs: List<OnlineTrack> = emptyList(),
    val permalinkUrl: String? = null,
    val isAlbum: Boolean = false
)

/**
 * Result of testing a user-configured catalog endpoint (e.g., JioSaavn API Base URL).
 */
sealed interface OnlineConnectionTestResult {
    data class Success(
        val matchedTracksCount: Int,
        val normalizedBaseUrl: String
    ) : OnlineConnectionTestResult

    data class Failure(
        val message: String
    ) : OnlineConnectionTestResult
}

/**
 * Safe, UI-ready configuration state for an online catalog provider.
 * Never exposes a raw API secret key; for Base URL providers, [savedBaseUrl] holds
 * the user's configured HTTPS endpoint address for editing and status display.
 */
@Immutable
data class OnlineProviderConfigState(
    val source: OnlineAudioSource,
    val hasUserApiKey: Boolean = false,
    val hasBuildDefaultKey: Boolean = false,
    val maskedKeyPreview: String? = null,
    val savedBaseUrl: String? = null
) {
    val hasAnyApiKey: Boolean
        get() = hasUserApiKey || hasBuildDefaultKey

    val isReadyForRequests: Boolean
        get() = !source.requiresApiKey || hasAnyApiKey

    val usesPublicAccessWithoutKey: Boolean
        get() = !source.requiresApiKey && !hasAnyApiKey
}

/**
 * Structured error types for online catalog requests and stream URL resolution.
 */
sealed interface OnlineCatalogError {
    val source: OnlineAudioSource?
    val message: String

    data class MissingApiKey(
        override val source: OnlineAudioSource,
        override val message: String = if (source.usesBaseUrlConfig) {
            "${source.displayName} API Base URL is not configured"
        } else {
            "${source.displayName} API key is not configured"
        }
    ) : OnlineCatalogError

    data class Offline(
        override val source: OnlineAudioSource? = null,
        override val message: String = "Device is currently offline"
    ) : OnlineCatalogError

    data class HttpError(
        override val source: OnlineAudioSource,
        val statusCode: Int,
        override val message: String
    ) : OnlineCatalogError

    data class NetworkError(
        override val source: OnlineAudioSource,
        override val message: String
    ) : OnlineCatalogError

    data class ParseError(
        override val source: OnlineAudioSource,
        override val message: String
    ) : OnlineCatalogError

    data class InvalidStreamUrl(
        override val source: OnlineAudioSource,
        override val message: String
    ) : OnlineCatalogError

    data class EmptyResponse(
        override val source: OnlineAudioSource,
        override val message: String = "No tracks returned from ${source.displayName}"
    ) : OnlineCatalogError
}

/**
 * Result wrapper for online catalog queries that supports partial success when
 * querying multiple providers together.
 */
sealed interface OnlineCatalogResult {
    data class Success(
        val tracks: List<OnlineTrack>,
        val sourceErrors: Map<OnlineAudioSource, OnlineCatalogError> = emptyMap()
    ) : OnlineCatalogResult

    data class Failure(
        val error: OnlineCatalogError,
        val sourceErrors: Map<OnlineAudioSource, OnlineCatalogError> = emptyMap()
    ) : OnlineCatalogResult
}

/**
 * Validation errors when saving a user-entered provider API key or Base URL.
 */
enum class ApiKeyValidationError {
    EMPTY,
    CONTAINS_WHITESPACE,
    CONTAINS_INVALID_CHARACTERS,
    TOO_LONG,
    INVALID_BASE_URL,
    UNSAFE_HOST
}

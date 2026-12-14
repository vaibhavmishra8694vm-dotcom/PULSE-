package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

/**
 * Supported open/free online audio catalog providers.
 * Endpoints and developer portal URLs are pre-configured as public constants;
 * personal API keys are never hardcoded in source code.
 */
enum class OnlineAudioSource(
    val id: String,
    val displayName: String,
    val requiresApiKey: Boolean,
    val baseUrl: String,
    val portalUrl: String
) {
    JAMENDO(
        id = "jamendo",
        displayName = "Jamendo",
        requiresApiKey = true,
        baseUrl = "https://api.jamendo.com/v3.0",
        portalUrl = "https://devportal.jamendo.com/"
    ),
    AUDIUS(
        id = "audius",
        displayName = "Audius",
        requiresApiKey = false,
        baseUrl = "https://api.audius.co/v1",
        portalUrl = "https://api.audius.co/"
    );

    companion object {
        fun fromId(id: String?): OnlineAudioSource? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

/**
 * Unified domain model for tracks fetched from free/open online audio catalogs.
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
 * Safe, UI-ready configuration state for an online catalog provider.
 * Never exposes the raw API key.
 */
@Immutable
data class OnlineProviderConfigState(
    val source: OnlineAudioSource,
    val hasUserApiKey: Boolean = false,
    val hasBuildDefaultKey: Boolean = false,
    val maskedKeyPreview: String? = null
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
        override val message: String = "${source.displayName} API key is not configured"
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
 * Validation errors when saving a user-entered provider API key.
 */
enum class ApiKeyValidationError {
    EMPTY,
    CONTAINS_WHITESPACE,
    CONTAINS_INVALID_CHARACTERS,
    TOO_LONG
}

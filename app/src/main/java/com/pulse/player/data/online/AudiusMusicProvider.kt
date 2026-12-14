package com.pulse.player.data.online

import com.pulse.player.data.network.OnlineHttpClient
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pre-configured Audius Public API v1 catalog client.
 *
 * Uses the official unified Audius gateway (`https://api.audius.co/v1`) with `app_name=Pulse`
 * for open catalog browsing and streaming out of the box. If the user configures an Audius
 * API key in Settings -> Connect API (or via optional build config), it is automatically
 * sent in the `x-api-key` header and appended to stream URLs.
 */
class AudiusMusicProvider(
    private val httpClient: OnlineHttpClient,
    private val apiKeyRepository: OnlineApiKeyRepository,
    private val baseUrl: String = OnlineAudioSource.AUDIUS.baseUrl,
    private val appName: String = DEFAULT_APP_NAME
) : OnlineMusicProvider {

    override val source: OnlineAudioSource = OnlineAudioSource.AUDIUS

    override suspend fun fetchFeaturedTracks(
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = executeRequest(
        query = null,
        limit = limit,
        offset = offset
    )

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            return OnlineCatalogResult.Success(emptyList())
        }
        return executeRequest(
            query = cleaned,
            limit = limit,
            offset = offset
        )
    }

    override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
        val apiKey = apiKeyRepository.getEffectiveApiKey(source)?.trim()?.ifBlank { null }
        val candidate = if (track.sourceTrackId.isNotBlank()) {
            buildStreamUrl(trackId = track.sourceTrackId, apiKey = apiKey)
        } else {
            track.streamUrl
        }
        val validated = OnlineCatalogUrlHelper.validateHttpsUrl(candidate)
        return if (validated != null) {
            Result.success(validated)
        } else {
            Result.failure(IllegalArgumentException("Invalid or unsafe Audius stream URL"))
        }
    }

    internal fun buildTrendingRequestUrl(limit: Int, offset: Int): String {
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        val safeOffset = offset.coerceAtLeast(0)
        return "${baseUrl.trimEnd('/')}/tracks/trending" +
            "?app_name=${OnlineCatalogUrlHelper.encodeQueryValue(appName)}" +
            "&limit=$safeLimit&offset=$safeOffset"
    }

    internal fun buildSearchRequestUrl(query: String, limit: Int, offset: Int): String {
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        val safeOffset = offset.coerceAtLeast(0)
        return "${baseUrl.trimEnd('/')}/tracks/search" +
            "?query=${OnlineCatalogUrlHelper.encodeQueryValue(query.trim())}" +
            "&app_name=${OnlineCatalogUrlHelper.encodeQueryValue(appName)}" +
            "&limit=$safeLimit&offset=$safeOffset"
    }

    internal fun buildStreamUrl(trackId: String, apiKey: String? = null): String {
        val encodedId = OnlineCatalogUrlHelper.encodePathSegment(trackId.trim())
        val base = "${baseUrl.trimEnd('/')}/tracks/$encodedId/stream" +
            "?app_name=${OnlineCatalogUrlHelper.encodeQueryValue(appName)}"
        return if (!apiKey.isNullOrBlank()) {
            "$base&api_key=${OnlineCatalogUrlHelper.encodeQueryValue(apiKey.trim())}"
        } else {
            base
        }
    }

    private suspend fun executeRequest(
        query: String?,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = withContext(Dispatchers.IO) {
        val apiKey = apiKeyRepository.getEffectiveApiKey(source)?.trim()?.ifBlank { null }
        val requestUrl = if (query.isNullOrBlank()) {
            buildTrendingRequestUrl(limit = limit, offset = offset)
        } else {
            buildSearchRequestUrl(query = query, limit = limit, offset = offset)
        }
        val headers = if (apiKey != null) {
            mapOf("x-api-key" to apiKey)
        } else {
            emptyMap()
        }

        val response = try {
            httpClient.get(url = requestUrl, headers = headers)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val error = OnlineCatalogError.NetworkError(
                source = source,
                message = "Unable to reach Audius catalog"
            )
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        if (response.statusCode !in 200..299) {
            val error = OnlineCatalogError.HttpError(
                source = source,
                statusCode = response.statusCode,
                message = "Audius returned HTTP ${response.statusCode}"
            )
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        parseTracksResponse(rawBody = response.body, apiKey = apiKey)
    }

    internal fun parseTracksResponse(rawBody: String, apiKey: String? = null): OnlineCatalogResult {
        if (rawBody.isBlank()) {
            val error = OnlineCatalogError.EmptyResponse(source)
            return OnlineCatalogResult.Failure(error = error, sourceErrors = mapOf(source to error))
        }

        val root = runCatching { JSONObject(rawBody) }.getOrNull()
            ?: return failure(
                OnlineCatalogError.ParseError(source, "Malformed JSON payload from Audius")
            )

        val dataArray = root.optJSONArray("data") ?: JSONArray()
        val tracks = mutableListOf<OnlineTrack>()
        for (index in 0 until dataArray.length()) {
            val item = dataArray.optJSONObject(index) ?: continue
            mapTrack(item = item, apiKey = apiKey)?.let(tracks::add)
        }
        return OnlineCatalogResult.Success(tracks = tracks)
    }

    private fun mapTrack(item: JSONObject, apiKey: String?): OnlineTrack? {
        val rawId = item.optString("id", "").trim()
        val title = item.optString("title", "").trim()
        if (rawId.isEmpty() || title.isEmpty()) return null
        if (item.has("is_streamable") && !item.optBoolean("is_streamable", true)) {
            return null
        }

        val streamUrl = OnlineCatalogUrlHelper.validateHttpsUrl(
            buildStreamUrl(trackId = rawId, apiKey = apiKey)
        ) ?: return null

        val user = item.optJSONObject("user")
        val artist = user?.optString("name", "")?.trim()
            ?.ifBlank { user.optString("handle", "").trim() }
            ?.ifBlank { "Unknown Artist" }
            ?: "Unknown Artist"

        val album = item.optString("genre", "").trim().ifBlank { null }
        val durationSec = item.optLong("duration", 0L).coerceAtLeast(0L)
        val artworkObj = item.optJSONObject("artwork")
        val artworkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(
            artworkObj?.optString("480x480", "").orEmpty()
                .ifBlank { artworkObj?.optString("1000x1000", "").orEmpty() }
                .ifBlank { artworkObj?.optString("150x150", "").orEmpty() }
        )
        val isDownloadable = item.optBoolean("is_downloadable", false)
        val rawPermalink = item.optString("permalink", "").trim()
        val permalinkUrl = if (rawPermalink.startsWith("/")) {
            OnlineCatalogUrlHelper.validateHttpsUrl("https://audius.co$rawPermalink")
        } else {
            OnlineCatalogUrlHelper.validateHttpsUrl(rawPermalink)
        }

        return OnlineTrack(
            id = "${source.id}:$rawId",
            sourceTrackId = rawId,
            source = source,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationSec * 1000L,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
            downloadUrl = null,
            isDownloadAllowed = isDownloadable,
            licenseName = "Audius Open Stream",
            licenseUrl = null,
            permalinkUrl = permalinkUrl
        )
    }

    private fun failure(error: OnlineCatalogError): OnlineCatalogResult.Failure =
        OnlineCatalogResult.Failure(
            error = error,
            sourceErrors = mapOf(source to error)
        )

    companion object {
        const val DEFAULT_APP_NAME = "Pulse"
        private const val MAX_PAGE_LIMIT = 100
    }
}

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
 * Pre-configured Jamendo API v3.0 catalog client.
 *
 * Uses [OnlineAudioSource.JAMENDO] base URL (`https://api.jamendo.com/v3.0`) and reads the
 * user's saved `client_id` (or optional build config fallback) from [OnlineApiKeyRepository].
 */
class JamendoMusicProvider(
    private val httpClient: OnlineHttpClient,
    private val apiKeyRepository: OnlineApiKeyRepository,
    private val baseUrl: String = OnlineAudioSource.JAMENDO.baseUrl
) : OnlineMusicProvider {

    override val source: OnlineAudioSource = OnlineAudioSource.JAMENDO

    override suspend fun fetchFeaturedTracks(
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = executeTrackQuery(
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
        return executeTrackQuery(
            query = cleaned,
            limit = limit,
            offset = offset
        )
    }

    override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
        val validated = OnlineCatalogUrlHelper.validateHttpsUrl(track.streamUrl)
        return if (validated != null) {
            Result.success(validated)
        } else {
            Result.failure(IllegalArgumentException("Invalid or unsafe Jamendo stream URL"))
        }
    }

    internal fun buildTracksRequestUrl(
        clientId: String,
        query: String?,
        limit: Int,
        offset: Int
    ): String {
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        val safeOffset = offset.coerceAtLeast(0)
        val params = buildList {
            add("client_id=${OnlineCatalogUrlHelper.encodeQueryValue(clientId)}")
            add("format=json")
            add("limit=$safeLimit")
            add("offset=$safeOffset")
            add("audioformat=mp32")
            add("imagesize=500")
            add("include=licenses")
            if (!query.isNullOrBlank()) {
                add("search=${OnlineCatalogUrlHelper.encodeQueryValue(query.trim())}")
                add("order=relevance")
            } else {
                add("order=popularity_total")
            }
        }
        return "${baseUrl.trimEnd('/')}/tracks/?${params.joinToString("&")}"
    }

    private suspend fun executeTrackQuery(
        query: String?,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = withContext(Dispatchers.IO) {
        val clientId = apiKeyRepository.getEffectiveApiKey(source)?.trim().orEmpty()
        if (clientId.isEmpty()) {
            val error = OnlineCatalogError.MissingApiKey(source)
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        val requestUrl = buildTracksRequestUrl(
            clientId = clientId,
            query = query,
            limit = limit,
            offset = offset
        )

        val response = try {
            httpClient.get(url = requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val error = OnlineCatalogError.NetworkError(
                source = source,
                message = "Unable to reach Jamendo catalog"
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
                message = "Jamendo returned HTTP ${response.statusCode}"
            )
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        parseTracksResponse(response.body)
    }

    internal fun parseTracksResponse(rawBody: String): OnlineCatalogResult {
        if (rawBody.isBlank()) {
            val error = OnlineCatalogError.EmptyResponse(source)
            return OnlineCatalogResult.Failure(error = error, sourceErrors = mapOf(source to error))
        }

        val root = runCatching { JSONObject(rawBody) }.getOrNull()
            ?: return failure(
                OnlineCatalogError.ParseError(source, "Malformed JSON payload from Jamendo")
            )

        val headers = root.optJSONObject("headers")
        if (headers != null) {
            val status = headers.optString("status", "")
            val code = headers.optInt("code", 0)
            if (status.equals("failed", ignoreCase = true) || code != 0) {
                val apiErrorMessage = headers.optString("error_message", "").trim()
                    .ifBlank { "Jamendo API error (code $code)" }
                val mappedError = if (code == 5) {
                    OnlineCatalogError.HttpError(
                        source = source,
                        statusCode = 401,
                        message = apiErrorMessage
                    )
                } else {
                    OnlineCatalogError.HttpError(
                        source = source,
                        statusCode = 400,
                        message = apiErrorMessage
                    )
                }
                return failure(mappedError)
            }
        }

        val results = root.optJSONArray("results") ?: JSONArray()
        val tracks = mutableListOf<OnlineTrack>()
        for (index in 0 until results.length()) {
            val item = results.optJSONObject(index) ?: continue
            mapTrack(item)?.let(tracks::add)
        }
        return OnlineCatalogResult.Success(tracks = tracks)
    }

    private fun mapTrack(item: JSONObject): OnlineTrack? {
        val rawId = item.optString("id", "").trim()
        val title = item.optString("name", "").trim()
        if (rawId.isEmpty() || title.isEmpty()) return null

        val validatedStreamUrl = OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("audio", ""))
            ?: return null

        val artist = item.optString("artist_name", "").trim().ifBlank { "Unknown Artist" }
        val album = item.optString("album_name", "").trim().ifBlank { null }
        val durationSec = item.optLong("duration", 0L).coerceAtLeast(0L)
        val artworkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(
            item.optString("image", "").ifBlank { item.optString("album_image", "") }
        )
        val isDownloadAllowed = item.optBoolean("audiodownload_allowed", false)
        val downloadUrl = if (isDownloadAllowed) {
            OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("audiodownload", ""))
        } else {
            null
        }
        val licenseUrl = OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("license_ccurl", ""))
        val licenseName = deriveLicenseName(licenseUrl)
        val permalinkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("shareurl", ""))

        return OnlineTrack(
            id = "${source.id}:$rawId",
            sourceTrackId = rawId,
            source = source,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationSec * 1000L,
            artworkUrl = artworkUrl,
            streamUrl = validatedStreamUrl,
            downloadUrl = downloadUrl,
            isDownloadAllowed = isDownloadAllowed && downloadUrl != null,
            licenseName = licenseName,
            licenseUrl = licenseUrl,
            permalinkUrl = permalinkUrl
        )
    }

    private fun deriveLicenseName(licenseUrl: String?): String? {
        if (licenseUrl.isNullOrBlank()) return null
        val lower = licenseUrl.lowercase()
        return when {
            "creativecommons.org/licenses/" in lower -> {
                val slug = lower.substringAfter("creativecommons.org/licenses/")
                    .trim('/')
                    .split('/')
                    .firstOrNull()
                    ?.uppercase()
                if (!slug.isNullOrBlank()) "CC $slug" else "Creative Commons"
            }
            else -> "Creative Commons"
        }
    }

    private fun failure(error: OnlineCatalogError): OnlineCatalogResult.Failure =
        OnlineCatalogResult.Failure(
            error = error,
            sourceErrors = mapOf(source to error)
        )

    companion object {
        private const val MAX_PAGE_LIMIT = 100
    }
}

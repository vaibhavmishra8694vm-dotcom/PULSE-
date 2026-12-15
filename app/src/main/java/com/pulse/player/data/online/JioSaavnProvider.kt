package com.pulse.player.data.online

import com.pulse.player.data.network.OnlineHttpClient
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Configurable JioSaavn catalog provider compatible with `sumitkolhe/jiosaavn-api` / `saavn.dev`
 * wrapper endpoints:
 * - `/api/search/songs`
 * - `/api/songs/{id}`
 * - `/api/search/playlists`
 * - `/api/playlists?id={id}`
 * - `/api/search/albums`
 *
 * Reads the user-configured HTTPS Base URL from [OnlineApiKeyRepository] (never hardcoded),
 * extracts song/playlist metadata, and selects the highest quality validated HTTPS stream URL
 * (`320kbps` -> `160kbps` -> `96kbps` -> `48kbps` -> `12kbps`).
 */
class JioSaavnProvider(
    private val httpClient: OnlineHttpClient,
    private val apiKeyRepository: OnlineApiKeyRepository
) : OnlineMusicProvider {

    override val source: OnlineAudioSource = OnlineAudioSource.JIOSAAVN

    override suspend fun fetchFeaturedTracks(
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = executeSongSearch(
        query = DEFAULT_FEATURED_QUERY,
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
        return executeSongSearch(
            query = cleaned,
            limit = limit,
            offset = offset
        )
    }

    override suspend fun fetchSongById(songId: String): Result<OnlineTrack> = withContext(Dispatchers.IO) {
        val cleanedId = songId.trim()
        if (cleanedId.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Song ID is empty"))
        }
        val baseUrl = getValidatedBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("JioSaavn Base URL is not configured"))

        val requestUrl = buildSongByIdUrl(baseUrl = baseUrl, songId = cleanedId)
        val response = try {
            httpClient.get(url = requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        if (response.statusCode !in 200..299) {
            return@withContext Result.failure(
                IllegalStateException("JioSaavn returned HTTP ${response.statusCode}")
            )
        }

        when (val parsed = parseSongsResponse(response.body)) {
            is OnlineCatalogResult.Success -> {
                val track = parsed.tracks.firstOrNull()
                if (track != null) {
                    Result.success(track)
                } else {
                    Result.failure(NoSuchElementException("JioSaavn song not found"))
                }
            }
            is OnlineCatalogResult.Failure -> Result.failure(IllegalStateException(parsed.error.message))
        }
    }

    override suspend fun searchPlaylists(
        query: String,
        limit: Int
    ): Result<List<OnlinePlaylist>> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
        val baseUrl = getValidatedBaseUrl() ?: return@withContext Result.success(emptyList())

        val requestUrl = buildPlaylistSearchUrl(baseUrl = baseUrl, query = cleaned, limit = limit)
        val response = try {
            httpClient.get(url = requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        if (response.statusCode !in 200..299) {
            return@withContext Result.failure(
                IllegalStateException("JioSaavn playlist search returned HTTP ${response.statusCode}")
            )
        }

        Result.success(parsePlaylistsResponse(response.body, isAlbum = false))
    }

    override suspend fun fetchPlaylistTracks(
        playlistId: String,
        limit: Int
    ): Result<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        val cleanedId = playlistId.trim()
        if (cleanedId.isEmpty()) return@withContext Result.success(emptyList())
        val baseUrl = getValidatedBaseUrl() ?: return@withContext Result.success(emptyList())

        val requestUrl = buildPlaylistDetailsUrl(baseUrl = baseUrl, playlistId = cleanedId, limit = limit)
        val response = try {
            httpClient.get(url = requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        if (response.statusCode !in 200..299) {
            return@withContext Result.failure(
                IllegalStateException("JioSaavn playlist lookup returned HTTP ${response.statusCode}")
            )
        }

        when (val parsed = parseSongsResponse(response.body)) {
            is OnlineCatalogResult.Success -> Result.success(parsed.tracks)
            is OnlineCatalogResult.Failure -> Result.failure(IllegalStateException(parsed.error.message))
        }
    }

    override suspend fun searchAlbums(
        query: String,
        limit: Int
    ): Result<List<OnlinePlaylist>> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext Result.success(emptyList())
        val baseUrl = getValidatedBaseUrl() ?: return@withContext Result.success(emptyList())

        val requestUrl = buildAlbumSearchUrl(baseUrl = baseUrl, query = cleaned, limit = limit)
        val response = try {
            httpClient.get(url = requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        if (response.statusCode !in 200..299) {
            return@withContext Result.failure(
                IllegalStateException("JioSaavn album search returned HTTP ${response.statusCode}")
            )
        }

        Result.success(parsePlaylistsResponse(response.body, isAlbum = true))
    }

    override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
        val existingValid = OnlineCatalogUrlHelper.validateHttpsUrl(track.streamUrl)
        if (existingValid != null) {
            return Result.success(existingValid)
        }
        val refreshed = fetchSongById(track.sourceTrackId).getOrNull()
        val refreshedValid = OnlineCatalogUrlHelper.validateHttpsUrl(refreshed?.streamUrl)
        return if (refreshedValid != null) {
            Result.success(refreshedValid)
        } else {
            Result.failure(IllegalArgumentException("Invalid or unsafe JioSaavn stream URL"))
        }
    }

    override suspend fun testConnection(rawBaseUrl: String): OnlineConnectionTestResult =
        withContext(Dispatchers.IO) {
            val normalizedBaseUrl = OnlineCatalogUrlHelper.validateCatalogBaseUrl(rawBaseUrl)
                ?: return@withContext OnlineConnectionTestResult.Failure(
                    "Enter a valid public HTTPS Base URL (for example, https://your-api.vercel.app)"
                )

            val probeUrl = buildSongSearchUrl(
                baseUrl = normalizedBaseUrl,
                query = "hindi",
                limit = 2,
                offset = 0
            )
            val response = try {
                httpClient.get(url = probeUrl)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                return@withContext OnlineConnectionTestResult.Failure(
                    "Could not reach server. Check the URL and your internet connection."
                )
            }

            if (response.statusCode !in 200..299) {
                return@withContext OnlineConnectionTestResult.Failure(
                    "Server responded with HTTP ${response.statusCode}. Verify it runs jiosaavn-api."
                )
            }

            when (val parsed = parseSongsResponse(response.body)) {
                is OnlineCatalogResult.Success -> {
                    if (parsed.tracks.isNotEmpty()) {
                        OnlineConnectionTestResult.Success(
                            matchedTracksCount = parsed.tracks.size,
                            normalizedBaseUrl = normalizedBaseUrl
                        )
                    } else {
                        OnlineConnectionTestResult.Failure(
                            "Connected, but no playable JioSaavn tracks were returned."
                        )
                    }
                }
                is OnlineCatalogResult.Failure -> OnlineConnectionTestResult.Failure(
                    "Unexpected response format. Expected jiosaavn-api JSON schema."
                )
            }
        }

    internal fun buildSongSearchUrl(
        baseUrl: String,
        query: String,
        limit: Int,
        offset: Int
    ): String {
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        val page = (offset.coerceAtLeast(0) / safeLimit).coerceAtLeast(0)
        return "${baseUrl.trimEnd('/')}/api/search/songs" +
            "?query=${OnlineCatalogUrlHelper.encodeQueryValue(query.trim())}" +
            "&page=$page&limit=$safeLimit"
    }

    internal fun buildSongByIdUrl(baseUrl: String, songId: String): String {
        return "${baseUrl.trimEnd('/')}/api/songs/${OnlineCatalogUrlHelper.encodePathSegment(songId.trim())}"
    }

    internal fun buildPlaylistSearchUrl(baseUrl: String, query: String, limit: Int): String {
        val safeLimit = limit.coerceIn(1, MAX_COLLECTION_LIMIT)
        return "${baseUrl.trimEnd('/')}/api/search/playlists" +
            "?query=${OnlineCatalogUrlHelper.encodeQueryValue(query.trim())}" +
            "&page=0&limit=$safeLimit"
    }

    internal fun buildPlaylistDetailsUrl(baseUrl: String, playlistId: String, limit: Int): String {
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        return "${baseUrl.trimEnd('/')}/api/playlists" +
            "?id=${OnlineCatalogUrlHelper.encodeQueryValue(playlistId.trim())}" +
            "&page=0&limit=$safeLimit"
    }

    internal fun buildAlbumSearchUrl(baseUrl: String, query: String, limit: Int): String {
        val safeLimit = limit.coerceIn(1, MAX_COLLECTION_LIMIT)
        return "${baseUrl.trimEnd('/')}/api/search/albums" +
            "?query=${OnlineCatalogUrlHelper.encodeQueryValue(query.trim())}" +
            "&page=0&limit=$safeLimit"
    }

    private suspend fun getValidatedBaseUrl(): String? {
        val raw = apiKeyRepository.getEffectiveApiKey(source)?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return OnlineCatalogUrlHelper.validateCatalogBaseUrl(raw)
    }

    private suspend fun executeSongSearch(
        query: String,
        limit: Int,
        offset: Int
    ): OnlineCatalogResult = withContext(Dispatchers.IO) {
        val baseUrl = getValidatedBaseUrl()
        if (baseUrl == null) {
            val error = OnlineCatalogError.MissingApiKey(source)
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        val requestUrl = buildSongSearchUrl(
            baseUrl = baseUrl,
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
                message = "Unable to reach JioSaavn API server"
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
                message = "JioSaavn API returned HTTP ${response.statusCode}"
            )
            return@withContext OnlineCatalogResult.Failure(
                error = error,
                sourceErrors = mapOf(source to error)
            )
        }

        parseSongsResponse(response.body)
    }

    internal fun parseSongsResponse(rawBody: String): OnlineCatalogResult {
        if (rawBody.isBlank()) {
            return failure(OnlineCatalogError.EmptyResponse(source))
        }
        val root = runCatching { JSONObject(rawBody) }.getOrNull()
            ?: return failure(OnlineCatalogError.ParseError(source, "Malformed JSON payload from JioSaavn"))

        if (root.has("success") && !root.optBoolean("success", true)) {
            val message = root.optString("message", "").trim()
                .ifBlank { "JioSaavn API returned an unsuccessful response" }
            return failure(OnlineCatalogError.HttpError(source, statusCode = 400, message = message))
        }

        val itemsArray: JSONArray? = when (val dataNode = root.opt("data")) {
            is JSONArray -> dataNode
            is JSONObject -> {
                dataNode.optJSONArray("results")
                    ?: dataNode.optJSONArray("songs")
                    ?: if (dataNode.has("id")) JSONArray().put(dataNode) else null
            }
            else -> root.optJSONArray("results") ?: root.optJSONArray("songs")
        }

        if (itemsArray == null) {
            return failure(OnlineCatalogError.ParseError(source, "Missing song results in JioSaavn response"))
        }

        val tracks = ArrayList<OnlineTrack>(itemsArray.length())
        for (index in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(index) ?: continue
            mapSongObject(item)?.let(tracks::add)
        }
        return OnlineCatalogResult.Success(tracks = tracks)
    }

    internal fun parsePlaylistsResponse(rawBody: String, isAlbum: Boolean): List<OnlinePlaylist> {
        if (rawBody.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return emptyList()
        if (root.has("success") && !root.optBoolean("success", true)) return emptyList()

        val itemsArray: JSONArray = when (val dataNode = root.opt("data")) {
            is JSONArray -> dataNode
            is JSONObject -> dataNode.optJSONArray("results") ?: dataNode.optJSONArray("playlists")
            else -> root.optJSONArray("results")
        } ?: return emptyList()

        val playlists = ArrayList<OnlinePlaylist>(itemsArray.length())
        for (index in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(index) ?: continue
            val rawId = item.optString("id", "").trim()
            val rawTitle = item.optString("name", "").ifBlank { item.optString("title", "") }.trim()
            if (rawId.isEmpty() || rawTitle.isEmpty()) continue

            val title = decodeHtmlEntities(rawTitle)
            val songCount = parseIntFlexible(item.opt("songCount"))
            val artworkUrl = selectBestImageUrl(item.optJSONArray("image"))
            val permalinkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("url", ""))
            val artistSubtitle = extractArtistNames(item)
            val subtitle = when {
                isAlbum && artistSubtitle.isNotBlank() && artistSubtitle != "Unknown Artist" -> artistSubtitle
                songCount > 0 -> "$songCount songs · JioSaavn"
                else -> "JioSaavn Playlist"
            }

            playlists += OnlinePlaylist(
                id = "${source.id}:${if (isAlbum) "album" else "playlist"}:$rawId",
                sourcePlaylistId = rawId,
                source = source,
                title = title,
                subtitle = subtitle,
                artworkUrl = artworkUrl,
                songCount = songCount,
                permalinkUrl = permalinkUrl,
                isAlbum = isAlbum
            )
        }
        return playlists
    }

    private fun mapSongObject(item: JSONObject): OnlineTrack? {
        val rawId = item.optString("id", "").trim()
        val rawTitle = item.optString("name", "").ifBlank { item.optString("title", "") }.trim()
        if (rawId.isEmpty() || rawTitle.isEmpty()) return null

        val bestStreamUrl = selectBestStreamUrl(item.optJSONArray("downloadUrl")) ?: return null
        val title = decodeHtmlEntities(rawTitle)
        val artist = extractArtistNames(item)
        val album = extractAlbumName(item)
        val durationSec = parseLongFlexible(item.opt("duration")).coerceAtLeast(0L)
        val artworkUrl = selectBestImageUrl(item.optJSONArray("image"))
        val permalinkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(item.optString("url", ""))

        return OnlineTrack(
            id = "${source.id}:$rawId",
            sourceTrackId = rawId,
            source = source,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationSec * 1000L,
            artworkUrl = artworkUrl,
            streamUrl = bestStreamUrl,
            downloadUrl = bestStreamUrl,
            isDownloadAllowed = false,
            permalinkUrl = permalinkUrl
        )
    }

    internal fun selectBestStreamUrl(downloadUrlArray: JSONArray?): String? {
        if (downloadUrlArray == null || downloadUrlArray.length() == 0) return null

        val candidates = ArrayList<Pair<Int, String>>(downloadUrlArray.length())
        for (i in 0 until downloadUrlArray.length()) {
            val entry = downloadUrlArray.optJSONObject(i) ?: continue
            val rawUrl = entry.optString("url", "").ifBlank { entry.optString("link", "") }.trim()
            val validated = OnlineCatalogUrlHelper.validateHttpsUrl(rawUrl) ?: continue
            val qualityRaw = entry.optString("quality", "").trim().lowercase(Locale.ROOT)
            val priority = qualityPriority(qualityRaw)
            candidates += priority to validated
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun qualityPriority(quality: String): Int {
        return when (quality) {
            "320kbps" -> 500
            "160kbps" -> 400
            "96kbps" -> 300
            "48kbps" -> 200
            "12kbps" -> 100
            else -> {
                val numeric = Regex("(\\d+)").find(quality)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (numeric != null) numeric else 50
            }
        }
    }

    internal fun selectBestImageUrl(imageArray: JSONArray?): String? {
        if (imageArray == null || imageArray.length() == 0) return null
        val candidates = ArrayList<Pair<Int, String>>(imageArray.length())
        for (i in 0 until imageArray.length()) {
            val entry = imageArray.optJSONObject(i) ?: continue
            val rawUrl = entry.optString("url", "").ifBlank { entry.optString("link", "") }.trim()
            val validated = OnlineCatalogUrlHelper.validateHttpsUrl(rawUrl) ?: continue
            val quality = entry.optString("quality", "").trim().lowercase(Locale.ROOT)
            val rank = when {
                quality.contains("500") -> 500
                quality.contains("150") -> 150
                quality.contains("50") -> 50
                else -> Regex("(\\d+)").find(quality)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 100
            }
            candidates += rank to validated
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun extractArtistNames(item: JSONObject): String {
        val artistsObj = item.optJSONObject("artists")
        if (artistsObj != null) {
            val primary = extractArtistNamesFromArray(artistsObj.optJSONArray("primary"))
            if (primary.isNotEmpty()) return primary
            val all = extractArtistNamesFromArray(artistsObj.optJSONArray("all"))
            if (all.isNotEmpty()) return all
        }
        val legacyPrimary = item.optString("primaryArtists", "").trim()
        if (legacyPrimary.isNotEmpty()) {
            return decodeHtmlEntities(legacyPrimary)
        }
        return "Unknown Artist"
    }

    private fun extractArtistNamesFromArray(array: JSONArray?): String {
        if (array == null || array.length() == 0) return ""
        val names = LinkedHashSet<String>(array.length())
        for (i in 0 until array.length()) {
            val artistObj = array.optJSONObject(i) ?: continue
            val name = artistObj.optString("name", "").trim()
            if (name.isNotEmpty()) {
                names += decodeHtmlEntities(name)
            }
        }
        return names.joinToString(", ")
    }

    private fun extractAlbumName(item: JSONObject): String? {
        val albumNode = item.opt("album")
        val raw = when (albumNode) {
            is JSONObject -> albumNode.optString("name", "").ifBlank { albumNode.optString("title", "") }
            is String -> albumNode
            else -> ""
        }.trim()
        return raw.takeIf { it.isNotEmpty() }?.let(::decodeHtmlEntities)
    }

    private fun parseLongFlexible(value: Any?): Long = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull() ?: value.trim().toDoubleOrNull()?.toLong() ?: 0L
        else -> 0L
    }

    private fun parseIntFlexible(value: Any?): Int = parseLongFlexible(value).toInt().coerceAtLeast(0)

    private fun failure(error: OnlineCatalogError): OnlineCatalogResult.Failure =
        OnlineCatalogResult.Failure(
            error = error,
            sourceErrors = mapOf(source to error)
        )

    companion object {
        private const val DEFAULT_FEATURED_QUERY = "Trending Hindi"
        private const val MAX_PAGE_LIMIT = 40
        private const val MAX_COLLECTION_LIMIT = 20

        internal fun decodeHtmlEntities(input: String): String {
            if (!input.contains('&')) return input
            var result = input
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            if (result.contains("&#")) {
                result = Regex("&#(\\d+);").replace(result) { match ->
                    val code = match.groupValues[1].toIntOrNull()
                    if (code != null && code in 32..0x10FFFF) {
                        String(Character.toChars(code))
                    } else {
                        match.value
                    }
                }
            }
            return result
        }
    }
}

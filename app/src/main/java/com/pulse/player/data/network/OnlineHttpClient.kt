package com.pulse.player.data.network

import com.pulse.player.BuildConfig
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class OnlineHttpResponse(
    val statusCode: Int,
    val body: String
)

/**
 * Lightweight HTTP transport abstraction for online catalog clients.
 * Allows deterministic unit testing without real network access.
 */
interface OnlineHttpClient {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): OnlineHttpResponse
}

/**
 * Secure [HttpURLConnection]-based HTTP client for online catalog API requests.
 *
 * Security & reliability invariants:
 * - Always executes on [Dispatchers.IO].
 * - Validates every request URL (and any redirect target) with [UrlValidator] using HTTPS-only,
 *   no embedded credentials.
 * - Caps redirects to [MAX_REDIRECTS] and response body size to [MAX_RESPONSE_BYTES] (2 MB).
 * - Uses explicit connect/read timeouts so calls never hang indefinitely.
 */
class UrlConnectionOnlineHttpClient(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = MAX_RESPONSE_BYTES
) : OnlineHttpClient {

    override suspend fun get(
        url: String,
        headers: Map<String, String>
    ): OnlineHttpResponse = withContext(Dispatchers.IO) {
        var currentUrl = validateHttpsRequestUrl(url)
        var redirects = 0

        while (true) {
            val connection = (URL(currentUrl).openConnection() as? HttpURLConnection)
                ?: throw IOException("Unable to open HTTPS connection")
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "PulseAndroid/${BuildConfig.VERSION_NAME}")
                headers.forEach { (key, value) ->
                    if (key.isNotBlank() && value.isNotBlank()) {
                        connection.setRequestProperty(key, value)
                    }
                }

                val code = connection.responseCode
                if (code in REDIRECT_STATUS_CODES && redirects < MAX_REDIRECTS) {
                    val location = connection.getHeaderField("Location")?.trim()
                    if (!location.isNullOrEmpty()) {
                        val resolved = runCatching {
                            URI(currentUrl).resolve(location).toString()
                        }.getOrNull() ?: throw IOException("Invalid redirect target")
                        currentUrl = validateHttpsRequestUrl(resolved)
                        redirects++
                        continue
                    }
                }

                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                val body = stream?.use { readCappedUtf8(it, maxResponseBytes) }.orEmpty()
                return@withContext OnlineHttpResponse(statusCode = code, body = body)
            } finally {
                connection.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw IOException("Unexpected redirect loop")
    }

    private fun validateHttpsRequestUrl(rawUrl: String): String {
        val result = UrlValidator.validate(
            rawInput = rawUrl,
            allowInsecureHttp = false,
            allowEmbeddedCredentials = false
        )
        if (result !is StreamUrlValidationResult.Valid || !result.normalizedUrl.startsWith("https://")) {
            throw SecurityException("Rejected non-HTTPS or invalid online API URL")
        }
        return result.normalizedUrl
    }

    private fun readCappedUtf8(input: InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Response body exceeded ${maxBytes / (1024 * 1024)} MB safety limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 10_000
        const val DEFAULT_READ_TIMEOUT_MS: Int = 15_000
        const val MAX_RESPONSE_BYTES: Int = 2 * 1024 * 1024
        private const val MAX_REDIRECTS: Int = 3
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}

package com.pulse.player

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.pulse.player.data.network.OnlineHttpClient
import com.pulse.player.data.network.OnlineHttpResponse
import com.pulse.player.data.online.AudiusMusicProvider
import com.pulse.player.data.online.JamendoMusicProvider
import com.pulse.player.data.online.OnlineCatalogUrlHelper
import com.pulse.player.data.online.OnlineMusicRepositoryImpl
import com.pulse.player.data.preferences.DataStoreOnlineApiKeyRepository
import com.pulse.player.data.preferences.OnlineApiBuildDefaults
import com.pulse.player.data.preferences.OnlineApiKeyCipher
import com.pulse.player.domain.model.ApiKeyValidationError
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.SaveApiKeyResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class OnlineMusicDataLayerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- 1. Stream URL validation via UrlValidator ---

    @Test
    fun `validateHttpsUrl accepts valid Jamendo and Audius HTTPS URLs and normalizes host`() {
        val jamendo = OnlineCatalogUrlHelper.validateHttpsUrl(
            "HTTPS://MP3D.JAMENDO.COM/?trackid=12345&format=mp32"
        )
        assertEquals("https://mp3d.jamendo.com/?trackid=12345&format=mp32", jamendo)

        val audius = OnlineCatalogUrlHelper.validateHttpsUrl(
            "https://api.audius.co/v1/tracks/D7KyD/stream?app_name=Pulse"
        )
        assertEquals("https://api.audius.co/v1/tracks/D7KyD/stream?app_name=Pulse", audius)
    }

    @Test
    fun `validateHttpsUrl rejects cleartext HTTP, local schemes, credentials, and malformed URLs`() {
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("http://mp3d.jamendo.com/track.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("file:///sdcard/song.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("content://media/external/audio/1"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("javascript:alert(1)"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("rtsp://stream.example.com/live"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("https://user:pass@api.jamendo.com/track.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("https://api.audius.co/track with space.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("   "))
    }

    // --- 2. Jamendo client behavior ---

    @Test
    fun `Jamendo provider returns MissingApiKey without calling HTTP when key is absent`() = runTest {
        val fakeHttp = RecordingHttpClient()
        val keyRepo = InMemoryApiKeyRepository()
        val provider = JamendoMusicProvider(fakeHttp, keyRepo)

        val result = provider.fetchFeaturedTracks(limit = 10, offset = 0)
        assertTrue(result is OnlineCatalogResult.Failure)
        val error = (result as OnlineCatalogResult.Failure).error
        assertTrue(error is OnlineCatalogError.MissingApiKey)
        assertEquals(OnlineAudioSource.JAMENDO, error.source)
        assertEquals(0, fakeHttp.requests.size)
    }

    @Test
    fun `Jamendo provider builds URL with saved key, maps valid tracks, and skips unsafe stream URLs`() = runTest {
        val fakeHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                statusCode = 200,
                body = """
                    {
                      "headers": { "status": "success", "code": 0, "error_message": "" },
                      "results": [
                        {
                          "id": "101",
                          "name": "Neon Horizon",
                          "artist_name": "Synth Wave",
                          "album_name": "Night Drive",
                          "duration": 215,
                          "image": "https://usercontent.jamendo.com/cover101.jpg",
                          "audio": "https://prod-1.storage.jamendo.com/?trackid=101&format=mp32",
                          "audiodownload": "https://prod-1.storage.jamendo.com/download/track/101/mp32",
                          "audiodownload_allowed": true,
                          "license_ccurl": "https://creativecommons.org/licenses/by-nc-sa/4.0/",
                          "shareurl": "https://www.jamendo.com/track/101"
                        },
                        {
                          "id": "102",
                          "name": "Unsafe Cleartext Track",
                          "artist_name": "Bad Host",
                          "duration": 180,
                          "audio": "http://insecure.example.com/track.mp3"
                        }
                      ]
                    }
                """.trimIndent()
            )
        )
        val keyRepo = InMemoryApiKeyRepository(mutableMapOf(OnlineAudioSource.JAMENDO to "test-jamendo-key"))
        val provider = JamendoMusicProvider(fakeHttp, keyRepo)

        val result = provider.searchTracks(query = "neon synth", limit = 15, offset = 5)
        assertTrue(result is OnlineCatalogResult.Success)
        val tracks = (result as OnlineCatalogResult.Success).tracks
        assertEquals(1, tracks.size)

        val track = tracks.first()
        assertEquals("jamendo:101", track.id)
        assertEquals("101", track.sourceTrackId)
        assertEquals(OnlineAudioSource.JAMENDO, track.source)
        assertEquals("Neon Horizon", track.title)
        assertEquals("Synth Wave", track.artist)
        assertEquals("Night Drive", track.album)
        assertEquals(215_000L, track.durationMs)
        assertEquals("https://usercontent.jamendo.com/cover101.jpg", track.artworkUrl)
        assertEquals("https://prod-1.storage.jamendo.com/?trackid=101&format=mp32", track.streamUrl)
        assertTrue(track.isDownloadAllowed)
        assertEquals("CC BY-NC-SA", track.licenseName)

        assertEquals(1, fakeHttp.requests.size)
        val requestUrl = fakeHttp.requests.first().first
        assertTrue(requestUrl.startsWith("https://api.jamendo.com/v3.0/tracks/?"))
        assertTrue(requestUrl.contains("client_id=test-jamendo-key"))
        assertTrue(requestUrl.contains("search=neon+synth"))
        assertTrue(requestUrl.contains("limit=15"))
        assertTrue(requestUrl.contains("offset=5"))
    }

    @Test
    fun `Jamendo provider handles malformed JSON, API error codes, and network failures safely`() = runTest {
        val keyRepo = InMemoryApiKeyRepository(mutableMapOf(OnlineAudioSource.JAMENDO to "my-client-id"))

        val malformedProvider = JamendoMusicProvider(
            RecordingHttpClient(nextResponse = OnlineHttpResponse(200, "{ not valid json")),
            keyRepo
        )
        val parseResult = malformedProvider.fetchFeaturedTracks()
        assertTrue((parseResult as OnlineCatalogResult.Failure).error is OnlineCatalogError.ParseError)

        val invalidKeyProvider = JamendoMusicProvider(
            RecordingHttpClient(
                nextResponse = OnlineHttpResponse(
                    200,
                    """{"headers":{"status":"failed","code":5,"error_message":"Invalid client_id"},"results":[]}"""
                )
            ),
            keyRepo
        )
        val authResult = invalidKeyProvider.fetchFeaturedTracks()
        val authError = (authResult as OnlineCatalogResult.Failure).error
        assertTrue(authError is OnlineCatalogError.HttpError && authError.statusCode == 401)

        val networkProvider = JamendoMusicProvider(
            RecordingHttpClient(throwOnRequest = IOException("Connection reset")),
            keyRepo
        )
        val netResult = networkProvider.fetchFeaturedTracks()
        assertTrue((netResult as OnlineCatalogResult.Failure).error is OnlineCatalogError.NetworkError)
    }

    // --- 3. Audius client behavior ---

    @Test
    fun `Audius provider works without API key and attaches header plus stream param when key is saved`() = runTest {
        val audiusBody = """
            {
              "data": [
                {
                  "id": "D7KyD",
                  "title": "Pulse Waves",
                  "genre": "Electronic",
                  "duration": 190,
                  "is_streamable": true,
                  "is_downloadable": true,
                  "permalink": "/artist/pulse-waves",
                  "user": { "name": "Nova", "handle": "nova_music" },
                  "artwork": {
                    "150x150": "https://creator.audius.co/art-150.jpg",
                    "480x480": "https://creator.audius.co/art-480.jpg"
                  }
                },
                {
                  "id": "skip1",
                  "title": "Blocked Track",
                  "is_streamable": false,
                  "duration": 120,
                  "user": { "name": "Locked" }
                }
              ]
            }
        """.trimIndent()

        // Without custom API key
        val httpNoKey = RecordingHttpClient(nextResponse = OnlineHttpResponse(200, audiusBody))
        val keyRepo = InMemoryApiKeyRepository()
        val providerNoKey = AudiusMusicProvider(httpNoKey, keyRepo)

        val publicResult = providerNoKey.fetchFeaturedTracks(limit = 10, offset = 0)
        assertTrue(publicResult is OnlineCatalogResult.Success)
        val publicTracks = (publicResult as OnlineCatalogResult.Success).tracks
        assertEquals(1, publicTracks.size)
        val track = publicTracks.first()
        assertEquals("audius:D7KyD", track.id)
        assertEquals("Pulse Waves", track.title)
        assertEquals("Nova", track.artist)
        assertEquals(190_000L, track.durationMs)
        assertEquals("https://creator.audius.co/art-480.jpg", track.artworkUrl)
        assertEquals("https://api.audius.co/v1/tracks/D7KyD/stream?app_name=Pulse", track.streamUrl)
        assertEquals("https://audius.co/artist/pulse-waves", track.permalinkUrl)
        assertTrue(httpNoKey.requests.first().second.isEmpty())

        // With saved custom API key
        keyRepo.saveApiKey(OnlineAudioSource.AUDIUS, "audius_key_9988")
        val httpWithKey = RecordingHttpClient(nextResponse = OnlineHttpResponse(200, audiusBody))
        val providerWithKey = AudiusMusicProvider(httpWithKey, keyRepo)

        val keyedResult = providerWithKey.searchTracks(query = "pulse", limit = 5, offset = 0)
        assertTrue(keyedResult is OnlineCatalogResult.Success)
        val keyedTrack = (keyedResult as OnlineCatalogResult.Success).tracks.first()
        assertEquals(
            "https://api.audius.co/v1/tracks/D7KyD/stream?app_name=Pulse&api_key=audius_key_9988",
            keyedTrack.streamUrl
        )
        assertEquals("audius_key_9988", httpWithKey.requests.first().second["x-api-key"])
    }

    // --- 4. Unified repository offline gating & partial success ---

    @Test
    fun `OnlineMusicRepository short-circuits when offline and merges partial provider success when online`() = runTest {
        val connectivity = FakeConnectivityRepository(initialOnline = false)
        val keyRepo = InMemoryApiKeyRepository() // Jamendo key missing; Audius public ready
        val audiusHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                200,
                """{"data":[{"id":"A1","title":"Open Beat","duration":120,"user":{"name":"DJ Open"}}]}"""
            )
        )
        val jamendoHttp = RecordingHttpClient()
        val repo = OnlineMusicRepositoryImpl(
            providers = listOf(
                JamendoMusicProvider(jamendoHttp, keyRepo),
                AudiusMusicProvider(audiusHttp, keyRepo)
            ),
            apiKeyRepository = keyRepo,
            connectivityRepository = connectivity
        )

        // Offline -> no HTTP calls at all
        val offlineResult = repo.fetchFeatured()
        assertTrue((offlineResult as OnlineCatalogResult.Failure).error is OnlineCatalogError.Offline)
        assertEquals(0, audiusHttp.requests.size)
        assertEquals(0, jamendoHttp.requests.size)

        // Online -> Audius succeeds while Jamendo reports MissingApiKey in sourceErrors
        connectivity.setOnline(true)
        val onlineResult = repo.fetchFeatured()
        assertTrue(onlineResult is OnlineCatalogResult.Success)
        val success = onlineResult as OnlineCatalogResult.Success
        assertEquals(1, success.tracks.size)
        assertEquals(OnlineAudioSource.AUDIUS, success.tracks.first().source)
        assertTrue(success.sourceErrors[OnlineAudioSource.JAMENDO] is OnlineCatalogError.MissingApiKey)

        // Validating tampered stream URL fails safely
        val tampered = OnlineTrack(
            id = "jamendo:bad",
            sourceTrackId = "bad",
            source = OnlineAudioSource.JAMENDO,
            title = "Tampered",
            artist = "Test",
            streamUrl = "http://evil.example.com/audio.mp3"
        )
        assertTrue(repo.resolveValidatedStreamUrl(tampered).isFailure)
    }

    // --- 5. Encrypted DataStore API Key repository validation, masking & build default fallback ---

    @Test
    fun `DataStoreOnlineApiKeyRepository validates, encrypts, masks, clears, and falls back to build defaults`() = runTest {
        val dataStoreFile = tempFolder.newFile("test_online_keys.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { dataStoreFile }
        )
        val fakeCipher = object : OnlineApiKeyCipher {
            override fun encrypt(plaintext: String): String = "cipher:$plaintext"
            override fun decrypt(encoded: String): String? =
                if (encoded.startsWith("cipher:")) encoded.removePrefix("cipher:") else null
        }
        val buildDefaults = OnlineApiBuildDefaults { source ->
            if (source == OnlineAudioSource.JAMENDO) "build-default-jamendo" else null
        }
        val repo = DataStoreOnlineApiKeyRepository(
            dataStore = dataStore,
            cipher = fakeCipher,
            buildDefaults = buildDefaults
        )

        // Build default is used before user saves any key
        assertEquals("build-default-jamendo", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        val initialConfigs = repo.providerConfigs.first()
        assertFalse(initialConfigs[OnlineAudioSource.JAMENDO]!!.hasUserApiKey)
        assertTrue(initialConfigs[OnlineAudioSource.JAMENDO]!!.hasBuildDefaultKey)
        assertTrue(initialConfigs[OnlineAudioSource.JAMENDO]!!.isReadyForRequests)
        assertTrue(initialConfigs[OnlineAudioSource.AUDIUS]!!.usesPublicAccessWithoutKey)

        // Validation rejects empty, spaces, control chars, too long
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.EMPTY),
            repo.saveApiKey(OnlineAudioSource.JAMENDO, "   ")
        )
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.CONTAINS_WHITESPACE),
            repo.saveApiKey(OnlineAudioSource.JAMENDO, "abc def")
        )
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.TOO_LONG),
            repo.saveApiKey(OnlineAudioSource.JAMENDO, "a".repeat(300))
        )

        // Valid key trims surrounding whitespace, overrides build default, and exposes masked preview only
        assertEquals(
            SaveApiKeyResult.Saved,
            repo.saveApiKey(OnlineAudioSource.JAMENDO, "  user_key_7890  ")
        )
        assertEquals("user_key_7890", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        val savedConfig = repo.providerConfigs.first()[OnlineAudioSource.JAMENDO]!!
        assertTrue(savedConfig.hasUserApiKey)
        assertEquals("••••7890", savedConfig.maskedKeyPreview)
        assertNotNull(savedConfig.maskedKeyPreview)
        assertFalse(savedConfig.maskedKeyPreview!!.contains("user_key"))

        // Clear removes user key and restores build default fallback
        repo.clearApiKey(OnlineAudioSource.JAMENDO)
        assertEquals("build-default-jamendo", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        val clearedConfig = repo.providerConfigs.first()[OnlineAudioSource.JAMENDO]!!
        assertFalse(clearedConfig.hasUserApiKey)
        assertNull(clearedConfig.maskedKeyPreview)
    }

    // --- Test Fakes ---

    private class RecordingHttpClient(
        private val nextResponse: OnlineHttpResponse = OnlineHttpResponse(200, "{}"),
        private val throwOnRequest: Throwable? = null
    ) : OnlineHttpClient {
        val requests = mutableListOf<Pair<String, Map<String, String>>>()

        override suspend fun get(
            url: String,
            headers: Map<String, String>
        ): OnlineHttpResponse {
            requests += url to headers
            throwOnRequest?.let { throw it }
            return nextResponse
        }
    }

    private class FakeConnectivityRepository(
        initialOnline: Boolean
    ) : NetworkConnectivityRepository {
        private val state = MutableStateFlow(initialOnline)
        override val isOnline: StateFlow<Boolean> = state

        fun setOnline(online: Boolean) {
            state.value = online
        }
    }

    private class InMemoryApiKeyRepository(
        initialKeys: MutableMap<OnlineAudioSource, String> = mutableMapOf()
    ) : OnlineApiKeyRepository {
        private val state = MutableStateFlow(initialKeys.toMap())

        override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>> =
            state.map { map ->
                OnlineAudioSource.entries.associateWith { source ->
                    val key = map[source]
                    OnlineProviderConfigState(
                        source = source,
                        hasUserApiKey = key != null,
                        maskedKeyPreview = key?.let(DataStoreOnlineApiKeyRepository::maskApiKey)
                    )
                }
            }

        override suspend fun getEffectiveApiKey(source: OnlineAudioSource): String? =
            state.value[source]

        override suspend fun saveApiKey(source: OnlineAudioSource, rawKey: String): SaveApiKeyResult {
            val trimmed = rawKey.trim()
            val error = DataStoreOnlineApiKeyRepository.validateApiKeyInput(trimmed)
            if (error != null) return SaveApiKeyResult.Invalid(error)
            state.value = state.value + (source to trimmed)
            return SaveApiKeyResult.Saved
        }

        override suspend fun clearApiKey(source: OnlineAudioSource) {
            state.value = state.value - source
        }
    }
}

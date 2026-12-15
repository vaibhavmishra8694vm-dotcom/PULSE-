package com.pulse.player

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.pulse.player.data.network.OnlineHttpClient
import com.pulse.player.data.network.OnlineHttpResponse
import com.pulse.player.data.online.JamendoMusicProvider
import com.pulse.player.data.online.JioSaavnProvider
import com.pulse.player.data.online.OnlineCatalogUrlHelper
import com.pulse.player.data.online.OnlineMusicRepositoryImpl
import com.pulse.player.data.preferences.DataStoreOnlineApiKeyRepository
import com.pulse.player.data.preferences.OnlineApiBuildDefaults
import com.pulse.player.data.preferences.OnlineApiKeyCipher
import com.pulse.player.domain.model.ApiKeyValidationError
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineConnectionTestResult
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

    // --- 1. Stream URL & Catalog Base URL validation via UrlValidator ---

    @Test
    fun `validateHttpsUrl accepts valid Jamendo and JioSaavn HTTPS URLs and normalizes host`() {
        val jamendo = OnlineCatalogUrlHelper.validateHttpsUrl(
            "HTTPS://MP3D.JAMENDO.COM/?trackid=12345&format=mp32"
        )
        assertEquals("https://mp3d.jamendo.com/?trackid=12345&format=mp32", jamendo)

        val jioSaavn = OnlineCatalogUrlHelper.validateHttpsUrl(
            "https://aac.saavncdn.com/814/kesariya_320.mp4"
        )
        assertEquals("https://aac.saavncdn.com/814/kesariya_320.mp4", jioSaavn)
    }

    @Test
    fun `validateHttpsUrl rejects cleartext HTTP, local schemes, credentials, and malformed URLs`() {
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("http://mp3d.jamendo.com/track.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("file:///sdcard/song.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("content://media/external/audio/1"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("javascript:alert(1)"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("rtsp://stream.example.com/live"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("https://user:pass@api.jamendo.com/track.mp3"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("https://aac.saavncdn.com/track with space.mp4"))
        assertNull(OnlineCatalogUrlHelper.validateHttpsUrl("   "))
    }

    @Test
    fun `validateCatalogBaseUrl enforces public HTTPS host and normalizes trailing slash and api suffix`() {
        assertEquals(
            "https://saavn-wrapper.example.com",
            OnlineCatalogUrlHelper.validateCatalogBaseUrl("  HTTPS://SAAVN-WRAPPER.EXAMPLE.COM/  ")
        )
        assertEquals(
            "https://saavn-wrapper.example.com",
            OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://saavn-wrapper.example.com/api/")
        )
        assertEquals(
            "https://saavn-wrapper.example.com/music",
            OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://saavn-wrapper.example.com/music/api")
        )

        // Rejects cleartext HTTP, query/fragment, credentials, loopback, private LAN, and metadata hosts
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("http://saavn-wrapper.example.com"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://saavn-wrapper.example.com?foo=bar"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://saavn-wrapper.example.com#frag"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://user:pass@saavn-wrapper.example.com"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://localhost:3000"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://127.0.0.1"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://192.168.1.10"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://10.0.0.2"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://169.254.169.254"))
        assertNull(OnlineCatalogUrlHelper.validateCatalogBaseUrl("https://intranet"))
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

    // --- 3. JioSaavn provider behavior ---

    @Test
    fun `JioSaavn provider returns MissingApiKey without calling HTTP when Base URL is absent`() = runTest {
        val fakeHttp = RecordingHttpClient()
        val keyRepo = InMemoryApiKeyRepository()
        val provider = JioSaavnProvider(fakeHttp, keyRepo)

        val result = provider.fetchFeaturedTracks(limit = 10, offset = 0)
        assertTrue(result is OnlineCatalogResult.Failure)
        val error = (result as OnlineCatalogResult.Failure).error
        assertTrue(error is OnlineCatalogError.MissingApiKey)
        assertEquals(OnlineAudioSource.JIOSAAVN, error.source)
        assertEquals(0, fakeHttp.requests.size)
    }

    @Test
    fun `JioSaavn provider parses songs, decodes HTML entities, selects 320kbps then 160kbps fallback, and skips HTTP`() = runTest {
        val jioSaavnSongsBody = """
            {
              "success": true,
              "data": {
                "total": 3,
                "start": 0,
                "results": [
                  {
                    "id": "s_kesariya",
                    "name": "Kesariya (From &quot;Brahmastra&quot;)",
                    "duration": 268,
                    "album": { "id": "alb1", "name": "Brahmastra &amp; Hits" },
                    "artists": {
                      "primary": [
                        { "id": "ar1", "name": "Pritam" },
                        { "id": "ar2", "name": "Arijit Singh" }
                      ]
                    },
                    "url": "https://www.jiosaavn.com/song/kesariya/s_kesariya",
                    "image": [
                      { "quality": "50x50", "url": "https://c.saavncdn.com/art_50x50.jpg" },
                      { "quality": "150x150", "url": "https://c.saavncdn.com/art_150x150.jpg" },
                      { "quality": "500x500", "url": "https://c.saavncdn.com/art_500x500.jpg" }
                    ],
                    "downloadUrl": [
                      { "quality": "96kbps", "url": "https://aac.saavncdn.com/kesariya_96.mp4" },
                      { "quality": "160kbps", "url": "https://aac.saavncdn.com/kesariya_160.mp4" },
                      { "quality": "320kbps", "url": "https://aac.saavncdn.com/kesariya_320.mp4" }
                    ]
                  },
                  {
                    "id": "s_fallback",
                    "name": "Tum Hi Ho&#039;s Acoustic",
                    "duration": "240",
                    "album": { "name": "Aashiqui 2" },
                    "primaryArtists": "Arijit Singh",
                    "image": [
                      { "quality": "150x150", "link": "https://c.saavncdn.com/aashiqui_150.jpg" }
                    ],
                    "downloadUrl": [
                      { "quality": "320kbps", "url": "http://insecure.saavncdn.com/bad_320.mp4" },
                      { "quality": "160kbps", "url": "https://aac.saavncdn.com/tumhiho_160.mp4" },
                      { "quality": "96kbps", "url": "https://aac.saavncdn.com/tumhiho_96.mp4" }
                    ]
                  },
                  {
                    "id": "s_blocked",
                    "name": "Insecure Only",
                    "duration": 180,
                    "downloadUrl": [
                      { "quality": "320kbps", "url": "http://cleartext.example.com/song.mp4" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val fakeHttp = RecordingHttpClient(nextResponse = OnlineHttpResponse(200, jioSaavnSongsBody))
        val keyRepo = InMemoryApiKeyRepository(
            mutableMapOf(OnlineAudioSource.JIOSAAVN to "https://saavn-api.example.com")
        )
        val provider = JioSaavnProvider(fakeHttp, keyRepo)

        val result = provider.searchTracks(query = "arijit singh", limit = 20, offset = 0)
        assertTrue(result is OnlineCatalogResult.Success)
        val tracks = (result as OnlineCatalogResult.Success).tracks
        assertEquals(2, tracks.size)

        val first = tracks[0]
        assertEquals("jiosaavn:s_kesariya", first.id)
        assertEquals("s_kesariya", first.sourceTrackId)
        assertEquals(OnlineAudioSource.JIOSAAVN, first.source)
        assertEquals("Kesariya (From \"Brahmastra\")", first.title)
        assertEquals("Pritam, Arijit Singh", first.artist)
        assertEquals("Brahmastra & Hits", first.album)
        assertEquals(268_000L, first.durationMs)
        assertEquals("https://c.saavncdn.com/art_500x500.jpg", first.artworkUrl)
        assertEquals("https://aac.saavncdn.com/kesariya_320.mp4", first.streamUrl)
        assertEquals("https://www.jiosaavn.com/song/kesariya/s_kesariya", first.permalinkUrl)

        val second = tracks[1]
        assertEquals("Tum Hi Ho's Acoustic", second.title)
        assertEquals("Arijit Singh", second.artist)
        assertEquals("Aashiqui 2", second.album)
        assertEquals(240_000L, second.durationMs)
        assertEquals("https://c.saavncdn.com/aashiqui_150.jpg", second.artworkUrl)
        // Cleartext 320kbps was skipped, safely fell back to HTTPS 160kbps
        assertEquals("https://aac.saavncdn.com/tumhiho_160.mp4", second.streamUrl)

        assertEquals(1, fakeHttp.requests.size)
        val requestUrl = fakeHttp.requests.first().first
        assertEquals(
            "https://saavn-api.example.com/api/search/songs?query=arijit+singh&page=0&limit=20",
            requestUrl
        )
    }

    @Test
    fun `JioSaavn provider supports songs by id, playlist search, playlist details, album search, and connection testing`() = runTest {
        val keyRepo = InMemoryApiKeyRepository(
            mutableMapOf(OnlineAudioSource.JIOSAAVN to "https://saavn-api.example.com")
        )

        val songByIdHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                200,
                """
                {
                  "success": true,
                  "data": [
                    {
                      "id": "abc99",
                      "name": "Channa Mereya",
                      "duration": 289,
                      "album": { "name": "Ae Dil Hai Mushkil" },
                      "artists": { "primary": [ { "name": "Arijit Singh" } ] },
                      "downloadUrl": [ { "quality": "320kbps", "url": "https://aac.saavncdn.com/channa_320.mp4" } ]
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val songResult = JioSaavnProvider(songByIdHttp, keyRepo).fetchSongById("abc99")
        assertTrue(songResult.isSuccess)
        assertEquals("Channa Mereya", songResult.getOrNull()?.title)
        assertEquals("https://saavn-api.example.com/api/songs/abc99", songByIdHttp.requests.first().first)

        val playlistsHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                200,
                """
                {
                  "success": true,
                  "data": {
                    "results": [
                      {
                        "id": "pl_101",
                        "name": "Top Bollywood &amp; Hits",
                        "songCount": 40,
                        "image": [ { "quality": "500x500", "url": "https://c.saavncdn.com/pl101_500.jpg" } ],
                        "url": "https://www.jiosaavn.com/featured/top-bollywood/pl_101"
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val providerPl = JioSaavnProvider(playlistsHttp, keyRepo)
        val playlists = providerPl.searchPlaylists("bollywood", limit = 6).getOrThrow()
        assertEquals(1, playlists.size)
        assertEquals("pl_101", playlists.first().sourcePlaylistId)
        assertEquals("Top Bollywood & Hits", playlists.first().title)
        assertEquals(40, playlists.first().songCount)
        assertFalse(playlists.first().isAlbum)
        assertEquals(
            "https://saavn-api.example.com/api/search/playlists?query=bollywood&page=0&limit=6",
            playlistsHttp.requests.first().first
        )

        val albumsResult = providerPl.searchAlbums("brahmastra", limit = 5).getOrThrow()
        assertEquals(1, albumsResult.size)
        assertTrue(albumsResult.first().isAlbum)
        assertEquals(
            "https://saavn-api.example.com/api/search/albums?query=brahmastra&page=0&limit=5",
            playlistsHttp.requests[1].first
        )

        // testConnection: rejects invalid/private URL without making HTTP calls
        val probeHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                200,
                """{"success":true,"data":{"results":[{"id":"t1","name":"Apna Bana Le","duration":261,"artists":{"primary":[{"name":"Arijit Singh"}]},"downloadUrl":[{"quality":"320kbps","url":"https://aac.saavncdn.com/apna_320.mp4"}]}]}}"""
            )
        )
        val probeProvider = JioSaavnProvider(probeHttp, keyRepo)
        assertTrue(probeProvider.testConnection("http://saavn-api.example.com") is OnlineConnectionTestResult.Failure)
        assertTrue(probeProvider.testConnection("https://127.0.0.1:3000") is OnlineConnectionTestResult.Failure)
        assertEquals(0, probeHttp.requests.size)

        val okTest = probeProvider.testConnection("https://saavn-api.example.com/api/")
        assertTrue(okTest is OnlineConnectionTestResult.Success)
        val ok = okTest as OnlineConnectionTestResult.Success
        assertEquals(1, ok.matchedTracksCount)
        assertEquals("https://saavn-api.example.com", ok.normalizedBaseUrl)
        assertEquals(1, probeHttp.requests.size)
    }

    // --- 4. Unified repository offline gating & partial success ---

    @Test
    fun `OnlineMusicRepository short-circuits when offline and merges partial provider success when online`() = runTest {
        val connectivity = FakeConnectivityRepository(initialOnline = false)
        val keyRepo = InMemoryApiKeyRepository(
            mutableMapOf(OnlineAudioSource.JIOSAAVN to "https://saavn-api.example.com")
        ) // Jamendo key missing; JioSaavn Base URL configured
        val jioSaavnHttp = RecordingHttpClient(
            nextResponse = OnlineHttpResponse(
                200,
                """{"success":true,"data":{"results":[{"id":"J1","name":"Kesariya","duration":240,"artists":{"primary":[{"name":"Arijit Singh"}]},"downloadUrl":[{"quality":"320kbps","url":"https://aac.saavncdn.com/j1_320.mp4"}]}]}}"""
            )
        )
        val jamendoHttp = RecordingHttpClient()
        val repo = OnlineMusicRepositoryImpl(
            providers = listOf(
                JioSaavnProvider(jioSaavnHttp, keyRepo),
                JamendoMusicProvider(jamendoHttp, keyRepo)
            ),
            apiKeyRepository = keyRepo,
            connectivityRepository = connectivity
        )

        // Offline -> no HTTP calls at all
        val offlineResult = repo.fetchFeatured()
        assertTrue((offlineResult as OnlineCatalogResult.Failure).error is OnlineCatalogError.Offline)
        assertEquals(0, jioSaavnHttp.requests.size)
        assertEquals(0, jamendoHttp.requests.size)

        // Online -> JioSaavn succeeds while Jamendo reports MissingApiKey in sourceErrors
        connectivity.setOnline(true)
        val onlineResult = repo.fetchFeatured()
        assertTrue(onlineResult is OnlineCatalogResult.Success)
        val success = onlineResult as OnlineCatalogResult.Success
        assertEquals(1, success.tracks.size)
        assertEquals(OnlineAudioSource.JIOSAAVN, success.tracks.first().source)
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

    // --- 5. Encrypted DataStore API Key & Base URL repository validation, masking & build default fallback ---

    @Test
    fun `DataStoreOnlineApiKeyRepository validates, encrypts, masks Jamendo keys and normalizes JioSaavn Base URLs`() = runTest {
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

        // Build default is used for Jamendo before user saves any key; JioSaavn starts unconfigured
        assertEquals("build-default-jamendo", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        assertNull(repo.getEffectiveApiKey(OnlineAudioSource.JIOSAAVN))
        val initialConfigs = repo.providerConfigs.first()
        assertFalse(initialConfigs[OnlineAudioSource.JAMENDO]!!.hasUserApiKey)
        assertTrue(initialConfigs[OnlineAudioSource.JAMENDO]!!.hasBuildDefaultKey)
        assertTrue(initialConfigs[OnlineAudioSource.JAMENDO]!!.isReadyForRequests)
        assertFalse(initialConfigs[OnlineAudioSource.JIOSAAVN]!!.isReadyForRequests)
        assertNull(initialConfigs[OnlineAudioSource.JIOSAAVN]!!.savedBaseUrl)

        // Jamendo validation rejects empty, spaces, too long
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

        // Valid Jamendo key overrides build default and exposes masked preview only
        assertEquals(
            SaveApiKeyResult.Saved,
            repo.saveApiKey(OnlineAudioSource.JAMENDO, "  user_key_7890  ")
        )
        assertEquals("user_key_7890", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        val savedJamendo = repo.providerConfigs.first()[OnlineAudioSource.JAMENDO]!!
        assertTrue(savedJamendo.hasUserApiKey)
        assertEquals("••••7890", savedJamendo.maskedKeyPreview)
        assertNotNull(savedJamendo.maskedKeyPreview)
        assertFalse(savedJamendo.maskedKeyPreview!!.contains("user_key"))

        // JioSaavn Base URL validation rejects cleartext HTTP, query strings, and loopback/private hosts
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.INVALID_BASE_URL),
            repo.saveApiKey(OnlineAudioSource.JIOSAAVN, "http://saavn.example.com")
        )
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.UNSAFE_HOST),
            repo.saveApiKey(OnlineAudioSource.JIOSAAVN, "https://localhost:3000")
        )
        assertEquals(
            SaveApiKeyResult.Invalid(ApiKeyValidationError.UNSAFE_HOST),
            repo.saveApiKey(OnlineAudioSource.JIOSAAVN, "https://192.168.1.50")
        )

        // Valid JioSaavn Base URL normalizes trailing /api/ and exposes host preview + savedBaseUrl
        assertEquals(
            SaveApiKeyResult.Saved,
            repo.saveApiKey(OnlineAudioSource.JIOSAAVN, "  https://my-saavn.vercel.app/api/  ")
        )
        assertEquals("https://my-saavn.vercel.app", repo.getEffectiveApiKey(OnlineAudioSource.JIOSAAVN))
        val savedSaavn = repo.providerConfigs.first()[OnlineAudioSource.JIOSAAVN]!!
        assertTrue(savedSaavn.hasUserApiKey)
        assertTrue(savedSaavn.isReadyForRequests)
        assertEquals("https://my-saavn.vercel.app", savedSaavn.savedBaseUrl)
        assertEquals("my-saavn.vercel.app", savedSaavn.maskedKeyPreview)

        // Clear removes user key / Base URL cleanly
        repo.clearApiKey(OnlineAudioSource.JAMENDO)
        repo.clearApiKey(OnlineAudioSource.JIOSAAVN)
        assertEquals("build-default-jamendo", repo.getEffectiveApiKey(OnlineAudioSource.JAMENDO))
        assertNull(repo.getEffectiveApiKey(OnlineAudioSource.JIOSAAVN))
        val clearedConfigs = repo.providerConfigs.first()
        assertFalse(clearedConfigs[OnlineAudioSource.JAMENDO]!!.hasUserApiKey)
        assertNull(clearedConfigs[OnlineAudioSource.JAMENDO]!!.maskedKeyPreview)
        assertFalse(clearedConfigs[OnlineAudioSource.JIOSAAVN]!!.isReadyForRequests)
        assertNull(clearedConfigs[OnlineAudioSource.JIOSAAVN]!!.savedBaseUrl)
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
                    val value = map[source]
                    OnlineProviderConfigState(
                        source = source,
                        hasUserApiKey = value != null,
                        maskedKeyPreview = when {
                            value == null -> null
                            source.usesBaseUrlConfig -> value.removePrefix("https://")
                            else -> DataStoreOnlineApiKeyRepository.maskApiKey(value)
                        },
                        savedBaseUrl = if (source.usesBaseUrlConfig) value else null
                    )
                }
            }

        override suspend fun getEffectiveApiKey(source: OnlineAudioSource): String? =
            state.value[source]

        override suspend fun saveApiKey(source: OnlineAudioSource, rawKey: String): SaveApiKeyResult {
            val trimmed = rawKey.trim()
            val error = if (source.usesBaseUrlConfig) {
                DataStoreOnlineApiKeyRepository.validateBaseUrlInput(trimmed)
            } else {
                DataStoreOnlineApiKeyRepository.validateApiKeyInput(trimmed)
            }
            if (error != null) return SaveApiKeyResult.Invalid(error)
            val normalized = if (source.usesBaseUrlConfig) {
                OnlineCatalogUrlHelper.validateCatalogBaseUrl(trimmed)
                    ?: return SaveApiKeyResult.Invalid(ApiKeyValidationError.INVALID_BASE_URL)
            } else {
                trimmed
            }
            state.value = state.value + (source to normalized)
            return SaveApiKeyResult.Saved
        }

        override suspend fun clearApiKey(source: OnlineAudioSource) {
            state.value = state.value - source
        }
    }
}

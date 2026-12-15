package com.pulse.player

import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.ui.library.HomeCatalogMode
import com.pulse.player.ui.library.HomeCollectionKind
import com.pulse.player.ui.library.HomeCuratedFeedBuilder
import com.pulse.player.ui.library.HomeShelfAction
import com.pulse.player.ui.library.OnlineCatalogViewModel
import com.pulse.player.ui.library.OnlineTrackMapper
import com.pulse.player.ui.library.RecentCollectionVisit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeCuratedFeedTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `top quick access prioritizes recent playlists, albums, and recent plays over loose catalog songs`() {
        val local1 = localSong(1L, "Midnight City", "M83", "Hurry Up")
        val local2 = localSong(2L, "Wait", "M83", "Hurry Up")
        val local3 = localSong(3L, "Outro", "M83", "Hurry Up")
        val playlist = Playlist(
            id = 7L,
            name = "Late Night Drive",
            createdAt = 1_000L,
            songs = listOf(local1, local2)
        )
        val album = Album(
            key = "hurry up",
            name = "Hurry Up",
            artist = "M83",
            albumArtUri = local1.albumArtUri,
            songs = listOf(local1, local2, local3)
        )
        val recentPlays = listOf(
            RecentPlayRecord(
                historyId = 1L,
                songId = 1L,
                title = local1.title,
                artist = local1.artist,
                album = local1.album,
                albumArtUri = local1.albumArtUri,
                contentUri = local1.contentUri,
                durationMs = local1.durationMs,
                playedAtMs = 50_000L
            )
        )
        val visitedPlaylist = RecentCollectionVisit(
            id = "playlist:7",
            kind = HomeCollectionKind.PLAYLIST,
            title = playlist.name,
            subtitle = "Playlist · 2",
            artworkUris = listOfNotNull(local1.albumArtUri),
            visitedAtMs = 90_000L,
            playlistId = 7L,
            isOnline = false
        )

        val feed = HomeCuratedFeedBuilder.build(
            mode = HomeCatalogMode.ONLINE_CATALOG,
            localSongs = listOf(local1, local2, local3),
            localAlbums = listOf(album),
            localArtists = emptyList(),
            playlists = listOf(playlist),
            likedSongIds = setOf(1L),
            recentPlays = recentPlays,
            mostPlayedSongs = emptyList(),
            recentVisits = listOf(visitedPlaylist),
            onlineTracks = sampleOnlineTracks(),
            onlineSongs = sampleOnlineSongs(),
            onlineAlbums = emptyList(),
            onlineArtists = emptyList(),
            discoveryMixTracks = emptyMap()
        )

        assertTrue(feed.quickAccessItems.isNotEmpty())
        assertEquals(HomeCollectionKind.PLAYLIST, feed.quickAccessItems.first().kind)
        assertEquals("Late Night Drive", feed.quickAccessItems.first().title)
        assertTrue(feed.quickAccessItems.any { it.kind == HomeCollectionKind.ALBUM && it.title == "Hurry Up" })
        assertTrue(feed.quickAccessItems.any { it.kind == HomeCollectionKind.FAVORITES })

        val recentsShelf = feed.shelves.firstOrNull { it.id == "shelf_recents" }
        assertNotNull(recentsShelf)
        assertEquals(HomeShelfAction.OPEN_RECENTS, recentsShelf!!.actionTarget)
    }

    @Test
    fun `online mode builds curated trending hindi, bollywood, arijit romantic, mood genre, and artist shelves`() {
        val onlineTracks = sampleOnlineTracks()
        val onlineSongs = onlineTracks.mapNotNull { OnlineTrackMapper.toValidatedSongOrNull(it) }
        val hindiSongs = listOf(
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:h1", "Kesariya", "Pritam, Arijit Singh", "Brahmastra")
            )!!,
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:h2", "Apna Bana Le", "Arijit Singh", "Bhediya")
            )!!
        )
        val arijitSongs = listOf(
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:r1", "Tum Hi Ho", "Arijit Singh", "Aashiqui 2")
            )!!,
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:r2", "Channa Mereya", "Arijit Singh", "Ae Dil Hai Mushkil")
            )!!
        )
        val regionalSongs = listOf(
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:p1", "Softly", "Karan Aujla", "Making Memories")
            )!!,
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jiosaavn:p2", "Lover", "Diljit Dosanjh", "MoonChild Era")
            )!!
        )
        val chillSongs = listOf(
            OnlineTrackMapper.toValidatedSongOrNull(
                sampleOnlineTrack("jamendo:c1", "Rainy Lo-Fi", "Cloud Nine", "Lo-Fi")
            )!!
        )
        val onlineArtists = listOf(
            Artist(
                key = "arijit singh",
                name = "Arijit Singh",
                avatarUri = onlineSongs.first().albumArtUri,
                albumCount = 2,
                songs = onlineSongs.take(2)
            )
        )

        val feed = HomeCuratedFeedBuilder.build(
            mode = HomeCatalogMode.ONLINE_CATALOG,
            localSongs = emptyList(),
            localAlbums = emptyList(),
            localArtists = emptyList(),
            playlists = emptyList(),
            likedSongIds = emptySet(),
            recentPlays = emptyList(),
            mostPlayedSongs = emptyList(),
            recentVisits = emptyList(),
            onlineTracks = onlineTracks,
            onlineSongs = onlineSongs,
            onlineAlbums = emptyList(),
            onlineArtists = onlineArtists,
            discoveryMixTracks = mapOf(
                HomeCuratedFeedBuilder.DISCOVERY_KEY_HINDI to hindiSongs,
                HomeCuratedFeedBuilder.DISCOVERY_KEY_ARIJIT to arijitSongs,
                HomeCuratedFeedBuilder.DISCOVERY_KEY_REGIONAL to regionalSongs,
                HomeCuratedFeedBuilder.DISCOVERY_KEY_CHILL to chillSongs
            )
        )

        val shelfIds = feed.shelves.map { it.id }
        assertTrue(shelfIds.contains("shelf_trending"))
        assertTrue(shelfIds.contains("shelf_hindi_regional"))
        assertTrue(shelfIds.contains("shelf_mood_genre"))
        assertTrue(shelfIds.contains("shelf_online_artists"))

        val trendingShelf = feed.shelves.first { it.id == "shelf_trending" }
        assertEquals(HomeShelfAction.SHOW_ALL_SONGS, trendingShelf.actionTarget)
        assertTrue(trendingShelf.cards.any { it.title == "Trending Hindi" })
        assertTrue(trendingShelf.cards.all { it.mixId != null && feed.mixesById.containsKey(it.mixId) })

        val hindiShelf = feed.shelves.first { it.id == "shelf_hindi_regional" }
        assertTrue(hindiShelf.cards.any { it.title == "Bollywood Hits" })
        assertTrue(hindiShelf.cards.any { it.title == "Arijit Singh & Romantic Mix" })
        assertTrue(hindiShelf.cards.any { it.title == "Desi & Punjabi Vibes" })
    }

    @Test
    fun `device mode excludes online tracks, online visits, and online shelves cleanly`() {
        val local1 = localSong(10L, "Local Song 1", "Device Artist", "Device Album")
        val local2 = localSong(11L, "Local Song 2", "Device Artist", "Device Album")
        val playlist = Playlist(id = 3L, name = "Road Trip", createdAt = 100L, songs = listOf(local1))
        val localAlbum = Album(
            key = "device album",
            name = "Device Album",
            artist = "Device Artist",
            albumArtUri = local1.albumArtUri,
            songs = listOf(local1, local2)
        )
        val localArtist = Artist(
            key = "device artist",
            name = "Device Artist",
            avatarUri = local1.albumArtUri,
            albumCount = 1,
            songs = listOf(local1, local2)
        )
        val onlineRecent = RecentPlayRecord(
            historyId = 99L,
            songId = -500L,
            title = "Online Track",
            artist = "Stream Artist",
            album = "Online",
            albumArtUri = "https://c.saavncdn.com/art.jpg",
            contentUri = "https://aac.saavncdn.com/tracks/500_320.mp4",
            durationMs = 200_000L,
            playedAtMs = 80_000L
        )
        val localRecent = RecentPlayRecord(
            historyId = 100L,
            songId = 10L,
            title = local1.title,
            artist = local1.artist,
            album = local1.album,
            albumArtUri = local1.albumArtUri,
            contentUri = local1.contentUri,
            durationMs = local1.durationMs,
            playedAtMs = 70_000L
        )
        val onlineVisit = RecentCollectionVisit(
            id = "mix:online_trending_now",
            kind = HomeCollectionKind.CURATED_MIX,
            title = "Trending Now",
            subtitle = "Mix",
            artworkUris = emptyList(),
            visitedAtMs = 95_000L,
            mixId = "online_trending_now",
            isOnline = true
        )

        val feed = HomeCuratedFeedBuilder.build(
            mode = HomeCatalogMode.DEVICE_USER_SELECTED,
            localSongs = listOf(local1, local2),
            localAlbums = listOf(localAlbum),
            localArtists = listOf(localArtist),
            playlists = listOf(playlist),
            likedSongIds = setOf(10L),
            recentPlays = listOf(onlineRecent, localRecent),
            mostPlayedSongs = listOf(
                MostPlayedSongStat(10L, local1.title, local1.artist, local1.album, local1.albumArtUri, 5, 600_000L),
                MostPlayedSongStat(11L, local2.title, local2.artist, local2.album, local2.albumArtUri, 3, 400_000L)
            ),
            recentVisits = listOf(onlineVisit),
            onlineTracks = sampleOnlineTracks(),
            onlineSongs = sampleOnlineSongs(),
            onlineAlbums = emptyList(),
            onlineArtists = emptyList(),
            discoveryMixTracks = emptyMap()
        )

        assertTrue(feed.quickAccessItems.none { it.isOnline })
        assertTrue(feed.shelves.none { it.id == "shelf_trending" || it.id == "shelf_hindi_regional" })
        assertTrue(feed.shelves.any { it.id == "shelf_device_playlists" })
        assertTrue(feed.shelves.any { it.id == "shelf_device_albums" })
        assertTrue(feed.shelves.any { it.id == "shelf_device_artists" })
        assertTrue(feed.shelves.flatMap { it.cards }.none { it.isOnline })
    }

    @Test
    fun `OnlineCatalogViewModel loads JioSaavn Hindi discovery shelves when enabled and online`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(sampleOnlineTracks()),
            searchByQuery = { q ->
                when {
                    q.contains("bollywood") -> OnlineCatalogResult.Success(
                        listOf(sampleOnlineTrack("jiosaavn:hi1", "Kesariya", "Arijit Singh", "Brahmastra"))
                    )
                    q.contains("arijit") -> OnlineCatalogResult.Success(
                        listOf(sampleOnlineTrack("jiosaavn:ar1", "Tum Hi Ho", "Arijit Singh", "Aashiqui 2"))
                    )
                    q.contains("lofi") -> OnlineCatalogResult.Success(
                        listOf(sampleOnlineTrack("jamendo:lo1", "Midnight Study", "Chillhop", "Lo-Fi"))
                    )
                    else -> OnlineCatalogResult.Success(emptyList())
                }
            }
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
            enableDiscoveryShelves = true
        )

        advanceUntilIdle()

        val discovery = vm.uiState.value.discoveryMixTracks
        assertEquals(1, discovery[HomeCuratedFeedBuilder.DISCOVERY_KEY_HINDI]?.size)
        assertEquals(1, discovery[HomeCuratedFeedBuilder.DISCOVERY_KEY_ARIJIT]?.size)
        assertEquals(1, discovery[HomeCuratedFeedBuilder.DISCOVERY_KEY_CHILL]?.size)
    }

    // --- Helpers ---

    private fun localSong(id: Long, title: String, artist: String, album: String): Song = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 200_000L,
        albumArtUri = "content://media/external/audio/albumart/$id",
        contentUri = "content://media/external/audio/media/$id",
        dateAddedSeconds = 1_700_000_000L + id
    )

    private fun sampleOnlineTrack(
        id: String,
        title: String,
        artist: String,
        album: String
    ): OnlineTrack = OnlineTrack(
        id = id,
        sourceTrackId = id,
        source = if (id.startsWith("jamendo")) OnlineAudioSource.JAMENDO else OnlineAudioSource.JIOSAAVN,
        title = title,
        artist = artist,
        album = album,
        durationMs = 210_000L,
        artworkUrl = "https://c.saavncdn.com/art/${id.replace(':', '_')}_500x500.jpg",
        streamUrl = "https://aac.saavncdn.com/tracks/${id.replace(':', '_')}_320.mp4"
    )

    private fun sampleOnlineTracks(): List<OnlineTrack> = listOf(
        sampleOnlineTrack("jiosaavn:1", "Kesariya", "Arijit Singh", "Brahmastra"),
        sampleOnlineTrack("jiosaavn:2", "Apna Bana Le", "Arijit Singh", "Bhediya"),
        sampleOnlineTrack("jiosaavn:3", "Chaleya", "Arijit Singh", "Jawan"),
        sampleOnlineTrack("jamendo:4", "Sunset Acoustic", "Solstice", "Acoustic"),
        sampleOnlineTrack("jamendo:5", "Warm Breeze", "Solstice", "Acoustic"),
        sampleOnlineTrack("jamendo:6", "City Lights", "Velvet", "Indie")
    )

    private fun sampleOnlineSongs(): List<Song> =
        sampleOnlineTracks().mapNotNull { OnlineTrackMapper.toValidatedSongOrNull(it) }

    private class FakeConnectivityRepo(initialOnline: Boolean) : NetworkConnectivityRepository {
        private val state = MutableStateFlow(initialOnline)
        override val isOnline: StateFlow<Boolean> = state
    }

    private class FakeOnlineMusicRepo(
        private val featuredResult: OnlineCatalogResult,
        private val searchByQuery: (String) -> OnlineCatalogResult
    ) : OnlineMusicRepository {
        override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>> =
            MutableStateFlow(emptyMap())

        override suspend fun fetchFeatured(
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult = featuredResult

        override suspend fun search(
            query: String,
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult = searchByQuery(query)

        override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> =
            Result.success(track.streamUrl)
    }
}

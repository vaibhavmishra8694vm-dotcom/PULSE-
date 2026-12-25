package com.pulse.player

import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.library.HomeCollectionKind
import com.pulse.player.ui.library.HomeCuratedFeedBuilder
import com.pulse.player.ui.library.HomeShelfAction
import com.pulse.player.ui.library.RecentCollectionVisit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeCuratedFeedTest {

    @Test
    fun `top quick access prioritizes recent playlists, albums, and recent plays`() {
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
            playlistId = 7L
        )

        val feed = HomeCuratedFeedBuilder.build(
            localSongs = listOf(local1, local2, local3),
            localAlbums = listOf(album),
            localArtists = emptyList(),
            playlists = listOf(playlist),
            likedSongIds = setOf(1L),
            recentPlays = recentPlays,
            mostPlayedSongs = emptyList(),
            recentVisits = listOf(visitedPlaylist)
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
    fun `local feed builds playlists, mixes, albums, and artists shelves and ignores negative history ids`() {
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
        val legacyNegativeRecent = RecentPlayRecord(
            historyId = 99L,
            songId = -500L,
            title = "Legacy Removed Track",
            artist = "Old Stream Artist",
            album = "Old Catalog",
            albumArtUri = null,
            contentUri = "https://example.invalid/removed.mp4",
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
        val staleMixVisit = RecentCollectionVisit(
            id = "mix:removed_online_mix",
            kind = HomeCollectionKind.CURATED_MIX,
            title = "Removed Mix",
            subtitle = "Mix",
            artworkUris = emptyList(),
            visitedAtMs = 95_000L,
            mixId = "removed_online_mix"
        )

        val feed = HomeCuratedFeedBuilder.build(
            localSongs = listOf(local1, local2),
            localAlbums = listOf(localAlbum),
            localArtists = listOf(localArtist),
            playlists = listOf(playlist),
            likedSongIds = setOf(10L),
            recentPlays = listOf(legacyNegativeRecent, localRecent),
            mostPlayedSongs = listOf(
                MostPlayedSongStat(10L, local1.title, local1.artist, local1.album, local1.albumArtUri, 5, 600_000L),
                MostPlayedSongStat(11L, local2.title, local2.artist, local2.album, local2.albumArtUri, 3, 400_000L)
            ),
            recentVisits = listOf(staleMixVisit)
        )

        assertTrue(feed.shelves.any { it.id == "shelf_device_playlists" })
        assertTrue(feed.shelves.any { it.id == "shelf_device_albums" })
        assertTrue(feed.shelves.any { it.id == "shelf_device_artists" })
        assertTrue(feed.quickAccessItems.none { it.title == "Legacy Removed Track" || it.title == "Removed Mix" })
        assertTrue(feed.mixesById.containsKey("local_on_repeat"))
        assertTrue(feed.mixesById.containsKey("local_recently_added"))
        assertTrue(feed.mixesById.containsKey("local_device_mix"))
    }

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
}

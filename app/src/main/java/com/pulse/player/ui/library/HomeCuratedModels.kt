package com.pulse.player.ui.library

import androidx.compose.runtime.Immutable
import com.pulse.player.R
import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import java.util.Locale

enum class HomeCollectionKind {
    PLAYLIST,
    ALBUM,
    ARTIST,
    CURATED_MIX,
    FAVORITES,
    RECENT_TRACK
}

enum class HomeMixCategory {
    LOCAL_MIX
}

enum class HomeShelfAction {
    OPEN_RECENTS,
    SHOW_ALL_SONGS,
    SHOW_ALL_ALBUMS,
    SHOW_ALL_ARTISTS
}

@Immutable
data class RecentCollectionVisit(
    val id: String,
    val kind: HomeCollectionKind,
    val title: String,
    val subtitle: String,
    val artworkUris: List<String>,
    val visitedAtMs: Long,
    val playlistId: Long? = null,
    val albumKey: String? = null,
    val artistKey: String? = null,
    val mixId: String? = null
)

@Immutable
data class HomeQuickAccessItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUris: List<String>,
    val kind: HomeCollectionKind,
    val song: Song? = null,
    val playlistId: Long? = null,
    val albumKey: String? = null,
    val artistKey: String? = null,
    val mixId: String? = null
)

@Immutable
data class HomeCuratedMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: HomeMixCategory,
    val artworkUris: List<String>,
    val songs: List<Song>
)

@Immutable
data class HomeShelfCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUris: List<String>,
    val kind: HomeCollectionKind,
    val isCircular: Boolean = false,
    val song: Song? = null,
    val playlistId: Long? = null,
    val albumKey: String? = null,
    val artistKey: String? = null,
    val mixId: String? = null
)

@Immutable
data class HomeShelfSection(
    val id: String,
    val titleRes: Int,
    val actionTarget: HomeShelfAction? = null,
    val cards: List<HomeShelfCard>
)

@Immutable
data class HomeCuratedFeedState(
    val quickAccessItems: List<HomeQuickAccessItem> = emptyList(),
    val shelves: List<HomeShelfSection> = emptyList(),
    val mixesById: Map<String, HomeCuratedMix> = emptyMap()
) {
    val isEmpty: Boolean
        get() = quickAccessItems.isEmpty() && shelves.isEmpty()
}

/**
 * Pure, deterministic builder transforming Room listening history and local playlists/albums/artists
 * into a curated offline Home feed.
 */
object HomeCuratedFeedBuilder {

    private const val MAX_QUICK_ACCESS_ITEMS = 6
    private const val MAX_SHELF_ITEMS = 12
    private const val MAX_COLLAGE_COVERS = 4

    fun build(
        localSongs: List<Song>,
        localAlbums: List<Album>,
        localArtists: List<Artist>,
        playlists: List<Playlist>,
        likedSongIds: Set<Long>,
        recentPlays: List<RecentPlayRecord>,
        mostPlayedSongs: List<MostPlayedSongStat>,
        recentVisits: List<RecentCollectionVisit>,
        likedSongsLabel: String = "Liked Songs",
        playlistTypeLabel: String = "Playlist",
        albumTypeLabel: String = "Album",
        artistTypeLabel: String = "Artist",
        mixTypeLabel: String = "Mix",
        recentsSectionTitleRes: Int = R.string.home_section_recents,
        yourPlaylistsSectionTitleRes: Int = R.string.home_section_your_playlists,
        deviceAlbumsSectionTitleRes: Int = R.string.home_section_device_albums,
        deviceArtistsSectionTitleRes: Int = R.string.home_section_device_artists
    ): HomeCuratedFeedState {
        val localSongsById = localSongs.associateBy { it.id }
        val playlistsById = playlists.associateBy { it.id }
        val localAlbumsByKey = localAlbums.associateBy { it.key }
        val likedSongs = localSongs.filter { it.id in likedSongIds }

        val mixesById = LinkedHashMap<String, HomeCuratedMix>()
        val localMixes = buildLocalCuratedMixes(
            localSongs = localSongs,
            mostPlayedSongs = mostPlayedSongs,
            recentPlays = recentPlays,
            localSongsById = localSongsById
        ).also { list ->
            list.forEach { mixesById[it.id] = it }
        }

        val recentMusicItems = buildRecentMusicItems(
            recentPlays = recentPlays,
            recentVisits = recentVisits,
            playlists = playlists,
            playlistsById = playlistsById,
            likedSongs = likedSongs,
            likedSongsLabel = likedSongsLabel,
            localSongsById = localSongsById,
            localAlbumsByKey = localAlbumsByKey,
            mixesById = mixesById,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            mixTypeLabel = mixTypeLabel
        )

        val quickAccessItems = buildQuickAccessGridItems(
            recentMusicItems = recentMusicItems,
            playlists = playlists,
            likedSongs = likedSongs,
            likedSongsLabel = likedSongsLabel,
            localMixes = localMixes,
            localAlbums = localAlbums,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            mixTypeLabel = mixTypeLabel
        )

        val shelves = ArrayList<HomeShelfSection>(4)

        val recentsCards = recentMusicItems.take(MAX_SHELF_ITEMS).map { item ->
            HomeShelfCard(
                id = "recent_${item.id}",
                title = item.title,
                subtitle = item.subtitle,
                artworkUris = item.artworkUris,
                kind = item.kind,
                isCircular = item.kind == HomeCollectionKind.ARTIST,
                song = item.song,
                playlistId = item.playlistId,
                albumKey = item.albumKey,
                artistKey = item.artistKey,
                mixId = item.mixId
            )
        }
        if (recentsCards.isNotEmpty()) {
            shelves += HomeShelfSection(
                id = "shelf_recents",
                titleRes = recentsSectionTitleRes,
                actionTarget = HomeShelfAction.OPEN_RECENTS,
                cards = recentsCards
            )
        }

        val personalCards = buildPersonalPlaylistAndMixCards(
            playlists = playlists,
            likedSongs = likedSongs,
            likedSongsLabel = likedSongsLabel,
            localMixes = localMixes,
            playlistTypeLabel = playlistTypeLabel
        )
        if (personalCards.isNotEmpty()) {
            shelves += HomeShelfSection(
                id = "shelf_device_playlists",
                titleRes = yourPlaylistsSectionTitleRes,
                actionTarget = HomeShelfAction.SHOW_ALL_SONGS,
                cards = personalCards
            )
        }

        if (localAlbums.isNotEmpty()) {
            shelves += HomeShelfSection(
                id = "shelf_device_albums",
                titleRes = deviceAlbumsSectionTitleRes,
                actionTarget = HomeShelfAction.SHOW_ALL_ALBUMS,
                cards = localAlbums.take(MAX_SHELF_ITEMS).map { album ->
                    HomeShelfCard(
                        id = "album_${album.key}",
                        title = album.name,
                        subtitle = album.artist.ifBlank { albumTypeLabel },
                        artworkUris = collectArtworkUris(album.songs, fallback = album.albumArtUri),
                        kind = HomeCollectionKind.ALBUM,
                        albumKey = album.key
                    )
                }
            )
        }

        if (localArtists.isNotEmpty()) {
            shelves += HomeShelfSection(
                id = "shelf_device_artists",
                titleRes = deviceArtistsSectionTitleRes,
                actionTarget = HomeShelfAction.SHOW_ALL_ARTISTS,
                cards = localArtists.take(MAX_SHELF_ITEMS).map { artist ->
                    HomeShelfCard(
                        id = "artist_${artist.key}",
                        title = artist.name,
                        subtitle = artistTypeLabel,
                        artworkUris = listOfNotNull(artist.avatarUri),
                        kind = HomeCollectionKind.ARTIST,
                        isCircular = true,
                        artistKey = artist.key
                    )
                }
            )
        }

        return HomeCuratedFeedState(
            quickAccessItems = quickAccessItems,
            shelves = shelves,
            mixesById = mixesById
        )
    }

    private fun buildRecentMusicItems(
        recentPlays: List<RecentPlayRecord>,
        recentVisits: List<RecentCollectionVisit>,
        playlists: List<Playlist>,
        playlistsById: Map<Long, Playlist>,
        likedSongs: List<Song>,
        likedSongsLabel: String,
        localSongsById: Map<Long, Song>,
        localAlbumsByKey: Map<String, Album>,
        mixesById: Map<String, HomeCuratedMix>,
        playlistTypeLabel: String,
        albumTypeLabel: String,
        mixTypeLabel: String
    ): List<HomeQuickAccessItem> {
        data class TimedItem(val timestampMs: Long, val priorityBoost: Int, val item: HomeQuickAccessItem)

        val candidates = ArrayList<TimedItem>()
        val seenKeys = HashSet<String>()

        for (visit in recentVisits.sortedByDescending { it.visitedAtMs }) {
            val resolvedItem = when (visit.kind) {
                HomeCollectionKind.PLAYLIST -> {
                    val pl = visit.playlistId?.let { playlistsById[it] } ?: continue
                    HomeQuickAccessItem(
                        id = "playlist:${pl.id}",
                        title = pl.name,
                        subtitle = "$playlistTypeLabel · ${pl.songCount}",
                        artworkUris = collectArtworkUris(pl.songs),
                        kind = HomeCollectionKind.PLAYLIST,
                        playlistId = pl.id
                    )
                }

                HomeCollectionKind.ALBUM -> {
                    val key = visit.albumKey ?: continue
                    val album = localAlbumsByKey[key] ?: continue
                    HomeQuickAccessItem(
                        id = "album:$key",
                        title = album.name,
                        subtitle = "$albumTypeLabel · ${album.artist}",
                        artworkUris = collectArtworkUris(album.songs, fallback = album.albumArtUri),
                        kind = HomeCollectionKind.ALBUM,
                        albumKey = key
                    )
                }

                HomeCollectionKind.CURATED_MIX -> {
                    val mix = visit.mixId?.let { mixesById[it] } ?: continue
                    HomeQuickAccessItem(
                        id = "mix:${mix.id}",
                        title = mix.title,
                        subtitle = "$mixTypeLabel · ${mix.songs.size} tracks",
                        artworkUris = mix.artworkUris,
                        kind = HomeCollectionKind.CURATED_MIX,
                        mixId = mix.id
                    )
                }

                HomeCollectionKind.FAVORITES -> {
                    if (likedSongs.isEmpty()) continue
                    HomeQuickAccessItem(
                        id = "favorites",
                        title = likedSongsLabel,
                        subtitle = "$playlistTypeLabel · ${likedSongs.size}",
                        artworkUris = collectArtworkUris(likedSongs),
                        kind = HomeCollectionKind.FAVORITES
                    )
                }

                else -> null
            } ?: continue

            if (seenKeys.add(resolvedItem.id)) {
                candidates += TimedItem(visit.visitedAtMs, priorityBoost = 2, item = resolvedItem)
            }
        }

        val playlistsContainingSong = HashMap<Long, MutableList<Playlist>>()
        for (playlist in playlists) {
            if (playlist.songs.isEmpty()) continue
            for (s in playlist.songs) {
                playlistsContainingSong.getOrPut(s.id) { mutableListOf() }.add(playlist)
            }
        }

        for (record in recentPlays) {
            if (record.songId < 0L) continue

            playlistsContainingSong[record.songId]?.forEach { pl ->
                val key = "playlist:${pl.id}"
                if (seenKeys.add(key)) {
                    candidates += TimedItem(
                        timestampMs = record.playedAtMs,
                        priorityBoost = 1,
                        item = HomeQuickAccessItem(
                            id = key,
                            title = pl.name,
                            subtitle = "$playlistTypeLabel · ${pl.songCount}",
                            artworkUris = collectArtworkUris(pl.songs),
                            kind = HomeCollectionKind.PLAYLIST,
                            playlistId = pl.id
                        )
                    )
                }
            }

            val normalizedAlbumKey = record.album.trim().lowercase(Locale.ROOT)
            if (normalizedAlbumKey.isNotEmpty() && normalizedAlbumKey != "unknown album" && normalizedAlbumKey != "single") {
                val matchedAlbum = localAlbumsByKey[normalizedAlbumKey]
                if (matchedAlbum != null && matchedAlbum.songCount >= 2) {
                    val key = "album:${matchedAlbum.key}"
                    if (seenKeys.add(key)) {
                        candidates += TimedItem(
                            timestampMs = record.playedAtMs,
                            priorityBoost = 1,
                            item = HomeQuickAccessItem(
                                id = key,
                                title = matchedAlbum.name,
                                subtitle = "$albumTypeLabel · ${matchedAlbum.artist}",
                                artworkUris = collectArtworkUris(matchedAlbum.songs, fallback = matchedAlbum.albumArtUri),
                                kind = HomeCollectionKind.ALBUM,
                                albumKey = matchedAlbum.key
                            )
                        )
                    }
                }
            }

            val trackKey = "track:${record.songId}"
            if (seenKeys.add(trackKey)) {
                val resolvedSong = localSongsById[record.songId]
                    ?: Song(
                        id = record.songId,
                        title = record.title,
                        artist = record.artist,
                        album = record.album,
                        durationMs = record.durationMs,
                        albumArtUri = record.albumArtUri,
                        contentUri = record.contentUri
                    )
                candidates += TimedItem(
                    timestampMs = record.playedAtMs,
                    priorityBoost = 0,
                    item = HomeQuickAccessItem(
                        id = trackKey,
                        title = resolvedSong.title,
                        subtitle = resolvedSong.artist,
                        artworkUris = listOfNotNull(resolvedSong.albumArtUri),
                        kind = HomeCollectionKind.RECENT_TRACK,
                        song = resolvedSong
                    )
                )
            }
        }

        return candidates
            .sortedWith(compareByDescending<TimedItem> { it.timestampMs }.thenByDescending { it.priorityBoost })
            .map { it.item }
    }

    private fun buildQuickAccessGridItems(
        recentMusicItems: List<HomeQuickAccessItem>,
        playlists: List<Playlist>,
        likedSongs: List<Song>,
        likedSongsLabel: String,
        localMixes: List<HomeCuratedMix>,
        localAlbums: List<Album>,
        playlistTypeLabel: String,
        albumTypeLabel: String,
        mixTypeLabel: String
    ): List<HomeQuickAccessItem> {
        val result = ArrayList<HomeQuickAccessItem>(MAX_QUICK_ACCESS_ITEMS)
        val seenIds = HashSet<String>(MAX_QUICK_ACCESS_ITEMS * 2)

        fun addIfSpace(item: HomeQuickAccessItem) {
            if (result.size < MAX_QUICK_ACCESS_ITEMS && seenIds.add(item.id)) {
                result += item
            }
        }

        val recentCollections = recentMusicItems.filter { it.kind != HomeCollectionKind.RECENT_TRACK }
        val recentTracks = recentMusicItems.filter { it.kind == HomeCollectionKind.RECENT_TRACK }

        recentCollections.forEach(::addIfSpace)

        if (likedSongs.isNotEmpty()) {
            addIfSpace(
                HomeQuickAccessItem(
                    id = "favorites",
                    title = likedSongsLabel,
                    subtitle = "$playlistTypeLabel · ${likedSongs.size}",
                    artworkUris = collectArtworkUris(likedSongs),
                    kind = HomeCollectionKind.FAVORITES
                )
            )
        }

        recentTracks.forEach(::addIfSpace)

        playlists.filter { it.songs.isNotEmpty() }.forEach { pl ->
            addIfSpace(
                HomeQuickAccessItem(
                    id = "playlist:${pl.id}",
                    title = pl.name,
                    subtitle = "$playlistTypeLabel · ${pl.songCount}",
                    artworkUris = collectArtworkUris(pl.songs),
                    kind = HomeCollectionKind.PLAYLIST,
                    playlistId = pl.id
                )
            )
        }

        localMixes.forEach { mix ->
            addIfSpace(
                HomeQuickAccessItem(
                    id = "mix:${mix.id}",
                    title = mix.title,
                    subtitle = "$mixTypeLabel · ${mix.songs.size} tracks",
                    artworkUris = mix.artworkUris,
                    kind = HomeCollectionKind.CURATED_MIX,
                    mixId = mix.id
                )
            )
        }

        localAlbums.forEach { album ->
            addIfSpace(
                HomeQuickAccessItem(
                    id = "album:${album.key}",
                    title = album.name,
                    subtitle = "$albumTypeLabel · ${album.artist}",
                    artworkUris = collectArtworkUris(album.songs, fallback = album.albumArtUri),
                    kind = HomeCollectionKind.ALBUM,
                    albumKey = album.key
                )
            )
        }

        return result
    }

    private fun buildLocalCuratedMixes(
        localSongs: List<Song>,
        mostPlayedSongs: List<MostPlayedSongStat>,
        recentPlays: List<RecentPlayRecord>,
        localSongsById: Map<Long, Song>
    ): List<HomeCuratedMix> {
        if (localSongs.isEmpty()) return emptyList()
        val mixes = ArrayList<HomeCuratedMix>(3)

        val topPlayed = mostPlayedSongs.mapNotNull { localSongsById[it.songId] }.distinctBy { it.id }
        if (topPlayed.size >= 2) {
            mixes += HomeCuratedMix(
                id = "local_on_repeat",
                title = "On Repeat",
                subtitle = buildArtistPreviewSubtitle(topPlayed, fallback = "Your most played device tracks"),
                category = HomeMixCategory.LOCAL_MIX,
                artworkUris = collectArtworkUris(topPlayed),
                songs = topPlayed
            )
        }

        val recentlyAdded = localSongs
            .sortedByDescending { it.dateAddedSeconds }
            .take(25)
        if (recentlyAdded.isNotEmpty()) {
            mixes += HomeCuratedMix(
                id = "local_recently_added",
                title = "Recently Added",
                subtitle = buildArtistPreviewSubtitle(recentlyAdded, fallback = "Newest music on your device"),
                category = HomeMixCategory.LOCAL_MIX,
                artworkUris = collectArtworkUris(recentlyAdded),
                songs = recentlyAdded
            )
        }

        val recentLocalSongs = recentPlays
            .filter { it.songId >= 0L }
            .mapNotNull { localSongsById[it.songId] }
            .distinctBy { it.id }
        val pool = if (recentLocalSongs.size >= 3) recentLocalSongs else localSongs.take(25)
        if (pool.isNotEmpty()) {
            mixes += HomeCuratedMix(
                id = "local_device_mix",
                title = "Device Daily Mix",
                subtitle = buildArtistPreviewSubtitle(pool, fallback = "Offline mix ready anytime"),
                category = HomeMixCategory.LOCAL_MIX,
                artworkUris = collectArtworkUris(pool),
                songs = pool
            )
        }

        return mixes
    }

    private fun buildPersonalPlaylistAndMixCards(
        playlists: List<Playlist>,
        likedSongs: List<Song>,
        likedSongsLabel: String,
        localMixes: List<HomeCuratedMix>,
        playlistTypeLabel: String
    ): List<HomeShelfCard> {
        val cards = ArrayList<HomeShelfCard>()
        if (likedSongs.isNotEmpty()) {
            cards += HomeShelfCard(
                id = "personal_favorites",
                title = likedSongsLabel,
                subtitle = "$playlistTypeLabel · ${likedSongs.size} songs",
                artworkUris = collectArtworkUris(likedSongs),
                kind = HomeCollectionKind.FAVORITES
            )
        }
        playlists.filter { it.songs.isNotEmpty() }.take(MAX_SHELF_ITEMS).forEach { pl ->
            cards += HomeShelfCard(
                id = "personal_playlist_${pl.id}",
                title = pl.name,
                subtitle = "$playlistTypeLabel · ${pl.songCount} songs",
                artworkUris = collectArtworkUris(pl.songs),
                kind = HomeCollectionKind.PLAYLIST,
                playlistId = pl.id
            )
        }
        localMixes.forEach { mix ->
            cards += mix.toShelfCard()
        }
        return cards.take(MAX_SHELF_ITEMS)
    }

    private fun HomeCuratedMix.toShelfCard(): HomeShelfCard = HomeShelfCard(
        id = "mix_$id",
        title = title,
        subtitle = subtitle,
        artworkUris = artworkUris,
        kind = HomeCollectionKind.CURATED_MIX,
        mixId = id
    )

    private fun collectArtworkUris(songs: List<Song>, fallback: String? = null): List<String> {
        val uris = LinkedHashSet<String>(MAX_COLLAGE_COVERS)
        if (!fallback.isNullOrBlank()) {
            uris += fallback
        }
        for (song in songs) {
            val art = song.albumArtUri?.takeIf { it.isNotBlank() } ?: continue
            uris += art
            if (uris.size >= MAX_COLLAGE_COVERS) break
        }
        return uris.toList()
    }

    private fun buildArtistPreviewSubtitle(songs: List<Song>, fallback: String): String {
        val artists = songs.asSequence()
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinct()
            .take(3)
            .toList()
        return if (artists.isNotEmpty()) {
            artists.joinToString(", ")
        } else {
            fallback
        }
    }
}

package com.pulse.player.ui.library

import androidx.compose.runtime.Immutable
import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineTrack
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
    TRENDING,
    REGIONAL,
    MOOD_GENRE,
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
    val mixId: String? = null,
    val isOnline: Boolean = false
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
    val mixId: String? = null,
    val isOnline: Boolean = false
)

@Immutable
data class HomeCuratedMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: HomeMixCategory,
    val artworkUris: List<String>,
    val songs: List<Song>,
    val isOnline: Boolean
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
    val mixId: String? = null,
    val isOnline: Boolean = false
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
 * Pure, deterministic builder transforming Room history, local playlists/albums/artists,
 * and online catalog tracks/discovery mixes into a Spotify-like curated Home feed.
 */
object HomeCuratedFeedBuilder {

    const val DISCOVERY_KEY_HINDI = "hindi_bollywood"
    const val DISCOVERY_KEY_ARIJIT = "arijit_romantic"
    const val DISCOVERY_KEY_REGIONAL = "regional_desi"
    const val DISCOVERY_KEY_CHILL = "chill_lofi"
    const val DISCOVERY_KEY_ENERGY = "energy_electronic"

    private const val MAX_QUICK_ACCESS_ITEMS = 6
    private const val MAX_SHELF_ITEMS = 12
    private const val MAX_COLLAGE_COVERS = 4

    fun build(
        mode: HomeCatalogMode,
        localSongs: List<Song>,
        localAlbums: List<Album>,
        localArtists: List<Artist>,
        playlists: List<Playlist>,
        likedSongIds: Set<Long>,
        recentPlays: List<RecentPlayRecord>,
        mostPlayedSongs: List<MostPlayedSongStat>,
        recentVisits: List<RecentCollectionVisit>,
        onlineTracks: List<OnlineTrack>,
        onlineSongs: List<Song>,
        onlineAlbums: List<Album>,
        onlineArtists: List<Artist>,
        discoveryMixTracks: Map<String, List<Song>>,
        likedSongsLabel: String = "Liked Songs",
        playlistTypeLabel: String = "Playlist",
        albumTypeLabel: String = "Album",
        artistTypeLabel: String = "Artist",
        mixTypeLabel: String = "Mix",
        recentsSectionTitleRes: Int = com.pulse.player.R.string.home_section_recents,
        trendingSectionTitleRes: Int = com.pulse.player.R.string.home_section_trending,
        hindiRegionalSectionTitleRes: Int = com.pulse.player.R.string.home_section_hindi_regional,
        moodGenreSectionTitleRes: Int = com.pulse.player.R.string.home_section_mood_genre,
        popularArtistsSectionTitleRes: Int = com.pulse.player.R.string.home_section_popular_artists,
        yourPlaylistsSectionTitleRes: Int = com.pulse.player.R.string.home_section_your_playlists,
        deviceAlbumsSectionTitleRes: Int = com.pulse.player.R.string.home_section_device_albums,
        deviceArtistsSectionTitleRes: Int = com.pulse.player.R.string.home_section_device_artists
    ): HomeCuratedFeedState {
        val isOnlineMode = mode == HomeCatalogMode.ONLINE_CATALOG
        val localSongsById = localSongs.associateBy { it.id }
        val onlineSongsById = onlineSongs.associateBy { it.id }
        val playlistsById = playlists.associateBy { it.id }
        val localAlbumsByKey = localAlbums.associateBy { it.key }
        val onlineAlbumsByKey = onlineAlbums.associateBy { it.key }
        val likedSongs = localSongs.filter { it.id in likedSongIds }

        val mixesById = LinkedHashMap<String, HomeCuratedMix>()

        // 1. Build curated mixes for the active mode
        val trendingMixes = if (isOnlineMode && onlineSongs.isNotEmpty()) {
            buildOnlineTrendingMixes(onlineTracks, onlineSongs).also { list ->
                list.forEach { mixesById[it.id] = it }
            }
        } else {
            emptyList()
        }

        val regionalMixes = if (isOnlineMode) {
            buildOnlineRegionalMixes(onlineSongs, discoveryMixTracks).also { list ->
                list.forEach { mixesById[it.id] = it }
            }
        } else {
            emptyList()
        }

        val moodGenreMixes = if (isOnlineMode) {
            buildOnlineMoodAndGenreMixes(onlineTracks, onlineSongs, discoveryMixTracks).also { list ->
                list.forEach { mixesById[it.id] = it }
            }
        } else {
            emptyList()
        }

        val localMixes = buildLocalCuratedMixes(
            localSongs = localSongs,
            mostPlayedSongs = mostPlayedSongs,
            recentPlays = recentPlays,
            localSongsById = localSongsById
        ).also { list ->
            list.forEach { mixesById[it.id] = it }
        }

        // 2. Build unified Recent Music candidates (prioritizing recently opened/played collections + recent tracks)
        val recentMusicItems = buildRecentMusicItems(
            isOnlineMode = isOnlineMode,
            recentPlays = recentPlays,
            recentVisits = recentVisits,
            playlists = playlists,
            playlistsById = playlistsById,
            likedSongs = likedSongs,
            likedSongsLabel = likedSongsLabel,
            localSongsById = localSongsById,
            onlineSongsById = onlineSongsById,
            localAlbumsByKey = localAlbumsByKey,
            onlineAlbumsByKey = onlineAlbumsByKey,
            mixesById = mixesById,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            mixTypeLabel = mixTypeLabel
        )

        // 3. Top Quick-Access Area (2-column grid of Recent Music, falling back gracefully on cold install)
        val quickAccessItems = buildQuickAccessGridItems(
            isOnlineMode = isOnlineMode,
            recentMusicItems = recentMusicItems,
            playlists = playlists,
            likedSongs = likedSongs,
            likedSongsLabel = likedSongsLabel,
            trendingMixes = trendingMixes,
            regionalMixes = regionalMixes,
            localMixes = localMixes,
            localAlbums = localAlbums,
            playlistTypeLabel = playlistTypeLabel,
            albumTypeLabel = albumTypeLabel,
            mixTypeLabel = mixTypeLabel
        )

        // 4. Structured Horizontal Shelves
        val shelves = ArrayList<HomeShelfSection>(8)

        // Shelf A: Recents (with Show all -> RecentsScreen)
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
                mixId = item.mixId,
                isOnline = item.isOnline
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

        if (isOnlineMode) {
            // Shelf B: Popular & Trending (Online playlists & mixes)
            if (trendingMixes.isNotEmpty()) {
                shelves += HomeShelfSection(
                    id = "shelf_trending",
                    titleRes = trendingSectionTitleRes,
                    actionTarget = HomeShelfAction.SHOW_ALL_SONGS,
                    cards = trendingMixes.map { it.toShelfCard() }
                )
            }

            // Shelf C: Hindi & Regional Discovery
            if (regionalMixes.isNotEmpty()) {
                shelves += HomeShelfSection(
                    id = "shelf_hindi_regional",
                    titleRes = hindiRegionalSectionTitleRes,
                    actionTarget = null,
                    cards = regionalMixes.map { it.toShelfCard() }
                )
            }

            // Shelf D: Mood & Genre Mixes
            if (moodGenreMixes.isNotEmpty()) {
                shelves += HomeShelfSection(
                    id = "shelf_mood_genre",
                    titleRes = moodGenreSectionTitleRes,
                    actionTarget = null,
                    cards = moodGenreMixes.take(MAX_SHELF_ITEMS).map { it.toShelfCard() }
                )
            }

            // Shelf E: Popular Online Artists (circular cards)
            if (onlineArtists.isNotEmpty()) {
                shelves += HomeShelfSection(
                    id = "shelf_online_artists",
                    titleRes = popularArtistsSectionTitleRes,
                    actionTarget = HomeShelfAction.SHOW_ALL_ARTISTS,
                    cards = onlineArtists.take(MAX_SHELF_ITEMS).map { artist ->
                        HomeShelfCard(
                            id = "artist_${artist.key}",
                            title = artist.name,
                            subtitle = artistTypeLabel,
                            artworkUris = listOfNotNull(artist.avatarUri),
                            kind = HomeCollectionKind.ARTIST,
                            isCircular = true,
                            artistKey = artist.key,
                            isOnline = true
                        )
                    }
                )
            }

            // Shelf F: User's Personal Playlists & Local Mixes (seamlessly integrated)
            val personalCards = buildPersonalPlaylistAndMixCards(
                playlists = playlists,
                likedSongs = likedSongs,
                likedSongsLabel = likedSongsLabel,
                localMixes = localMixes,
                playlistTypeLabel = playlistTypeLabel
            )
            if (personalCards.isNotEmpty()) {
                shelves += HomeShelfSection(
                    id = "shelf_your_playlists",
                    titleRes = yourPlaylistsSectionTitleRes,
                    actionTarget = null,
                    cards = personalCards
                )
            }
        } else {
            // Device / Offline Mode Shelves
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
                            albumKey = album.key,
                            isOnline = false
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
                            artistKey = artist.key,
                            isOnline = false
                        )
                    }
                )
            }
        }

        return HomeCuratedFeedState(
            quickAccessItems = quickAccessItems,
            shelves = shelves,
            mixesById = mixesById
        )
    }

    private fun buildRecentMusicItems(
        isOnlineMode: Boolean,
        recentPlays: List<RecentPlayRecord>,
        recentVisits: List<RecentCollectionVisit>,
        playlists: List<Playlist>,
        playlistsById: Map<Long, Playlist>,
        likedSongs: List<Song>,
        likedSongsLabel: String,
        localSongsById: Map<Long, Song>,
        onlineSongsById: Map<Long, Song>,
        localAlbumsByKey: Map<String, Album>,
        onlineAlbumsByKey: Map<String, Album>,
        mixesById: Map<String, HomeCuratedMix>,
        playlistTypeLabel: String,
        albumTypeLabel: String,
        mixTypeLabel: String
    ): List<HomeQuickAccessItem> {
        data class TimedItem(val timestampMs: Long, val priorityBoost: Int, val item: HomeQuickAccessItem)

        val candidates = ArrayList<TimedItem>()
        val seenKeys = HashSet<String>()

        // A. Explicitly visited/opened playlists, albums, mixes, artists
        for (visit in recentVisits.sortedByDescending { it.visitedAtMs }) {
            if (!isOnlineMode && visit.isOnline) continue
            val resolvedItem = when (visit.kind) {
                HomeCollectionKind.PLAYLIST -> {
                    val pl = visit.playlistId?.let { playlistsById[it] } ?: continue
                    HomeQuickAccessItem(
                        id = "playlist:${pl.id}",
                        title = pl.name,
                        subtitle = "$playlistTypeLabel · ${pl.songCount}",
                        artworkUris = collectArtworkUris(pl.songs),
                        kind = HomeCollectionKind.PLAYLIST,
                        playlistId = pl.id,
                        isOnline = false
                    )
                }

                HomeCollectionKind.ALBUM -> {
                    val key = visit.albumKey ?: continue
                    val album = (if (isOnlineMode) onlineAlbumsByKey[key] else null) ?: localAlbumsByKey[key] ?: continue
                    HomeQuickAccessItem(
                        id = "album:$key",
                        title = album.name,
                        subtitle = "$albumTypeLabel · ${album.artist}",
                        artworkUris = collectArtworkUris(album.songs, fallback = album.albumArtUri),
                        kind = HomeCollectionKind.ALBUM,
                        albumKey = key,
                        isOnline = album.songs.any { it.isOnlineTrack }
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
                        mixId = mix.id,
                        isOnline = mix.isOnline
                    )
                }

                HomeCollectionKind.FAVORITES -> {
                    if (likedSongs.isEmpty()) continue
                    HomeQuickAccessItem(
                        id = "favorites",
                        title = likedSongsLabel,
                        subtitle = "$playlistTypeLabel · ${likedSongs.size}",
                        artworkUris = collectArtworkUris(likedSongs),
                        kind = HomeCollectionKind.FAVORITES,
                        isOnline = false
                    )
                }

                else -> null
            } ?: continue

            if (seenKeys.add(resolvedItem.id)) {
                candidates += TimedItem(visit.visitedAtMs, priorityBoost = 2, item = resolvedItem)
            }
        }

        // B. Infer recently played Playlists, Albums, and Recent Tracks from Room playback_history
        val eligibleRecents = recentPlays.filter { record ->
            isOnlineMode || record.songId >= 0L
        }

        // Map songId -> playlists containing it
        val playlistsContainingSong = HashMap<Long, MutableList<Playlist>>()
        for (playlist in playlists) {
            if (playlist.songs.isEmpty()) continue
            for (s in playlist.songs) {
                playlistsContainingSong.getOrPut(s.id) { mutableListOf() }.add(playlist)
            }
        }

        for (record in eligibleRecents) {
            // 1. Playlists containing recently played songs get promoted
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
                            playlistId = pl.id,
                            isOnline = false
                        )
                    )
                }
            }

            // 2. Albums matching recently played songs (if album has >= 2 songs so it's a real collection)
            val normalizedAlbumKey = record.album.trim().lowercase(Locale.ROOT)
            if (normalizedAlbumKey.isNotEmpty() && normalizedAlbumKey != "unknown album" && normalizedAlbumKey != "single") {
                val matchedAlbum = (if (isOnlineMode) onlineAlbumsByKey[normalizedAlbumKey] else null)
                    ?: localAlbumsByKey[normalizedAlbumKey]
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
                                albumKey = matchedAlbum.key,
                                isOnline = matchedAlbum.songs.any { it.isOnlineTrack }
                            )
                        )
                    }
                }
            }

            // 3. Recent track itself (always playable immediately)
            val trackKey = "track:${record.songId}"
            if (seenKeys.add(trackKey)) {
                val resolvedSong = localSongsById[record.songId]
                    ?: onlineSongsById[record.songId]
                    ?: Song(
                        id = record.songId,
                        title = record.title,
                        artist = record.artist,
                        album = record.album,
                        durationMs = record.durationMs,
                        albumArtUri = record.albumArtUri,
                        contentUri = record.contentUri
                    )
                if (isOnlineMode || !resolvedSong.isOnlineTrack) {
                    candidates += TimedItem(
                        timestampMs = record.playedAtMs,
                        priorityBoost = 0,
                        item = HomeQuickAccessItem(
                            id = trackKey,
                            title = resolvedSong.title,
                            subtitle = resolvedSong.artist,
                            artworkUris = listOfNotNull(resolvedSong.albumArtUri),
                            kind = HomeCollectionKind.RECENT_TRACK,
                            song = resolvedSong,
                            isOnline = resolvedSong.isOnlineTrack
                        )
                    )
                }
            }
        }

        return candidates
            .sortedWith(compareByDescending<TimedItem> { it.timestampMs }.thenByDescending { it.priorityBoost })
            .map { it.item }
    }

    private fun buildQuickAccessGridItems(
        isOnlineMode: Boolean,
        recentMusicItems: List<HomeQuickAccessItem>,
        playlists: List<Playlist>,
        likedSongs: List<Song>,
        likedSongsLabel: String,
        trendingMixes: List<HomeCuratedMix>,
        regionalMixes: List<HomeCuratedMix>,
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

        // 1. Prioritize Recent Music collections (playlists, albums, mixes) first, then recent tracks
        val recentCollections = recentMusicItems.filter { it.kind != HomeCollectionKind.RECENT_TRACK }
        val recentTracks = recentMusicItems.filter { it.kind == HomeCollectionKind.RECENT_TRACK }

        recentCollections.forEach(::addIfSpace)

        // Pin Liked Songs if user has favorites and space remains
        if (likedSongs.isNotEmpty()) {
            addIfSpace(
                HomeQuickAccessItem(
                    id = "favorites",
                    title = likedSongsLabel,
                    subtitle = "$playlistTypeLabel · ${likedSongs.size}",
                    artworkUris = collectArtworkUris(likedSongs),
                    kind = HomeCollectionKind.FAVORITES,
                    isOnline = false
                )
            )
        }

        // Add recent tracks from Room history
        recentTracks.forEach(::addIfSpace)

        // 2. Graceful fill when history is sparse so Home's top grid always feels curated (collections, not random loose songs)
        playlists.filter { it.songs.isNotEmpty() }.forEach { pl ->
            addIfSpace(
                HomeQuickAccessItem(
                    id = "playlist:${pl.id}",
                    title = pl.name,
                    subtitle = "$playlistTypeLabel · ${pl.songCount}",
                    artworkUris = collectArtworkUris(pl.songs),
                    kind = HomeCollectionKind.PLAYLIST,
                    playlistId = pl.id,
                    isOnline = false
                )
            )
        }

        if (isOnlineMode) {
            trendingMixes.forEach { mix ->
                addIfSpace(
                    HomeQuickAccessItem(
                        id = "mix:${mix.id}",
                        title = mix.title,
                        subtitle = "$mixTypeLabel · ${mix.songs.size} tracks",
                        artworkUris = mix.artworkUris,
                        kind = HomeCollectionKind.CURATED_MIX,
                        mixId = mix.id,
                        isOnline = true
                    )
                )
            }
            regionalMixes.forEach { mix ->
                addIfSpace(
                    HomeQuickAccessItem(
                        id = "mix:${mix.id}",
                        title = mix.title,
                        subtitle = "$mixTypeLabel · ${mix.songs.size} tracks",
                        artworkUris = mix.artworkUris,
                        kind = HomeCollectionKind.CURATED_MIX,
                        mixId = mix.id,
                        isOnline = true
                    )
                )
            }
        } else {
            localMixes.forEach { mix ->
                addIfSpace(
                    HomeQuickAccessItem(
                        id = "mix:${mix.id}",
                        title = mix.title,
                        subtitle = "$mixTypeLabel · ${mix.songs.size} tracks",
                        artworkUris = mix.artworkUris,
                        kind = HomeCollectionKind.CURATED_MIX,
                        mixId = mix.id,
                        isOnline = false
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
                        albumKey = album.key,
                        isOnline = false
                    )
                )
            }
        }

        return result
    }

    private fun buildOnlineTrendingMixes(
        onlineTracks: List<OnlineTrack>,
        onlineSongs: List<Song>
    ): List<HomeCuratedMix> {
        if (onlineSongs.isEmpty()) return emptyList()
        val mixes = ArrayList<HomeCuratedMix>(5)

        val trendingTop = onlineSongs.take(20)
        mixes += HomeCuratedMix(
            id = "online_trending_now",
            title = "Trending Now",
            subtitle = buildArtistPreviewSubtitle(trendingTop, fallback = "Top streaming tracks right now"),
            category = HomeMixCategory.TRENDING,
            artworkUris = collectArtworkUris(trendingTop),
            songs = trendingTop,
            isOnline = true
        )

        val songsById = onlineSongs.associateBy { it.id }
        val jioSaavnSongs = onlineTracks
            .filter { it.source == OnlineAudioSource.JIOSAAVN }
            .mapNotNull { songsById[OnlineTrackMapper.stableOnlineSongId(it.id)] }
            .distinctBy { it.id }
        if (jioSaavnSongs.size >= 3) {
            mixes += HomeCuratedMix(
                id = "online_jiosaavn_trending_hindi",
                title = "Trending Hindi",
                subtitle = buildArtistPreviewSubtitle(jioSaavnSongs, fallback = "Top Hindi & Bollywood picks on JioSaavn"),
                category = HomeMixCategory.TRENDING,
                artworkUris = collectArtworkUris(jioSaavnSongs),
                songs = jioSaavnSongs,
                isOnline = true
            )
        }

        val jamendoSongs = onlineTracks
            .filter { it.source == OnlineAudioSource.JAMENDO }
            .mapNotNull { songsById[OnlineTrackMapper.stableOnlineSongId(it.id)] }
            .distinctBy { it.id }
        if (jamendoSongs.size >= 3) {
            mixes += HomeCuratedMix(
                id = "online_jamendo_discover",
                title = "Jamendo Spotlight",
                subtitle = buildArtistPreviewSubtitle(jamendoSongs, fallback = "Popular indie & Creative Commons picks"),
                category = HomeMixCategory.TRENDING,
                artworkUris = collectArtworkUris(jamendoSongs),
                songs = jamendoSongs,
                isOnline = true
            )
        }

        if (onlineSongs.size >= 10) {
            val freshCut = onlineSongs.drop(onlineSongs.size / 2).take(20)
            mixes += HomeCuratedMix(
                id = "online_fresh_finds",
                title = "Fresh Finds Radio",
                subtitle = buildArtistPreviewSubtitle(freshCut, fallback = "Hand-picked streaming discoveries"),
                category = HomeMixCategory.TRENDING,
                artworkUris = collectArtworkUris(freshCut),
                songs = freshCut,
                isOnline = true
            )
        }

        return mixes
    }

    private fun buildOnlineRegionalMixes(
        onlineSongs: List<Song>,
        discoveryMixTracks: Map<String, List<Song>>
    ): List<HomeCuratedMix> {
        val mixes = ArrayList<HomeCuratedMix>(4)

        val hindiTracks = discoveryMixTracks[DISCOVERY_KEY_HINDI].orEmpty()
            .ifEmpty { filterSongsByKeywords(onlineSongs, HINDI_KEYWORDS) }
        if (hindiTracks.isNotEmpty()) {
            mixes += HomeCuratedMix(
                id = "online_hindi_hits",
                title = "Bollywood Hits",
                subtitle = buildArtistPreviewSubtitle(hindiTracks, fallback = "Trending Hindi & Bollywood chartbusters"),
                category = HomeMixCategory.REGIONAL,
                artworkUris = collectArtworkUris(hindiTracks),
                songs = hindiTracks,
                isOnline = true
            )
        }

        val arijitRomanticTracks = discoveryMixTracks[DISCOVERY_KEY_ARIJIT].orEmpty()
            .ifEmpty { filterSongsByKeywords(onlineSongs, ROMANTIC_HINDI_KEYWORDS) }
        if (arijitRomanticTracks.isNotEmpty()) {
            mixes += HomeCuratedMix(
                id = "online_arijit_romantic",
                title = "Arijit Singh & Romantic Mix",
                subtitle = buildArtistPreviewSubtitle(arijitRomanticTracks, fallback = "Soulful Hindi love songs & ballads"),
                category = HomeMixCategory.REGIONAL,
                artworkUris = collectArtworkUris(arijitRomanticTracks),
                songs = arijitRomanticTracks,
                isOnline = true
            )
        }

        val regionalTracks = discoveryMixTracks[DISCOVERY_KEY_REGIONAL].orEmpty()
            .ifEmpty { filterSongsByKeywords(onlineSongs, REGIONAL_KEYWORDS) }
        if (regionalTracks.isNotEmpty()) {
            mixes += HomeCuratedMix(
                id = "online_regional_desi",
                title = "Desi & Punjabi Vibes",
                subtitle = buildArtistPreviewSubtitle(regionalTracks, fallback = "Punjabi, Desi & regional rhythms"),
                category = HomeMixCategory.REGIONAL,
                artworkUris = collectArtworkUris(regionalTracks),
                songs = regionalTracks,
                isOnline = true
            )
        }

        val combinedRegional = (hindiTracks + arijitRomanticTracks + regionalTracks).distinctBy { it.id }
        if (combinedRegional.size >= 4) {
            mixes += HomeCuratedMix(
                id = "online_south_asia_radio",
                title = "Hindi & Desi Radio",
                subtitle = buildArtistPreviewSubtitle(combinedRegional, fallback = "Non-stop Hindi & regional mix"),
                category = HomeMixCategory.REGIONAL,
                artworkUris = collectArtworkUris(combinedRegional),
                songs = combinedRegional,
                isOnline = true
            )
        }

        return mixes
    }

    private fun buildOnlineMoodAndGenreMixes(
        onlineTracks: List<OnlineTrack>,
        onlineSongs: List<Song>,
        discoveryMixTracks: Map<String, List<Song>>
    ): List<HomeCuratedMix> {
        val mixes = ArrayList<HomeCuratedMix>(8)
        val usedIds = HashSet<String>()

        val chillTracks = discoveryMixTracks[DISCOVERY_KEY_CHILL].orEmpty()
            .ifEmpty { filterSongsByKeywords(onlineSongs, CHILL_KEYWORDS) }
        if (chillTracks.isNotEmpty()) {
            val id = "online_chill_lofi"
            if (usedIds.add(id)) {
                mixes += HomeCuratedMix(
                    id = id,
                    title = "Chill & Lo-Fi Focus",
                    subtitle = buildArtistPreviewSubtitle(chillTracks, fallback = "Relaxed beats for focus & late nights"),
                    category = HomeMixCategory.MOOD_GENRE,
                    artworkUris = collectArtworkUris(chillTracks),
                    songs = chillTracks,
                    isOnline = true
                )
            }
        }

        val energyTracks = discoveryMixTracks[DISCOVERY_KEY_ENERGY].orEmpty()
            .ifEmpty { filterSongsByKeywords(onlineSongs, ENERGY_KEYWORDS) }
        if (energyTracks.isNotEmpty()) {
            val id = "online_high_energy"
            if (usedIds.add(id)) {
                mixes += HomeCuratedMix(
                    id = id,
                    title = "High Energy Mix",
                    subtitle = buildArtistPreviewSubtitle(energyTracks, fallback = "Upbeat electronic & workout rhythms"),
                    category = HomeMixCategory.MOOD_GENRE,
                    artworkUris = collectArtworkUris(energyTracks),
                    songs = energyTracks,
                    isOnline = true
                )
            }
        }

        // Dynamic genre mixes derived from JioSaavn/Jamendo album/genre tags
        val songsById = onlineSongs.associateBy { it.id }
        val byGenre = LinkedHashMap<String, MutableList<Song>>()
        for (track in onlineTracks) {
            val rawGenre = track.album?.trim().orEmpty()
            if (rawGenre.length < 3 || rawGenre.equals("Single", ignoreCase = true) ||
                rawGenre.equals(track.source.displayName, ignoreCase = true)
            ) {
                continue
            }
            val song = songsById[OnlineTrackMapper.stableOnlineSongId(track.id)] ?: continue
            byGenre.getOrPut(rawGenre) { mutableListOf() }.add(song)
        }

        byGenre.entries
            .filter { it.value.size >= 2 }
            .sortedByDescending { it.value.size }
            .take(4)
            .forEach { (genre, songs) ->
                val slug = genre.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
                val id = "online_genre_$slug"
                if (usedIds.add(id)) {
                    mixes += HomeCuratedMix(
                        id = id,
                        title = "$genre Mix",
                        subtitle = buildArtistPreviewSubtitle(songs, fallback = "Curated $genre tracks"),
                        category = HomeMixCategory.MOOD_GENRE,
                        artworkUris = collectArtworkUris(songs),
                        songs = songs.distinctBy { it.id },
                        isOnline = true
                    )
                }
            }

        // Daily Mixes partitioned from remaining online songs so the shelf is always rich
        if (onlineSongs.size >= 6) {
            val daily1 = onlineSongs.filterIndexed { idx, _ -> idx % 2 == 0 }.take(15)
            val daily2 = onlineSongs.filterIndexed { idx, _ -> idx % 2 == 1 }.take(15)
            if (daily1.isNotEmpty() && usedIds.add("online_daily_mix_1")) {
                mixes += HomeCuratedMix(
                    id = "online_daily_mix_1",
                    title = "Daily Mix 1",
                    subtitle = buildArtistPreviewSubtitle(daily1, fallback = "Personalized mix from online catalog"),
                    category = HomeMixCategory.MOOD_GENRE,
                    artworkUris = collectArtworkUris(daily1),
                    songs = daily1,
                    isOnline = true
                )
            }
            if (daily2.size >= 3 && usedIds.add("online_daily_mix_2")) {
                mixes += HomeCuratedMix(
                    id = "online_daily_mix_2",
                    title = "Daily Mix 2",
                    subtitle = buildArtistPreviewSubtitle(daily2, fallback = "More artists & vibes to explore"),
                    category = HomeMixCategory.MOOD_GENRE,
                    artworkUris = collectArtworkUris(daily2),
                    songs = daily2,
                    isOnline = true
                )
            }
        }

        return mixes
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
                songs = topPlayed,
                isOnline = false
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
                songs = recentlyAdded,
                isOnline = false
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
                songs = pool,
                isOnline = false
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
                kind = HomeCollectionKind.FAVORITES,
                isOnline = false
            )
        }
        playlists.filter { it.songs.isNotEmpty() }.take(MAX_SHELF_ITEMS).forEach { pl ->
            cards += HomeShelfCard(
                id = "personal_playlist_${pl.id}",
                title = pl.name,
                subtitle = "$playlistTypeLabel · ${pl.songCount} songs",
                artworkUris = collectArtworkUris(pl.songs),
                kind = HomeCollectionKind.PLAYLIST,
                playlistId = pl.id,
                isOnline = false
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
        mixId = id,
        isOnline = isOnline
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

    private fun filterSongsByKeywords(songs: List<Song>, keywords: List<String>): List<Song> {
        return songs.filter { song ->
            val haystack = "${song.title} ${song.artist} ${song.album}".lowercase(Locale.ROOT)
            keywords.any { kw -> haystack.contains(kw) }
        }
    }

    private val HINDI_KEYWORDS = listOf("hindi", "bollywood", "arijit", "ishq", "dil", "pyaar", "tera", "mera", "yaad", "sufi")
    private val ROMANTIC_HINDI_KEYWORDS = listOf("arijit", "romantic", "love", "ishq", "tum hi", "kesariya", "channa", "raabta", "shreya", "atif")
    private val REGIONAL_KEYWORDS = listOf("punjabi", "desi", "bhangra", "tamil", "telugu", "marathi", "indie india")
    private val CHILL_KEYWORDS = listOf("lofi", "lo-fi", "chill", "ambient", "acoustic", "sleep", "study", "calm", "jazz")
    private val ENERGY_KEYWORDS = listOf("electronic", "edm", "house", "techno", "bass", "dance", "trap", "hip-hop", "workout", "remix", "party")
}

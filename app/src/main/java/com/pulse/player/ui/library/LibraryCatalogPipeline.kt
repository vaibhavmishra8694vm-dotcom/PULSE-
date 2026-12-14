package com.pulse.player.ui.library

import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import java.util.Locale

data class LibraryCatalogSnapshot(
    val allSongs: List<Song>,
    val likedSongIds: Set<Long>,
    val likedCount: Int,
    val allAlbums: List<Album>,
    val allArtists: List<Artist>
)

data class FilteredLibrarySnapshot(
    val catalog: LibraryCatalogSnapshot,
    val songs: List<Song>,
    val searchSongs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val showFavoritesOnly: Boolean,
    val debouncedQuery: String,
    val sortOption: SortOption,
    val alphabetIndexMap: Map<Char, Int>
)

/**
 * Pure, stateful off-main-thread pipeline for sorting, filtering, album/artist grouping,
 * and alphabet fast-scroller indexing. Caches derived collections so unrelated state updates
 * (e.g., toggling a like or opening search) do not redo expensive O(N log N) work on 10,000+ songs.
 */
class LibraryCatalogPipeline {

    private var cachedSongsRef: List<Song>? = null
    private var cachedAllAlbums: List<Album> = emptyList()
    private var cachedAllArtists: List<Artist> = emptyList()
    private var cachedSortedByOption: MutableMap<SortOption, List<Song>> = mutableMapOf()
    private var cachedAlphabetByOption: MutableMap<SortOption, Map<Char, Int>> = mutableMapOf()

    private data class FilterCacheKey(
        val allSongs: List<Song>,
        val likedIdsWhenFavoritesOnly: Set<Long>?,
        val sortOption: SortOption,
        val trimmedQuery: String,
        val showFavoritesOnly: Boolean
    )

    private var lastFilterKey: FilterCacheKey? = null
    private var lastFilteredSnapshot: FilteredLibrarySnapshot? = null

    var catalogRebuildCount: Int = 0
        private set

    var filterRecomputeCount: Int = 0
        private set

    fun computeCatalog(
        allSongs: List<Song>,
        likedSongIds: Set<Long>
    ): LibraryCatalogSnapshot {
        val songsChanged = cachedSongsRef !== allSongs && cachedSongsRef != allSongs
        if (songsChanged) {
            cachedSongsRef = allSongs
            cachedAllAlbums = buildAlbums(allSongs)
            cachedAllArtists = buildArtists(allSongs)
            cachedSortedByOption.clear()
            cachedAlphabetByOption.clear()
            catalogRebuildCount++
        }
        val likedCount = if (likedSongIds.isEmpty() || allSongs.isEmpty()) {
            0
        } else {
            allSongs.count { it.id in likedSongIds }
        }
        return LibraryCatalogSnapshot(
            allSongs = allSongs,
            likedSongIds = likedSongIds,
            likedCount = likedCount,
            allAlbums = cachedAllAlbums,
            allArtists = cachedAllArtists
        )
    }

    fun computeFiltered(
        catalog: LibraryCatalogSnapshot,
        sortOption: SortOption,
        rawQuery: String,
        showFavoritesOnly: Boolean
    ): FilteredLibrarySnapshot {
        val trimmedQuery = rawQuery.trim()
        val key = FilterCacheKey(
            allSongs = catalog.allSongs,
            likedIdsWhenFavoritesOnly = if (showFavoritesOnly) catalog.likedSongIds else null,
            sortOption = sortOption,
            trimmedQuery = trimmedQuery,
            showFavoritesOnly = showFavoritesOnly
        )
        val cached = lastFilteredSnapshot
        if (cached != null && lastFilterKey == key) {
            return cached.copy(catalog = catalog)
        }

        filterRecomputeCount++
        val cachedSongs = catalog.allSongs
        val likedIds = catalog.likedSongIds

        val sortedSongs: List<Song>
        val alphabetIndexMap: Map<Char, Int>
        if (!showFavoritesOnly && trimmedQuery.isEmpty()) {
            sortedSongs = cachedSortedByOption.getOrPut(sortOption) {
                sortSongs(cachedSongs, sortOption)
            }
            alphabetIndexMap = if (sortOption.isTitleSort) {
                cachedAlphabetByOption.getOrPut(sortOption) {
                    buildSongAlphabetIndex(sortedSongs)
                }
            } else {
                emptyMap()
            }
        } else {
            val scopedSongs = if (showFavoritesOnly) {
                cachedSongs.filter { it.id in likedIds }
            } else {
                cachedSongs
            }
            val filteredSongs = if (trimmedQuery.isEmpty()) {
                scopedSongs
            } else {
                filterSongsByQuery(scopedSongs, trimmedQuery)
            }
            sortedSongs = sortSongs(filteredSongs, sortOption)
            alphabetIndexMap = if (sortOption.isTitleSort) {
                buildSongAlphabetIndex(sortedSongs)
            } else {
                emptyMap()
            }
        }

        val searchMatchedSongs = if (trimmedQuery.isEmpty()) {
            emptyList()
        } else if (!showFavoritesOnly) {
            sortedSongs
        } else {
            sortSongs(filterSongsByQuery(cachedSongs, trimmedQuery), sortOption)
        }

        val filteredAlbums = if (trimmedQuery.isEmpty()) {
            catalog.allAlbums
        } else {
            catalog.allAlbums.filter { album ->
                album.name.contains(trimmedQuery, ignoreCase = true) ||
                    album.artist.contains(trimmedQuery, ignoreCase = true) ||
                    album.songs.any { it.title.contains(trimmedQuery, ignoreCase = true) }
            }
        }

        val filteredArtists = if (trimmedQuery.isEmpty()) {
            catalog.allArtists
        } else {
            catalog.allArtists.filter { artist ->
                artist.name.contains(trimmedQuery, ignoreCase = true) ||
                    artist.songs.any {
                        it.title.contains(trimmedQuery, ignoreCase = true) ||
                            it.album.contains(trimmedQuery, ignoreCase = true)
                    }
            }
        }

        return FilteredLibrarySnapshot(
            catalog = catalog,
            songs = sortedSongs,
            searchSongs = searchMatchedSongs,
            albums = filteredAlbums,
            artists = filteredArtists,
            showFavoritesOnly = showFavoritesOnly,
            debouncedQuery = trimmedQuery,
            sortOption = sortOption,
            alphabetIndexMap = alphabetIndexMap
        ).also {
            lastFilterKey = key
            lastFilteredSnapshot = it
        }
    }

    companion object {
        private class SortKeyedSong(
            val song: Song,
            val titleKey: String,
            val artistKey: String = "",
            val albumKey: String = ""
        )

        fun filterSongsByQuery(songs: List<Song>, trimmedQuery: String): List<Song> {
            if (trimmedQuery.isEmpty()) return songs
            return songs.filter { song ->
                song.title.contains(trimmedQuery, ignoreCase = true) ||
                    song.artist.contains(trimmedQuery, ignoreCase = true) ||
                    song.album.contains(trimmedQuery, ignoreCase = true)
            }
        }

        /**
         * Sorts songs using Schwartzian transform (precomputed lowercase keys once per item)
         * to avoid O(N log N) string allocations when sorting 10,000+ songs.
         */
        fun sortSongs(songs: List<Song>, option: SortOption): List<Song> {
            if (songs.size <= 1) return songs
            return when (option) {
                SortOption.TITLE_ASC -> songs
                    .map { SortKeyedSong(it, it.title.lowercase(Locale.ROOT)) }
                    .sortedBy { it.titleKey }
                    .map { it.song }

                SortOption.TITLE_DESC -> songs
                    .map { SortKeyedSong(it, it.title.lowercase(Locale.ROOT)) }
                    .sortedByDescending { it.titleKey }
                    .map { it.song }

                SortOption.ARTIST -> songs
                    .map {
                        SortKeyedSong(
                            song = it,
                            titleKey = it.title.lowercase(Locale.ROOT),
                            artistKey = it.artist.lowercase(Locale.ROOT),
                            albumKey = it.album.lowercase(Locale.ROOT)
                        )
                    }
                    .sortedWith(
                        compareBy<SortKeyedSong> { it.artistKey }
                            .thenBy { it.albumKey }
                            .thenBy { it.titleKey }
                    )
                    .map { it.song }

                SortOption.ALBUM -> songs
                    .map {
                        SortKeyedSong(
                            song = it,
                            titleKey = it.title.lowercase(Locale.ROOT),
                            albumKey = it.album.lowercase(Locale.ROOT)
                        )
                    }
                    .sortedWith(
                        compareBy<SortKeyedSong> { it.albumKey }
                            .thenBy { it.titleKey }
                    )
                    .map { it.song }

                SortOption.DATE_ADDED -> songs
                    .map { SortKeyedSong(it, it.title.lowercase(Locale.ROOT)) }
                    .sortedWith(
                        compareByDescending<SortKeyedSong> { it.song.dateAddedSeconds }
                            .thenBy { it.titleKey }
                    )
                    .map { it.song }

                SortOption.DURATION -> songs
                    .map { SortKeyedSong(it, it.title.lowercase(Locale.ROOT)) }
                    .sortedWith(
                        compareByDescending<SortKeyedSong> { it.song.durationMs }
                            .thenBy { it.titleKey }
                    )
                    .map { it.song }
            }
        }

        fun buildAlbums(songs: List<Song>): List<Album> {
            if (songs.isEmpty()) return emptyList()
            val grouped = LinkedHashMap<String, MutableList<Song>>()
            for (song in songs) {
                val key = song.album.trim().ifBlank { "Unknown Album" }.lowercase(Locale.ROOT)
                grouped.getOrPut(key) { ArrayList() }.add(song)
            }
            return grouped.map { (normalizedKey, groupSongs) ->
                val sortedSongs = sortSongs(groupSongs, SortOption.TITLE_ASC)
                val displayName = sortedSongs.first().album.trim().ifBlank { "Unknown Album" }
                val firstArtist = sortedSongs.first().artist
                val singleArtist = sortedSongs.all { it.artist == firstArtist }
                val albumArtist = if (singleArtist) firstArtist else "Various Artists"
                val coverArt = sortedSongs.firstNotNullOfOrNull { it.albumArtUri }
                Album(
                    key = normalizedKey,
                    name = displayName,
                    artist = albumArtist,
                    albumArtUri = coverArt,
                    songs = sortedSongs
                )
            }.sortedBy { it.name.lowercase(Locale.ROOT) }
        }

        fun buildArtists(songs: List<Song>): List<Artist> {
            if (songs.isEmpty()) return emptyList()
            val grouped = LinkedHashMap<String, MutableList<Song>>()
            for (song in songs) {
                val key = song.artist.trim().ifBlank { "Unknown Artist" }.lowercase(Locale.ROOT)
                grouped.getOrPut(key) { ArrayList() }.add(song)
            }
            return grouped.map { (normalizedKey, groupSongs) ->
                val sortedSongs = sortSongs(groupSongs, SortOption.ALBUM)
                val displayName = sortedSongs.first().artist.trim().ifBlank { "Unknown Artist" }
                val avatarArt = sortedSongs.firstNotNullOfOrNull { it.albumArtUri }
                val albumKeys = HashSet<String>()
                for (song in sortedSongs) {
                    albumKeys.add(song.album.trim().ifBlank { "Unknown Album" }.lowercase(Locale.ROOT))
                }
                Artist(
                    key = normalizedKey,
                    name = displayName,
                    avatarUri = avatarArt,
                    albumCount = albumKeys.size,
                    songs = sortedSongs
                )
            }.sortedBy { it.name.lowercase(Locale.ROOT) }
        }

        fun buildSongAlphabetIndex(songs: List<Song>): Map<Char, Int> {
            if (songs.isEmpty()) return emptyMap()
            val map = LinkedHashMap<Char, Int>(28)
            songs.forEachIndexed { index, song ->
                val firstChar = song.title.trim().firstOrNull()?.uppercaseChar()
                val key = if (firstChar != null && firstChar in 'A'..'Z') firstChar else '#'
                if (!map.containsKey(key)) {
                    map[key] = index
                }
            }
            return map
        }
    }
}

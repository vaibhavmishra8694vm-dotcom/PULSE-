package com.pulse.player.ui.library

import androidx.navigation.NavHostController
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.Song

/**
 * Pure navigation and quick-play action helpers extracted from [LibraryNavHost].
 */
internal fun openHomeCollectionAction(
    kind: HomeCollectionKind,
    title: String,
    subtitle: String,
    artworkUris: List<String>,
    song: Song?,
    playlistId: Long?,
    albumKey: String?,
    artistKey: String?,
    mixId: String?,
    allSongs: List<Song>,
    navController: NavHostController,
    onSongClick: (Song, List<Song>, String?) -> Unit,
    onRecordCollectionVisit: (RecentCollectionVisit) -> Unit,
    onSelectPill: (LibraryFilterPill) -> Unit
) {
    val now = System.currentTimeMillis()
    when (kind) {
        HomeCollectionKind.RECENT_TRACK -> {
            if (song != null) {
                val queue = allSongs.ifEmpty { listOf(song) }
                onSongClick(song, queue, "Recents")
            }
        }

        HomeCollectionKind.PLAYLIST -> {
            if (playlistId != null) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "playlist:$playlistId",
                        kind = HomeCollectionKind.PLAYLIST,
                        title = title,
                        subtitle = subtitle,
                        artworkUris = artworkUris,
                        visitedAtMs = now,
                        playlistId = playlistId
                    )
                )
                navController.navigate("playlist_detail/$playlistId")
            }
        }

        HomeCollectionKind.ALBUM -> {
            if (!albumKey.isNullOrBlank()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "album:$albumKey",
                        kind = HomeCollectionKind.ALBUM,
                        title = title,
                        subtitle = subtitle,
                        artworkUris = artworkUris,
                        visitedAtMs = now,
                        albumKey = albumKey
                    )
                )
                navController.navigate("album_detail/${encodeRouteArg(albumKey)}")
            }
        }

        HomeCollectionKind.ARTIST -> {
            if (!artistKey.isNullOrBlank()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "artist:$artistKey",
                        kind = HomeCollectionKind.ARTIST,
                        title = title,
                        subtitle = subtitle,
                        artworkUris = artworkUris,
                        visitedAtMs = now,
                        artistKey = artistKey
                    )
                )
                navController.navigate("artist_detail/${encodeRouteArg(artistKey)}")
            }
        }

        HomeCollectionKind.CURATED_MIX -> {
            if (!mixId.isNullOrBlank()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "mix:$mixId",
                        kind = HomeCollectionKind.CURATED_MIX,
                        title = title,
                        subtitle = subtitle,
                        artworkUris = artworkUris,
                        visitedAtMs = now,
                        mixId = mixId
                    )
                )
                navController.navigate("collection_detail/${encodeRouteArg(mixId)}")
            }
        }

        HomeCollectionKind.FAVORITES -> {
            onRecordCollectionVisit(
                RecentCollectionVisit(
                    id = "favorites",
                    kind = HomeCollectionKind.FAVORITES,
                    title = title,
                    subtitle = subtitle,
                    artworkUris = artworkUris,
                    visitedAtMs = now
                )
            )
            onSelectPill(LibraryFilterPill.FAVORITES)
        }
    }
}

internal fun quickPlayShelfCardAction(
    card: HomeShelfCard,
    uiState: LibraryUiState,
    curatedFeed: HomeCuratedFeedState,
    allFavoriteSongs: List<Song>,
    onRecordCollectionVisit: (RecentCollectionVisit) -> Unit,
    onPlayAll: (List<Song>, String) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onFallbackOpen: () -> Unit
) {
    val now = System.currentTimeMillis()
    when (card.kind) {
        HomeCollectionKind.CURATED_MIX -> {
            val mix = card.mixId?.let { curatedFeed.mixesById[it] }
            if (mix != null && mix.songs.isNotEmpty()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "mix:${mix.id}",
                        kind = HomeCollectionKind.CURATED_MIX,
                        title = mix.title,
                        subtitle = card.subtitle,
                        artworkUris = mix.artworkUris,
                        visitedAtMs = now,
                        mixId = mix.id
                    )
                )
                onPlayAll(mix.songs, mix.title)
            }
        }

        HomeCollectionKind.PLAYLIST -> {
            val pl = card.playlistId?.let { uiState.findPlaylistById(it) }
            if (pl != null && pl.songs.isNotEmpty()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "playlist:${pl.id}",
                        kind = HomeCollectionKind.PLAYLIST,
                        title = pl.name,
                        subtitle = card.subtitle,
                        artworkUris = card.artworkUris,
                        visitedAtMs = now,
                        playlistId = pl.id
                    )
                )
                onPlayPlaylist(pl, false)
            }
        }

        HomeCollectionKind.ALBUM -> {
            val album = card.albumKey?.let { key -> uiState.findAlbumByKey(key) }
            if (album != null && album.songs.isNotEmpty()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "album:${album.key}",
                        kind = HomeCollectionKind.ALBUM,
                        title = album.name,
                        subtitle = card.subtitle,
                        artworkUris = card.artworkUris,
                        visitedAtMs = now,
                        albumKey = album.key
                    )
                )
                onPlayAll(album.songs, album.name)
            }
        }

        HomeCollectionKind.FAVORITES -> {
            if (allFavoriteSongs.isNotEmpty()) {
                onRecordCollectionVisit(
                    RecentCollectionVisit(
                        id = "favorites",
                        kind = HomeCollectionKind.FAVORITES,
                        title = card.title,
                        subtitle = card.subtitle,
                        artworkUris = card.artworkUris,
                        visitedAtMs = now
                    )
                )
                onPlayAll(allFavoriteSongs, "Favorites")
            }
        }

        else -> onFallbackOpen()
    }
}

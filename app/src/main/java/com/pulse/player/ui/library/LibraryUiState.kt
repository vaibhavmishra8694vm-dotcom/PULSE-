package com.pulse.player.ui.library

import androidx.compose.runtime.Immutable
import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.DeviceFolder
import com.pulse.player.domain.model.ListeningStats
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption

enum class PermissionState {
    RATIONALE,
    GRANTED,
    DENIED
}

enum class QueueFeedbackType {
    PLAY_NEXT,
    ADDED_TO_QUEUE
}

@Immutable
data class QueueFeedback(
    val songTitle: String,
    val type: QueueFeedbackType
)

@Immutable
data class LibraryUiState(
    val permissionState: PermissionState = PermissionState.RATIONALE,
    val songs: List<Song> = emptyList(),
    val searchSongs: List<Song> = emptyList(),
    val allSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val allAlbums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val allArtists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val likedSongIds: Set<Long> = emptySet(),
    val likedCount: Int = 0,
    val showFavoritesOnly: Boolean = false,
    val totalCachedSongsCount: Int = 0,
    val searchQuery: String = "",
    val debouncedQuery: String = "",
    val recentSearches: List<String> = emptyList(),
    val isSearchExpanded: Boolean = false,
    val sortOption: SortOption = SortOption.TITLE_ASC,
    val isRefreshing: Boolean = false,
    val hasCompletedInitialScan: Boolean = false,
    val hasCompletedInitialLoad: Boolean = false,
    val errorMessage: String? = null,
    val songForInfoDialog: Song? = null,
    val queueFeedback: QueueFeedback? = null,
    val settings: AppSettings = AppSettings(),
    val recentPlays: List<RecentPlayRecord> = emptyList(),
    val listeningStats: ListeningStats = ListeningStats(),
    val deviceFolders: List<DeviceFolder> = emptyList(),
    val isLoadingFolders: Boolean = false,
    val statusSnackbarMessage: String? = null,
    val alphabetIndexMap: Map<Char, Int> = emptyMap()
) {
    val totalDurationFormatted: String
        get() {
            val totalMs = songs.sumOf { it.durationMs }
            return Song.formatDuration(totalMs)
        }

    fun findAlbumByKey(key: String): Album? = allAlbums.firstOrNull { it.key == key }

    fun findArtistByKey(key: String): Artist? = allArtists.firstOrNull { it.key == key }

    fun findPlaylistById(playlistId: Long): Playlist? = playlists.firstOrNull { it.id == playlistId }
}

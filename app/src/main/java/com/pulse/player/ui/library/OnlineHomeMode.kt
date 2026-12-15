package com.pulse.player.ui.library

import com.pulse.player.domain.model.Album
import com.pulse.player.domain.model.Artist
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption

enum class HomeCatalogMode {
    ONLINE_CATALOG,
    OFFLINE_DEVICE_AUTO,
    DEVICE_USER_SELECTED
}

enum class OnlineFallbackReason {
    NONE,
    OFFLINE,
    REQUEST_FAILED,
    EMPTY_CATALOG
}

data class PillSelectionOutcome(
    val selectedPill: LibraryFilterPill,
    val userSelectedDeviceMode: Boolean
)

data class OnlineCatalogUiState(
    val isOnline: Boolean = false,
    val userSelectedDeviceMode: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSearchingRemote: Boolean = false,
    val isResolvingStream: Boolean = false,
    val hasCompletedInitialLoad: Boolean = false,
    val allOnlineTracks: List<OnlineTrack> = emptyList(),
    val allOnlineSongs: List<Song> = emptyList(),
    val displayedSongs: List<Song> = emptyList(),
    val quickAccessSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val alphabetIndexMap: Map<Char, Int> = emptyMap(),
    val debouncedQuery: String = "",
    val sortOption: SortOption = SortOption.TITLE_ASC,
    val error: OnlineCatalogError? = null,
    val searchError: OnlineCatalogError? = null,
    val activeSources: Set<OnlineAudioSource> = emptySet(),
    val partialErrors: Map<OnlineAudioSource, OnlineCatalogError> = emptyMap(),
    val discoveryMixTracks: Map<String, List<Song>> = emptyMap(),
    val searchPlaylists: List<OnlinePlaylist> = emptyList()
) {
    fun findAlbumByKey(key: String): Album? = albums.firstOrNull { it.key == key }

    fun findArtistByKey(key: String): Artist? = artists.firstOrNull { it.key == key }

    fun resolveMode(selectedPill: LibraryFilterPill): HomeCatalogMode {
        return HomeCatalogModeResolver.resolveMode(
            isOnline = isOnline,
            selectedPill = selectedPill,
            userSelectedDeviceMode = userSelectedDeviceMode,
            hasOnlineTracks = allOnlineSongs.isNotEmpty(),
            isLoading = isLoading,
            hasCompletedInitialLoad = hasCompletedInitialLoad,
            error = error
        )
    }

    fun resolveFallbackReason(selectedPill: LibraryFilterPill): OnlineFallbackReason {
        return HomeCatalogModeResolver.resolveFallbackReason(
            isOnline = isOnline,
            selectedPill = selectedPill,
            userSelectedDeviceMode = userSelectedDeviceMode,
            hasOnlineTracks = allOnlineSongs.isNotEmpty(),
            isLoading = isLoading,
            hasCompletedInitialLoad = hasCompletedInitialLoad,
            error = error
        )
    }
}

/**
 * Pure deterministic rules for deciding whether Home renders the online catalog,
 * falls back automatically to offline device audio, or stays in user-selected Device mode.
 */
object HomeCatalogModeResolver {

    fun onPillSelected(
        clickedPill: LibraryFilterPill,
        isOnline: Boolean,
        currentUserSelectedDeviceMode: Boolean
    ): PillSelectionOutcome {
        return when (clickedPill) {
            LibraryFilterPill.DEVICE -> PillSelectionOutcome(
                selectedPill = LibraryFilterPill.DEVICE,
                userSelectedDeviceMode = true
            )

            LibraryFilterPill.ALL -> PillSelectionOutcome(
                selectedPill = LibraryFilterPill.ALL,
                userSelectedDeviceMode = if (isOnline) false else currentUserSelectedDeviceMode
            )

            LibraryFilterPill.SONGS,
            LibraryFilterPill.ALBUMS,
            LibraryFilterPill.ARTISTS,
            LibraryFilterPill.FAVORITES -> PillSelectionOutcome(
                selectedPill = clickedPill,
                userSelectedDeviceMode = currentUserSelectedDeviceMode
            )
        }
    }

    fun resolveMode(
        isOnline: Boolean,
        selectedPill: LibraryFilterPill,
        userSelectedDeviceMode: Boolean,
        hasOnlineTracks: Boolean,
        isLoading: Boolean,
        hasCompletedInitialLoad: Boolean,
        error: OnlineCatalogError?
    ): HomeCatalogMode {
        if (selectedPill == LibraryFilterPill.FAVORITES) {
            return if (isOnline && !userSelectedDeviceMode) {
                HomeCatalogMode.OFFLINE_DEVICE_AUTO
            } else if (userSelectedDeviceMode && isOnline) {
                HomeCatalogMode.DEVICE_USER_SELECTED
            } else {
                HomeCatalogMode.OFFLINE_DEVICE_AUTO
            }
        }

        if (selectedPill == LibraryFilterPill.DEVICE || userSelectedDeviceMode) {
            return if (isOnline) {
                HomeCatalogMode.DEVICE_USER_SELECTED
            } else {
                HomeCatalogMode.OFFLINE_DEVICE_AUTO
            }
        }

        if (!isOnline) {
            return HomeCatalogMode.OFFLINE_DEVICE_AUTO
        }

        if (!hasOnlineTracks && !isLoading && (error != null || hasCompletedInitialLoad)) {
            return HomeCatalogMode.OFFLINE_DEVICE_AUTO
        }

        return HomeCatalogMode.ONLINE_CATALOG
    }

    fun resolveFallbackReason(
        isOnline: Boolean,
        selectedPill: LibraryFilterPill,
        userSelectedDeviceMode: Boolean,
        hasOnlineTracks: Boolean,
        isLoading: Boolean,
        hasCompletedInitialLoad: Boolean,
        error: OnlineCatalogError?
    ): OnlineFallbackReason {
        if (selectedPill == LibraryFilterPill.DEVICE ||
            selectedPill == LibraryFilterPill.FAVORITES ||
            userSelectedDeviceMode
        ) {
            return OnlineFallbackReason.NONE
        }
        if (!isOnline) {
            return OnlineFallbackReason.OFFLINE
        }
        if (!hasOnlineTracks && !isLoading && error != null) {
            return OnlineFallbackReason.REQUEST_FAILED
        }
        if (!hasOnlineTracks && !isLoading && hasCompletedInitialLoad) {
            return OnlineFallbackReason.EMPTY_CATALOG
        }
        return OnlineFallbackReason.NONE
    }
}

package com.pulse.player.ui.library

import com.pulse.player.data.preferences.SearchHistoryRepository
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.data.repository.ListeningHistoryRepository
import com.pulse.player.domain.model.AddToPlaylistOutcome
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.BlurIntensity
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Modular action delegate for settings, equalizer, search history, and playlist CRUD operations
 * extracted from [LibraryViewModel] to keep the ViewModel focused and maintainable.
 */
internal class LibrarySecondaryActions(
    private val scope: CoroutineScope,
    private val settingsPreferencesRepository: SettingsPreferencesRepository?,
    private val listeningHistoryRepository: ListeningHistoryRepository?,
    private val searchHistoryRepository: SearchHistoryRepository?,
    private val playlistRepository: PlaylistRepository?,
    private val fallbackRecentSearches: MutableStateFlow<List<String>>,
    private val fallbackPlaylists: MutableStateFlow<List<Playlist>>,
    private val onStatusMessage: (String) -> Unit
) {
    private var nextFallbackPlaylistId = 1L

    fun updateDisplayName(name: String) {
        scope.launch { settingsPreferencesRepository?.setDisplayName(name) }
    }

    fun updateAvatarAccent(index: Int) {
        scope.launch { settingsPreferencesRepository?.setAvatarAccentIndex(index) }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setGaplessPlayback(enabled) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        scope.launch { settingsPreferencesRepository?.setCrossfadeSeconds(seconds) }
    }

    fun setAutoplaySimilarTracks(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setAutoplaySimilarTracks(enabled) }
    }

    fun setAudioFocusAndHeadset(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setAudioFocusAndHeadset(enabled) }
    }

    fun setPlaybackSpeed(speed: Float) {
        scope.launch { settingsPreferencesRepository?.setPlaybackSpeed(speed) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        scope.launch { settingsPreferencesRepository?.setThemeMode(mode) }
    }

    fun setDynamicSystemColors(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setDynamicSystemColors(enabled) }
    }

    fun setBlurIntensity(intensity: BlurIntensity) {
        scope.launch { settingsPreferencesRepository?.setBlurIntensity(intensity) }
    }

    fun setDynamicAlbumArtColors(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setDynamicAlbumArtColors(enabled) }
    }

    fun setKeepScreenOnNowPlaying(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setKeepScreenOnNowPlaying(enabled) }
    }

    fun setPrivateSession(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setPrivateSession(enabled) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        scope.launch { settingsPreferencesRepository?.setEqualizerEnabled(enabled) }
    }

    fun selectEqualizerPreset(preset: EqualizerPresetOption) {
        scope.launch { settingsPreferencesRepository?.setEqualizerPreset(preset) }
    }

    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        scope.launch { settingsPreferencesRepository?.setEqualizerBandLevel(bandIndex, levelMb) }
    }

    fun setBassBoostStrength(strength: Int) {
        scope.launch { settingsPreferencesRepository?.setBassBoostStrength(strength) }
    }

    fun clearListeningHistoryAndStats(
        clearedMessage: String = "Listening history and stats cleared"
    ) {
        scope.launch {
            listeningHistoryRepository?.clearAllHistoryAndStats()
            onStatusMessage(clearedMessage)
        }
    }

    fun commitRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        scope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.addSearchQuery(cleaned)
            } else {
                fallbackRecentSearches.update { current ->
                    val updated = current.filterNot { it.equals(cleaned, ignoreCase = true) }
                    (listOf(cleaned) + updated).take(10)
                }
            }
        }
    }

    fun removeRecentSearch(query: String) {
        scope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.removeSearchQuery(query)
            } else {
                fallbackRecentSearches.update { current ->
                    current.filterNot { it.equals(query, ignoreCase = true) }
                }
            }
        }
    }

    fun clearRecentSearches() {
        scope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.clearSearchHistory()
            } else {
                fallbackRecentSearches.value = emptyList()
            }
        }
    }

    fun createPlaylist(
        name: String,
        createdMessage: ((String) -> String)? = null
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.createPlaylist(trimmed)
            } else {
                val created = Playlist(
                    id = nextFallbackPlaylistId++,
                    name = trimmed,
                    createdAt = System.currentTimeMillis(),
                    songs = emptyList()
                )
                fallbackPlaylists.update { listOf(created) + it }
            }
            onStatusMessage(createdMessage?.invoke(trimmed) ?: "Created \"$trimmed\"")
        }
    }

    fun renamePlaylist(
        playlistId: Long,
        newName: String,
        renamedMessage: ((String) -> String)? = null
    ) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.renamePlaylist(playlistId, trimmed)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { if (it.id == playlistId) it.copy(name = trimmed) else it }
                }
            }
            onStatusMessage(renamedMessage?.invoke(trimmed) ?: "Renamed to \"$trimmed\"")
        }
    }

    fun deletePlaylist(
        playlist: Playlist,
        deletedMessage: ((String) -> String)? = null
    ) {
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.deletePlaylist(playlist.id)
            } else {
                fallbackPlaylists.update { list -> list.filterNot { it.id == playlist.id } }
            }
            onStatusMessage(deletedMessage?.invoke(playlist.name) ?: "Deleted \"${playlist.name}\"")
        }
    }

    fun addSongToPlaylist(
        playlistId: Long,
        song: Song,
        addedMessage: ((String) -> String)? = null,
        alreadyExistsMessage: ((String) -> String)? = null
    ) {
        scope.launch {
            if (playlistRepository != null) {
                val result = playlistRepository.addSongToPlaylist(playlistId, song.id) ?: return@launch
                val msg = when (result.outcome) {
                    AddToPlaylistOutcome.ADDED -> addedMessage?.invoke(result.playlistName)
                        ?: "Added to ${result.playlistName}"
                    AddToPlaylistOutcome.ALREADY_EXISTS -> alreadyExistsMessage?.invoke(result.playlistName)
                        ?: "Already in ${result.playlistName}"
                    AddToPlaylistOutcome.PLAYLIST_NOT_FOUND -> return@launch
                }
                onStatusMessage(msg)
            } else {
                var feedbackMsg: String? = null
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != playlistId) {
                            pl
                        } else if (pl.songs.any { it.id == song.id }) {
                            feedbackMsg = alreadyExistsMessage?.invoke(pl.name) ?: "Already in ${pl.name}"
                            pl
                        } else {
                            feedbackMsg = addedMessage?.invoke(pl.name) ?: "Added to ${pl.name}"
                            pl.copy(songs = pl.songs + song)
                        }
                    }
                }
                feedbackMsg?.let(onStatusMessage)
            }
        }
    }

    fun createPlaylistAndAddSong(
        name: String,
        song: Song,
        addedMessage: ((String) -> String)? = null
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.createPlaylistAndAddSong(trimmed, song.id)
            } else {
                val created = Playlist(
                    id = nextFallbackPlaylistId++,
                    name = trimmed,
                    createdAt = System.currentTimeMillis(),
                    songs = listOf(song)
                )
                fallbackPlaylists.update { listOf(created) + it }
            }
            onStatusMessage(addedMessage?.invoke(trimmed) ?: "Added to $trimmed")
        }
    }

    fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) {
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.reorderPlaylistSongs(playlistId, orderedSongIds)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != playlistId) {
                            pl
                        } else {
                            val byId = pl.songs.associateBy { it.id }
                            pl.copy(songs = orderedSongIds.mapNotNull { byId[it] })
                        }
                    }
                }
            }
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, song: Song): RemovedPlaylistSong? {
        if (playlistRepository != null) {
            return playlistRepository.removeSongFromPlaylist(playlistId, song)
        }
        var removed: RemovedPlaylistSong? = null
        fallbackPlaylists.update { list ->
            list.map { pl ->
                if (pl.id != playlistId) {
                    pl
                } else {
                    val idx = pl.songs.indexOfFirst { it.id == song.id }
                    if (idx < 0) {
                        pl
                    } else {
                        removed = RemovedPlaylistSong(pl.id, pl.name, song, idx)
                        pl.copy(songs = pl.songs.filterNot { it.id == song.id })
                    }
                }
            }
        }
        return removed
    }

    fun restoreSongToPlaylist(removed: RemovedPlaylistSong) {
        scope.launch {
            if (playlistRepository != null) {
                playlistRepository.restoreSongToPlaylist(removed)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != removed.playlistId) {
                            pl
                        } else {
                            val mutable = pl.songs.filterNot { it.id == removed.song.id }.toMutableList()
                            mutable.add(removed.originalPosition.coerceIn(0, mutable.size), removed.song)
                            pl.copy(songs = mutable)
                        }
                    }
                }
            }
        }
    }

    fun purgeFallbackPlaylistsForDeletedSong(songId: Long) {
        if (playlistRepository == null) {
            fallbackPlaylists.update { list ->
                list.map { playlist ->
                    playlist.copy(songs = playlist.songs.filterNot { it.id == songId })
                }
            }
        }
    }
}

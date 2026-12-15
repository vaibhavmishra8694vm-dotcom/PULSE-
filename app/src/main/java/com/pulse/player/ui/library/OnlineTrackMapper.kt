package com.pulse.player.ui.library

import com.pulse.player.data.online.OnlineCatalogUrlHelper
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.Song

/**
 * Online tracks mapped into [Song] for unified Media3 playback always use strictly negative IDs,
 * whereas local MediaStore songs use non-negative IDs.
 */
val Song.isOnlineTrack: Boolean
    get() = id < 0L

object OnlineTrackMapper {

    private const val FNV1A_64_OFFSET_BASIS = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV1A_64_PRIME = 1099511628211L // 0x100000001b3

    /**
     * Generates a deterministic, strictly negative [Long] ID for an [OnlineTrack.id]
     * so online tracks never collide with local MediaStore IDs (which are >= 0).
     */
    fun stableOnlineSongId(trackId: String): Long {
        var hash = FNV1A_64_OFFSET_BASIS
        for (ch in trackId) {
            hash = hash xor ch.code.toLong()
            hash *= FNV1A_64_PRIME
        }
        val positive = hash and Long.MAX_VALUE
        val nonZero = if (positive == 0L) 1L else positive
        return -nonZero
    }

    /**
     * Converts an [OnlineTrack] into a playable [Song] only if its stream URL passes strict HTTPS
     * [com.pulse.player.security.UrlValidator] validation. Returns null when the URL is invalid.
     */
    fun toValidatedSongOrNull(track: OnlineTrack): Song? {
        val validatedStreamUrl = OnlineCatalogUrlHelper.validateHttpsUrl(track.streamUrl) ?: return null
        val validatedArtworkUrl = OnlineCatalogUrlHelper.validateHttpsUrl(track.artworkUrl)
        val safeTitle = track.title.trim().ifBlank { "Untitled Track" }
        val safeArtist = track.artist.trim().ifBlank { track.source.displayName }
        val safeAlbum = track.album?.trim()?.takeIf { it.isNotEmpty() } ?: track.source.displayName

        val lowerUrl = validatedStreamUrl.substringBefore('?').lowercase()
        val inferredMimeType = when {
            lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".m4a") -> "audio/mp4"
            lowerUrl.endsWith(".aac") -> "audio/aac"
            lowerUrl.endsWith(".flac") -> "audio/flac"
            lowerUrl.endsWith(".ogg") || lowerUrl.endsWith(".opus") -> "audio/ogg"
            else -> "audio/mpeg"
        }

        return Song(
            id = stableOnlineSongId(track.id),
            title = safeTitle,
            artist = safeArtist,
            album = safeAlbum,
            durationMs = track.durationMs.coerceAtLeast(0L),
            albumArtUri = validatedArtworkUrl,
            contentUri = validatedStreamUrl,
            filePath = null,
            sizeBytes = 0L,
            mimeType = inferredMimeType,
            dateAddedSeconds = 0L
        )
    }

    /**
     * Validates a [Song] prior to passing it to Media3 playback.
     * Local device songs pass through untouched; online songs must have a valid HTTPS stream URL.
     */
    fun isSafeForPlayback(song: Song): Boolean {
        if (!song.isOnlineTrack) return true
        return OnlineCatalogUrlHelper.validateHttpsUrl(song.contentUri) != null
    }
}

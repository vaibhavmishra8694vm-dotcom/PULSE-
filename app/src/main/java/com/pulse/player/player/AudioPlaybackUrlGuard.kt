package com.pulse.player.player

import androidx.annotation.StringRes
import androidx.media3.common.Player
import com.pulse.player.R
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.StreamScheme
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.model.StreamUrlValidationResult
import com.pulse.player.security.UrlValidator

sealed interface AudioStreamValidationOutcome {
    data class Valid(val song: Song) : AudioStreamValidationOutcome
    data class Rejected(val reason: StreamUrlValidationError) : AudioStreamValidationOutcome
}

/**
 * Defense-in-depth URL validation guard enforced before any audio track enters
 * Media3/ExoPlayer playback, queue insertion, or queue restoration.
 *
 * - Local device audio (`song.id >= 0` with `content://` or `file://` URI) passes unchanged.
 * - Any remote URL entering ExoPlayer audio playback is restricted strictly to `https://`.
 */
object AudioPlaybackUrlGuard {

    fun validateForPlayback(song: Song): AudioStreamValidationOutcome {
        val uri = song.contentUri.trim()
        if (uri.isEmpty()) {
            return AudioStreamValidationOutcome.Rejected(StreamUrlValidationError.EMPTY)
        }

        if (song.id >= 0L && UrlValidator.isLocalMediaUri(uri)) {
            return AudioStreamValidationOutcome.Valid(song)
        }

        val validation = UrlValidator.validate(
            rawInput = uri,
            allowInsecureStreams = false,
            allowEmbeddedCredentials = false
        )
        return when (validation) {
            is StreamUrlValidationResult.Invalid -> {
                AudioStreamValidationOutcome.Rejected(validation.error)
            }

            is StreamUrlValidationResult.Valid -> {
                if (validation.scheme != StreamScheme.HTTPS) {
                    AudioStreamValidationOutcome.Rejected(StreamUrlValidationError.UNSUPPORTED_SCHEME)
                } else {
                    val normalizedSong = if (validation.normalizedUrl == song.contentUri) {
                        song
                    } else {
                        song.copy(contentUri = validation.normalizedUrl)
                    }
                    AudioStreamValidationOutcome.Valid(normalizedSong)
                }
            }
        }
    }

    fun filterPlayableQueue(songs: List<Song>): List<Song> {
        if (songs.isEmpty()) return emptyList()
        val result = ArrayList<Song>(songs.size)
        for (song in songs) {
            val outcome = validateForPlayback(song)
            if (outcome is AudioStreamValidationOutcome.Valid) {
                result.add(outcome.song)
            }
        }
        return result
    }

    @StringRes
    fun validationErrorMessageRes(reason: StreamUrlValidationError): Int = when (reason) {
        StreamUrlValidationError.INSECURE_STREAM_BLOCKED -> R.string.videos_network_error_insecure_blocked
        StreamUrlValidationError.UNSUPPORTED_SCHEME -> R.string.videos_network_error_unsupported_scheme
        StreamUrlValidationError.MISSING_SCHEME,
        StreamUrlValidationError.MISSING_HOST,
        StreamUrlValidationError.MALFORMED_URL,
        StreamUrlValidationError.CONTAINS_WHITESPACE,
        StreamUrlValidationError.TOO_LONG,
        StreamUrlValidationError.EMPTY -> R.string.videos_network_error_malformed
        StreamUrlValidationError.EMBEDDED_CREDENTIALS -> R.string.videos_network_error_credentials
    }
}

/**
 * Pure, loop-free recovery policy deciding whether [PlaybackService] should auto-skip
 * to the next track after a [androidx.media3.common.PlaybackException] or stop safely.
 */
object PlaybackErrorRecoveryPolicy {

    const val MAX_CONSECUTIVE_AUTO_SKIPS = 3

    fun shouldAutoSkipAfterError(
        itemCount: Int,
        currentIndex: Int,
        hasNextMediaItem: Boolean,
        repeatMode: Int,
        failedIndices: Set<Int>,
        consecutiveErrors: Int
    ): Boolean {
        if (itemCount <= 1) return false
        if (!hasNextMediaItem) return false
        if (repeatMode == Player.REPEAT_MODE_ONE) return false
        val maxAllowedSkips = minOf(itemCount - 1, MAX_CONSECUTIVE_AUTO_SKIPS)
        if (consecutiveErrors > maxAllowedSkips) return false
        val updatedFailures = if (currentIndex >= 0) failedIndices + currentIndex else failedIndices
        return updatedFailures.size < itemCount
    }
}

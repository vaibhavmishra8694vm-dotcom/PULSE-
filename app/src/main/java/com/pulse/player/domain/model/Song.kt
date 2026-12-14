package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val albumArtUri: String?,
    val contentUri: String,
    val dateAddedSeconds: Long = 0L,
    val sizeBytes: Long = 0L,
    val mimeType: String? = null,
    val bitrateBps: Int? = null,
    val filePath: String? = null,
    val albumId: Long = 0L,
    val artistId: Long = 0L,
    val folderPath: String = "",
    val dateModifiedSeconds: Long = 0L
) {
    val formattedDuration: String
        get() = formatDuration(durationMs)

    val formattedFileSize: String
        get() = formatFileSize(sizeBytes)

    val formattedFormat: String
        get() = formatAudioType(mimeType = mimeType, filePath = filePath)

    val formattedBitrate: String
        get() {
            val effectiveBps = bitrateBps?.takeIf { it > 0 } ?: run {
                if (sizeBytes > 0L && durationMs > 0L) {
                    ((sizeBytes * 8L * 1000L) / durationMs).toInt()
                } else {
                    0
                }
            }
            return if (effectiveBps > 0) {
                "${effectiveBps / 1000} kbps"
            } else {
                "Unknown"
            }
        }

    companion object {
        fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "Unknown"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
            }
        }

        fun formatAudioType(mimeType: String?, filePath: String?): String {
            val ext = filePath?.substringAfterLast('.', "")?.trim()?.uppercase(Locale.US)
            if (!ext.isNullOrBlank() && ext.length <= 5 && ext != filePath.uppercase(Locale.US)) {
                return ext
            }
            return when (mimeType?.lowercase(Locale.US)) {
                "audio/mpeg", "audio/mp3" -> "MP3"
                "audio/flac", "audio/x-flac" -> "FLAC"
                "audio/ogg", "application/ogg" -> "OGG"
                "audio/opus" -> "OPUS"
                "audio/mp4", "audio/m4a", "audio/aac", "audio/x-m4a" -> "M4A / AAC"
                "audio/wav", "audio/x-wav", "audio/vnd.wave" -> "WAV"
                "audio/amr" -> "AMR"
                "audio/midi", "audio/x-midi" -> "MIDI"
                else -> mimeType?.substringAfter('/')?.uppercase(Locale.US) ?: "Audio"
            }
        }
    }
}

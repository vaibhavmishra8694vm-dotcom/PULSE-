package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class Video(
    val id: Long,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val folderName: String,
    val folderPath: String,
    val dateAddedSeconds: Long,
    val contentUri: String,
    val mimeType: String? = null,
    val filePath: String? = null,
    val watchedPositionMs: Long = 0L,
    val dateModifiedSeconds: Long = 0L
) {
    val formattedDuration: String
        get() {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }

    val formattedSize: String
        get() {
            val bytes = sizeBytes.coerceAtLeast(0L)
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
                else -> "$bytes B"
            }
        }

    val formattedResolution: String
        get() {
            if (width <= 0 || height <= 0) return ""
            val shortSide = minOf(width, height)
            return when {
                shortSide >= 2160 -> "4K"
                shortSide >= 1440 -> "1440p"
                shortSide >= 1080 -> "1080p"
                shortSide >= 720 -> "720p"
                shortSide >= 480 -> "480p"
                shortSide >= 360 -> "360p"
                else -> "${width}×${height}"
            }
        }

    val detailedResolution: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else ""

    val subtitleMeta: String
        get() {
            val res = formattedResolution
            return if (res.isNotEmpty()) "$res • $formattedSize" else formattedSize
        }

    val watchProgressFraction: Float
        get() {
            if (durationMs <= 0L || watchedPositionMs <= 0L) return 0f
            return (watchedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }

    val hasWatchProgress: Boolean
        get() = durationMs > 0L && watchedPositionMs > 0L

    val normalizedFolderKey: String
        get() = folderPath.trim().ifBlank { folderName.trim().ifBlank { "Internal Storage" } }.lowercase(Locale.ROOT)
}

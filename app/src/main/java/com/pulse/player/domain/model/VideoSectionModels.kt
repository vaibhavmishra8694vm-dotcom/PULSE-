package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable
import com.pulse.player.security.FilenameSanitizer
import com.pulse.player.security.UrlValidator
import java.util.Locale
import kotlin.math.ceil

const val NETWORK_STREAM_VIDEO_ID: Long = -100L
private const val SEVEN_DAYS_SECONDS: Long = 7L * 24L * 60L * 60L
private const val DEFAULT_TRASH_RETENTION_DAYS: Int = 30
private const val SECONDS_PER_DAY: Long = 86_400L

@Immutable
data class VideoHistoryEntry(
    val videoId: Long,
    val lastPlayedAtMs: Long
)

@Immutable
data class RecentPlayedVideoItem(
    val video: Video,
    val lastPlayedAtMs: Long
)

@Immutable
data class NetworkStreamItem(
    val url: String,
    val title: String,
    val lastPlayedAtMs: Long
)

@Immutable
data class TrashedVideoItem(
    val id: Long,
    val title: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val contentUri: String,
    val dateExpiresSeconds: Long?,
    val dateModifiedSeconds: Long?,
    val daysLeft: Int
)

@Immutable
data class HiddenFolderItem(
    val folderKey: String,
    val displayName: String,
    val path: String,
    val videoCount: Int
)

enum class StreamScheme(val scheme: String, val isInsecure: Boolean, val prefersVlc: Boolean) {
    HTTP("http", isInsecure = true, prefersVlc = true),
    HTTPS("https", isInsecure = false, prefersVlc = false),
    RTSP("rtsp", isInsecure = true, prefersVlc = true),
    RTMP("rtmp", isInsecure = true, prefersVlc = true),
    RTMPS("rtmps", isInsecure = false, prefersVlc = true),
    MMS("mms", isInsecure = true, prefersVlc = true),
    MMSH("mmsh", isInsecure = true, prefersVlc = true);

    companion object {
        fun fromScheme(raw: String?): StreamScheme? =
            entries.firstOrNull { it.scheme.equals(raw, ignoreCase = true) }
    }
}

enum class StreamFormatHint {
    HLS,
    DASH,
    DIRECT
}

enum class StreamUrlValidationError {
    EMPTY,
    TOO_LONG,
    CONTAINS_WHITESPACE,
    MISSING_SCHEME,
    UNSUPPORTED_SCHEME,
    MISSING_HOST,
    MALFORMED_URL,
    EMBEDDED_CREDENTIALS,
    INSECURE_STREAM_BLOCKED
}

sealed interface StreamUrlValidationResult {
    data class Valid(
        val normalizedUrl: String,
        val scheme: StreamScheme,
        val formatHint: StreamFormatHint,
        val isInsecure: Boolean,
        val suggestedTitle: String,
        val hasEmbeddedCredentials: Boolean = false
    ) : StreamUrlValidationResult

    data class Invalid(
        val error: StreamUrlValidationError
    ) : StreamUrlValidationResult
}

/**
 * Strictly validates a user-entered network stream URL via [UrlValidator].
 * Accepts only http, https, rtsp, rtmp/rtmps, and mms/mmsh URLs with a valid host,
 * blocking local or script schemes (file, content, intent, javascript, data, etc.).
 */
fun validateAndParseStreamUrl(
    rawInput: String,
    allowInsecureStreams: Boolean = false,
    allowEmbeddedCredentials: Boolean = false
): StreamUrlValidationResult = UrlValidator.validate(
    rawInput = rawInput,
    allowInsecureStreams = allowInsecureStreams,
    allowEmbeddedCredentials = allowEmbeddedCredentials
)

/**
 * Returns true if the given URI string represents a remote network stream rather than local media.
 */
fun isNetworkStreamUri(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val schemeSep = uri.indexOf("://")
    if (schemeSep <= 0) return false
    val scheme = uri.substring(0, schemeSep).lowercase(Locale.ROOT)
    return StreamScheme.fromScheme(scheme) != null
}

/**
 * Returns true if the given URI string uses the encrypted `https://` scheme.
 */
fun isHttpsStreamUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    val schemeSep = trimmed.indexOf("://")
    if (schemeSep <= 0) return false
    return StreamScheme.fromScheme(trimmed.substring(0, schemeSep)) == StreamScheme.HTTPS
}

/**
 * Returns true if the given URI string uses an unencrypted/insecure streaming protocol
 * (`http`, `rtsp`, `rtmp`, `mms`, or `mmsh`).
 */
fun isInsecureStreamUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    val schemeSep = trimmed.indexOf("://")
    if (schemeSep <= 0) return false
    return StreamScheme.fromScheme(trimmed.substring(0, schemeSep))?.isInsecure == true
}

/**
 * Returns true when a network stream URL must be routed to VLC (all non-HTTPS remote schemes:
 * `http`, `rtsp`, `rtmp`, `rtmps`, `mms`, and `mmsh`).
 */
fun isVlcPreferredStreamUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    val schemeSep = trimmed.indexOf("://")
    if (schemeSep <= 0) return false
    val scheme = StreamScheme.fromScheme(trimmed.substring(0, schemeSep)) ?: return false
    return scheme.prefersVlc
}

fun Video.isNetworkStream(): Boolean = id < 0L || isNetworkStreamUri(contentUri)

fun createNetworkStreamVideo(url: String, title: String): Video {
    val cleanTitle = FilenameSanitizer.sanitize(title) ?: when (
        val result = UrlValidator.validate(url, allowInsecureStreams = true, allowEmbeddedCredentials = true)
    ) {
        is StreamUrlValidationResult.Valid -> result.suggestedTitle
        is StreamUrlValidationResult.Invalid -> FilenameSanitizer.sanitizeOrFallback(url, "Network Stream")
    }
    return Video(
        id = NETWORK_STREAM_VIDEO_ID,
        title = cleanTitle,
        displayName = cleanTitle,
        durationMs = 0L,
        sizeBytes = 0L,
        width = 0,
        height = 0,
        folderName = "Network Stream",
        folderPath = "network",
        dateAddedSeconds = 0L,
        contentUri = url.trim(),
        mimeType = null,
        filePath = null,
        watchedPositionMs = 0L
    )
}

/**
 * Pure decision helper: whether deleting videos should use Android 11+ MediaStore Trash
 * rather than permanent deletion.
 */
fun shouldUseSystemTrash(
    sdkInt: Int,
    deleteDirectlySkipTrash: Boolean
): Boolean = sdkInt >= 30 && !deleteDirectlySkipTrash

/**
 * Pure helper computing remaining retention days for a trashed MediaStore item.
 * Uses [dateExpiresSeconds] when present; otherwise falls back to 30 days from [dateModifiedSeconds]
 * (or 30 days default if neither timestamp is available).
 */
fun calculateTrashDaysLeft(
    dateExpiresSeconds: Long?,
    dateModifiedSeconds: Long?,
    nowEpochSeconds: Long
): Int {
    val targetExpiresSeconds = when {
        dateExpiresSeconds != null && dateExpiresSeconds > 0L -> dateExpiresSeconds
        dateModifiedSeconds != null && dateModifiedSeconds > 0L ->
            dateModifiedSeconds + (DEFAULT_TRASH_RETENTION_DAYS.toLong() * SECONDS_PER_DAY)
        else -> return DEFAULT_TRASH_RETENTION_DAYS
    }
    val remainingSeconds = targetExpiresSeconds - nowEpochSeconds
    if (remainingSeconds <= 0L) return 0
    return ceil(remainingSeconds.toDouble() / SECONDS_PER_DAY.toDouble()).toInt().coerceAtLeast(1)
}

/**
 * Pure relative-time formatter for recently played video rows ("Just now", "5 min ago", "2 hr ago", "3 days ago").
 */
fun formatRelativeTimeAgo(timestampMs: Long, nowMs: Long): String {
    if (timestampMs <= 0L) return ""
    val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "$minutes min ago"
        hours < 24L -> "$hours hr ago"
        days == 1L -> "1 day ago"
        else -> "$days days ago"
    }
}

/**
 * Combines explicit watch history entries (newest first) with any legacy video_progress rows
 * that haven't been added to video_history yet, resolving them against currently visible videos.
 */
fun buildRecentPlayedVideos(
    visibleVideos: List<Video>,
    historyEntries: List<VideoHistoryEntry>
): List<RecentPlayedVideoItem> {
    if (visibleVideos.isEmpty()) return emptyList()
    val videoById = visibleVideos.associateBy { it.id }
    val seenIds = HashSet<Long>(historyEntries.size * 2)
    val result = mutableListOf<RecentPlayedVideoItem>()

    historyEntries
        .sortedByDescending { it.lastPlayedAtMs }
        .forEach { entry ->
            val video = videoById[entry.videoId] ?: return@forEach
            if (seenIds.add(video.id)) {
                result.add(RecentPlayedVideoItem(video = video, lastPlayedAtMs = entry.lastPlayedAtMs))
            }
        }

    // Also surface any video with saved resume progress that does not yet have a video_history row
    visibleVideos
        .filter { it.watchedPositionMs > 0L && it.id !in seenIds }
        .sortedByDescending { it.dateAddedSeconds }
        .forEach { video ->
            result.add(RecentPlayedVideoItem(video = video, lastPlayedAtMs = 0L))
        }

    return result
}

/**
 * Returns visible videos added within the last 7 days, newest first.
 */
fun buildRecentlyAddedVideos(
    visibleVideos: List<Video>,
    nowEpochSeconds: Long
): List<Video> {
    val cutoffSeconds = (nowEpochSeconds - SEVEN_DAYS_SECONDS).coerceAtLeast(0L)
    return visibleVideos
        .filter { it.dateAddedSeconds >= cutoffSeconds }
        .sortedByDescending { it.dateAddedSeconds }
}

/**
 * Resolves ordered favorite video IDs against currently visible videos.
 */
fun buildFavoriteVideos(
    visibleVideos: List<Video>,
    favoriteVideoIdsOrdered: List<Long>
): List<Video> {
    if (visibleVideos.isEmpty() || favoriteVideoIdsOrdered.isEmpty()) return emptyList()
    val byId = visibleVideos.associateBy { it.id }
    return favoriteVideoIdsOrdered.mapNotNull { byId[it] }
}

/**
 * Computes orphaned favorite or history video IDs that should be cleaned up automatically.
 * IDs still present in [visibleVideoIds] OR in [trashedVideoIds] are preserved!
 */
fun findOrphanVideoMetadataIds(
    storedIds: Collection<Long>,
    visibleVideoIds: Set<Long>,
    trashedVideoIds: Set<Long>
): List<Long> {
    if (storedIds.isEmpty()) return emptyList()
    return storedIds.filter { id -> id !in visibleVideoIds && id !in trashedVideoIds }
}

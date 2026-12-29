package com.pulse.player.data.scanner

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.shouldUseSystemTrash
import com.pulse.player.security.FilenameSanitizer
import java.util.Locale

sealed interface VideoDeleteOutcome {
    data class Deleted(val deletedVideoIds: List<Long>) : VideoDeleteOutcome
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val targetVideos: List<Video>,
        val retryDeleteAfterConsent: Boolean,
        val remainingVideos: List<Video> = emptyList(),
        val alreadyDeletedIds: List<Long> = emptyList(),
        val isTrashMove: Boolean = false
    ) : VideoDeleteOutcome
    data class RequiresWritePermission(val targetVideos: List<Video>) : VideoDeleteOutcome
    data object Failed : VideoDeleteOutcome
}

sealed interface TrashedVideosActionOutcome {
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val targetItems: List<TrashedVideoItem>,
        val isRestore: Boolean
    ) : TrashedVideosActionOutcome
    data object Unsupported : TrashedVideosActionOutcome
    data object Failed : TrashedVideosActionOutcome
}

sealed interface VideoRenameOutcome {
    data class Renamed(val newTitle: String, val newDisplayName: String) : VideoRenameOutcome
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val video: Video,
        val newTitle: String,
        val newDisplayName: String
    ) : VideoRenameOutcome
    data class RequiresWritePermission(
        val video: Video,
        val newTitle: String,
        val newDisplayName: String
    ) : VideoRenameOutcome
    data object Failed : VideoRenameOutcome
}

/**
 * Handles permanent video deletion (single or multi-select) and MediaStore video renaming
 * across Android API 26 through 36+.
 */
class DeviceVideoFileManager(
    private val context: Context,
    private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT }
) {

    fun resolveVideoUri(video: Video): Uri? {
        if (video.id <= 0L) return null
        val raw = video.contentUri.trim()
        if (raw.isEmpty()) {
            return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video.id)
        }
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        return if (parsed.scheme == ContentResolver.SCHEME_CONTENT && parsed.authority == MediaStore.AUTHORITY) {
            parsed
        } else {
            null
        }
    }

    fun hasLegacyWritePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildRenamedValues(originalDisplayName: String, rawNewName: String): Pair<String, String>? {
        val sanitized = FilenameSanitizer.sanitize(rawNewName) ?: return null

        val originalExt = FilenameSanitizer.sanitize(
            originalDisplayName.substringAfterLast('.', missingDelimiterValue = ""),
            maxLength = 16
        ).orEmpty()
        val candidateExt = if (sanitized.contains('.')) {
            sanitized.substringAfterLast('.', missingDelimiterValue = "")
        } else {
            ""
        }
        val alreadyHasVideoExtension = candidateExt.isNotBlank() && (
            (originalExt.isNotBlank() && candidateExt.equals(originalExt, ignoreCase = true)) ||
                candidateExt.lowercase(Locale.ROOT) in KNOWN_VIDEO_EXTENSIONS
            )
        val finalDisplayName = if (alreadyHasVideoExtension || originalExt.isBlank()) {
            sanitized.take(FilenameSanitizer.MAX_NAME_LENGTH)
        } else {
            val suffix = ".$originalExt"
            val maxBaseLen = (FilenameSanitizer.MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)
            val base = sanitized.take(maxBaseLen).trimEnd('.', ' ')
            if (base.isEmpty()) return null
            "$base$suffix"
        }
        val finalTitle = finalDisplayName.substringBeforeLast('.').ifBlank { finalDisplayName }
        return finalTitle to finalDisplayName
    }

    private companion object {
        val KNOWN_VIDEO_EXTENSIONS: Set<String> = EXTRA_VIDEO_FILE_EXTENSIONS + setOf(
            "mp4", "m4v", "mov", "3gpp"
        )
    }

    fun isTrashSupported(): Boolean = sdkIntProvider() >= Build.VERSION_CODES.R

    fun shouldTrashVideos(deleteDirectlySkipTrash: Boolean): Boolean =
        shouldUseSystemTrash(sdkIntProvider(), deleteDirectlySkipTrash)

    fun resolveTrashedUri(item: TrashedVideoItem): Uri? {
        if (item.id <= 0L) return null
        val raw = item.contentUri.trim()
        if (raw.isEmpty()) {
            return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, item.id)
        }
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        return if (parsed.scheme == ContentResolver.SCHEME_CONTENT && parsed.authority == MediaStore.AUTHORITY) {
            parsed
        } else {
            null
        }
    }

    fun attemptTrashVideos(videos: List<Video>): VideoDeleteOutcome {
        if (videos.isEmpty()) return VideoDeleteOutcome.Failed
        if (sdkIntProvider() < Build.VERSION_CODES.R || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return attemptDeleteVideos(videos)
        }
        return runCatching {
            val uris = videos.mapNotNull { resolveVideoUri(it) }
            if (uris.size != videos.size) return VideoDeleteOutcome.Failed
            val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, true)
            VideoDeleteOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                targetVideos = videos,
                retryDeleteAfterConsent = false,
                isTrashMove = true
            )
        }.getOrElse {
            VideoDeleteOutcome.Failed
        }
    }

    fun attemptRestoreTrashedVideos(items: List<TrashedVideoItem>): TrashedVideosActionOutcome {
        if (items.isEmpty()) return TrashedVideosActionOutcome.Failed
        if (sdkIntProvider() < Build.VERSION_CODES.R || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return TrashedVideosActionOutcome.Unsupported
        }
        return runCatching {
            val uris = items.mapNotNull { resolveTrashedUri(it) }
            if (uris.size != items.size) return TrashedVideosActionOutcome.Failed
            val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, false)
            TrashedVideosActionOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                targetItems = items,
                isRestore = true
            )
        }.getOrElse {
            TrashedVideosActionOutcome.Failed
        }
    }

    fun attemptDeleteTrashedVideosPermanently(items: List<TrashedVideoItem>): TrashedVideosActionOutcome {
        if (items.isEmpty()) return TrashedVideosActionOutcome.Failed
        if (sdkIntProvider() < Build.VERSION_CODES.R || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return TrashedVideosActionOutcome.Unsupported
        }
        return runCatching {
            val uris = items.mapNotNull { resolveTrashedUri(it) }
            if (uris.size != items.size) return TrashedVideosActionOutcome.Failed
            val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
            TrashedVideosActionOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                targetItems = items,
                isRestore = false
            )
        }.getOrElse {
            TrashedVideosActionOutcome.Failed
        }
    }

    fun attemptDeleteVideos(videos: List<Video>): VideoDeleteOutcome {
        if (videos.isEmpty()) return VideoDeleteOutcome.Failed
        val sdkInt = sdkIntProvider()
        return when {
            sdkInt >= Build.VERSION_CODES.R -> requestMediaStoreDeleteR(videos)
            sdkInt == Build.VERSION_CODES.Q -> attemptDeleteApi29(videos, alreadyDeletedIds = emptyList())
            else -> attemptDeleteLegacy(videos)
        }
    }

    fun retryDeleteAfterConsentApi29(
        targetVideo: Video,
        remainingVideos: List<Video>,
        alreadyDeletedIds: List<Long>
    ): VideoDeleteOutcome {
        val uri = resolveVideoUri(targetVideo)
        val deleted = if (uri != null) {
            runCatching {
                context.contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false)
        } else {
            false
        }

        val updatedDeleted = if (deleted) alreadyDeletedIds + targetVideo.id else alreadyDeletedIds
        if (remainingVideos.isEmpty()) {
            return if (updatedDeleted.isNotEmpty()) {
                VideoDeleteOutcome.Deleted(updatedDeleted)
            } else {
                VideoDeleteOutcome.Failed
            }
        }
        return attemptDeleteApi29(remainingVideos, updatedDeleted)
    }

    fun attemptRenameVideo(video: Video, rawNewName: String): VideoRenameOutcome {
        val pair = buildRenamedValues(video.displayName, rawNewName) ?: return VideoRenameOutcome.Failed
        val (newTitle, newDisplayName) = pair
        val uri = resolveVideoUri(video) ?: return VideoRenameOutcome.Failed
        val sdkInt = sdkIntProvider()

        return when {
            sdkInt >= Build.VERSION_CODES.R -> {
                // Attempt direct update first (works if app owns the media item), otherwise request write consent
                val updated = runCatching { performRenameUpdate(uri, newTitle, newDisplayName) }.getOrNull()
                if (updated == true) {
                    VideoRenameOutcome.Renamed(newTitle, newDisplayName)
                } else {
                    requestMediaStoreWriteR(video, uri, newTitle, newDisplayName)
                }
            }
            sdkInt == Build.VERSION_CODES.Q -> attemptRenameApi29(video, uri, newTitle, newDisplayName)
            else -> attemptRenameLegacy(video, uri, newTitle, newDisplayName)
        }
    }

    fun retryRenameAfterConsent(video: Video, newTitle: String, newDisplayName: String): Boolean {
        val uri = resolveVideoUri(video) ?: return false
        return runCatching {
            performRenameUpdate(uri, newTitle, newDisplayName)
        }.getOrDefault(false)
    }

    private fun performRenameUpdate(uri: Uri, newTitle: String, newDisplayName: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, newDisplayName)
            put(MediaStore.Video.Media.TITLE, newTitle)
        }
        return context.contentResolver.update(uri, values, null, null) > 0
    }

    private fun requestMediaStoreDeleteR(videos: List<Video>): VideoDeleteOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return VideoDeleteOutcome.Failed
        return runCatching {
            val uris = videos.mapNotNull { resolveVideoUri(it) }
            if (uris.size != videos.size) return VideoDeleteOutcome.Failed
            val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
            VideoDeleteOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                targetVideos = videos,
                retryDeleteAfterConsent = false
            )
        }.getOrElse {
            VideoDeleteOutcome.Failed
        }
    }

    private fun attemptDeleteApi29(
        videos: List<Video>,
        alreadyDeletedIds: List<Long>
    ): VideoDeleteOutcome {
        val deletedIds = alreadyDeletedIds.toMutableList()
        videos.forEachIndexed { index, video ->
            val uri = resolveVideoUri(video) ?: return@forEachIndexed
            try {
                val rows = context.contentResolver.delete(uri, null, null)
                if (rows > 0) {
                    deletedIds.add(video.id)
                }
            } catch (securityException: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    securityException is RecoverableSecurityException
                ) {
                    return VideoDeleteOutcome.RequiresUserConsent(
                        intentSender = securityException.userAction.actionIntent.intentSender,
                        targetVideos = listOf(video),
                        retryDeleteAfterConsent = true,
                        remainingVideos = videos.drop(index + 1),
                        alreadyDeletedIds = deletedIds
                    )
                }
            } catch (_: Exception) {
                // Continue deleting other selected items if possible
            }
        }
        return if (deletedIds.isNotEmpty()) {
            VideoDeleteOutcome.Deleted(deletedIds)
        } else {
            VideoDeleteOutcome.Failed
        }
    }

    private fun attemptDeleteLegacy(videos: List<Video>): VideoDeleteOutcome {
        if (!hasLegacyWritePermission()) {
            return VideoDeleteOutcome.RequiresWritePermission(videos)
        }
        val deletedIds = mutableListOf<Long>()
        videos.forEach { video ->
            val uri = resolveVideoUri(video) ?: return@forEach
            runCatching {
                val rows = context.contentResolver.delete(uri, null, null)
                if (rows > 0) {
                    deletedIds.add(video.id)
                }
            }
        }
        return if (deletedIds.isNotEmpty()) {
            VideoDeleteOutcome.Deleted(deletedIds)
        } else {
            VideoDeleteOutcome.Failed
        }
    }

    private fun requestMediaStoreWriteR(
        video: Video,
        uri: Uri,
        newTitle: String,
        newDisplayName: String
    ): VideoRenameOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return VideoRenameOutcome.Failed
        return runCatching {
            val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
            VideoRenameOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                video = video,
                newTitle = newTitle,
                newDisplayName = newDisplayName
            )
        }.getOrElse {
            VideoRenameOutcome.Failed
        }
    }

    private fun attemptRenameApi29(
        video: Video,
        uri: Uri,
        newTitle: String,
        newDisplayName: String
    ): VideoRenameOutcome {
        return try {
            if (performRenameUpdate(uri, newTitle, newDisplayName)) {
                VideoRenameOutcome.Renamed(newTitle, newDisplayName)
            } else {
                VideoRenameOutcome.Failed
            }
        } catch (securityException: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                securityException is RecoverableSecurityException
            ) {
                VideoRenameOutcome.RequiresUserConsent(
                    intentSender = securityException.userAction.actionIntent.intentSender,
                    video = video,
                    newTitle = newTitle,
                    newDisplayName = newDisplayName
                )
            } else {
                VideoRenameOutcome.Failed
            }
        } catch (_: Exception) {
            VideoRenameOutcome.Failed
        }
    }

    private fun attemptRenameLegacy(
        video: Video,
        uri: Uri,
        newTitle: String,
        newDisplayName: String
    ): VideoRenameOutcome {
        if (!hasLegacyWritePermission()) {
            return VideoRenameOutcome.RequiresWritePermission(video, newTitle, newDisplayName)
        }
        return runCatching {
            if (performRenameUpdate(uri, newTitle, newDisplayName)) {
                VideoRenameOutcome.Renamed(newTitle, newDisplayName)
            } else {
                VideoRenameOutcome.Failed
            }
        }.getOrElse {
            VideoRenameOutcome.Failed
        }
    }
}

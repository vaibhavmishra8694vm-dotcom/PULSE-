package com.vgm.player.data.scanner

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
import com.vgm.player.domain.model.Video
import java.io.File

sealed interface VideoDeleteOutcome {
    data class Deleted(val deletedVideoIds: List<Long>) : VideoDeleteOutcome
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val targetVideos: List<Video>,
        val retryDeleteAfterConsent: Boolean,
        val remainingVideos: List<Video> = emptyList(),
        val alreadyDeletedIds: List<Long> = emptyList()
    ) : VideoDeleteOutcome
    data class RequiresWritePermission(val targetVideos: List<Video>) : VideoDeleteOutcome
    data object Failed : VideoDeleteOutcome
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

    fun resolveVideoUri(video: Video): Uri {
        val parsed = runCatching { Uri.parse(video.contentUri) }.getOrNull()
        return if (parsed != null && parsed.scheme == ContentResolver.SCHEME_CONTENT) {
            parsed
        } else {
            ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video.id)
        }
    }

    fun hasLegacyWritePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildRenamedValues(originalDisplayName: String, rawNewName: String): Pair<String, String>? {
        val sanitized = rawNewName.trim().replace('/', '_').replace('\\', '_')
        if (sanitized.isBlank()) return null

        val originalExt = originalDisplayName.substringAfterLast('.', missingDelimiterValue = "")
        val hasExtension = sanitized.contains('.') && sanitized.substringAfterLast('.').isNotBlank()
        val finalDisplayName = if (hasExtension || originalExt.isBlank()) {
            sanitized
        } else {
            "$sanitized.$originalExt"
        }
        val finalTitle = finalDisplayName.substringBeforeLast('.').ifBlank { finalDisplayName }
        return finalTitle to finalDisplayName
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
        val deleted = runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)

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
        val uri = resolveVideoUri(video)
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
        val uri = resolveVideoUri(video)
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
            val uris = videos.map { resolveVideoUri(it) }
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
            val uri = resolveVideoUri(video)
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
            val uri = resolveVideoUri(video)
            runCatching {
                val rows = context.contentResolver.delete(uri, null, null)
                if (rows > 0) {
                    if (!video.filePath.isNullOrBlank()) {
                        runCatching {
                            val file = File(video.filePath)
                            if (file.exists()) file.delete()
                        }
                    }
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

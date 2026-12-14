package com.pulse.player.data.scanner

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.pulse.player.domain.model.Song

sealed interface DeleteAudioOutcome {
    data object Deleted : DeleteAudioOutcome
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val retryDeleteAfterConsent: Boolean
    ) : DeleteAudioOutcome
    data object RequiresWritePermission : DeleteAudioOutcome
    data object Failed : DeleteAudioOutcome
}

/**
 * Deletes local audio files safely across Android API levels:
 * - Android 11+ (API 30+): MediaStore.createDeleteRequest() system consent dialog
 * - Android 10 (API 29): ContentResolver.delete(), catching RecoverableSecurityException
 *   to launch its userAction IntentSender and retry after approval
 * - Android 8-9 (API 26-28): ContentResolver.delete() guarded by WRITE_EXTERNAL_STORAGE
 */
class DeviceAudioDeleter(
    private val context: Context,
    private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT }
) {

    fun resolveMediaUri(song: Song): Uri? {
        if (song.id <= 0L) return null
        val raw = song.contentUri.trim()
        if (raw.isEmpty()) {
            return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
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

    fun attemptDelete(song: Song): DeleteAudioOutcome {
        val uri = resolveMediaUri(song) ?: return DeleteAudioOutcome.Failed
        val sdkInt = sdkIntProvider()
        return when {
            sdkInt >= Build.VERSION_CODES.R -> requestMediaStoreDeleteR(uri)
            sdkInt == Build.VERSION_CODES.Q -> attemptDeleteApi29(uri)
            else -> attemptDeleteLegacy(uri)
        }
    }

    /**
     * Used on Android 10 (API 29) after the user approves the RecoverableSecurityException dialog.
     */
    fun retryDeleteAfterConsent(song: Song): Boolean {
        val uri = resolveMediaUri(song) ?: return false
        return runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }

    private fun requestMediaStoreDeleteR(uri: Uri): DeleteAudioOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return DeleteAudioOutcome.Failed
        return runCatching {
            val pendingIntent = MediaStore.createDeleteRequest(
                context.contentResolver,
                listOf(uri)
            )
            DeleteAudioOutcome.RequiresUserConsent(
                intentSender = pendingIntent.intentSender,
                retryDeleteAfterConsent = false
            )
        }.getOrElse {
            DeleteAudioOutcome.Failed
        }
    }

    private fun attemptDeleteApi29(uri: Uri): DeleteAudioOutcome {
        return try {
            val deletedRows = context.contentResolver.delete(uri, null, null)
            if (deletedRows > 0) {
                DeleteAudioOutcome.Deleted
            } else {
                DeleteAudioOutcome.Failed
            }
        } catch (securityException: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                securityException is RecoverableSecurityException
            ) {
                DeleteAudioOutcome.RequiresUserConsent(
                    intentSender = securityException.userAction.actionIntent.intentSender,
                    retryDeleteAfterConsent = true
                )
            } else {
                DeleteAudioOutcome.Failed
            }
        } catch (_: Exception) {
            DeleteAudioOutcome.Failed
        }
    }

    private fun attemptDeleteLegacy(uri: Uri): DeleteAudioOutcome {
        if (!hasLegacyWritePermission()) {
            return DeleteAudioOutcome.RequiresWritePermission
        }
        return runCatching {
            val deletedRows = context.contentResolver.delete(uri, null, null)
            if (deletedRows > 0) {
                DeleteAudioOutcome.Deleted
            } else {
                DeleteAudioOutcome.Failed
            }
        }.getOrElse {
            DeleteAudioOutcome.Failed
        }
    }
}

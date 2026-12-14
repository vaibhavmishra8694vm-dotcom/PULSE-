package com.pulse.player.ui.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class VideoAccessLevel {
    NONE,
    PARTIAL,
    FULL
}

object VideoPermissionHelper {

    /**
     * Returns the single primary video permission string for legacy callers.
     */
    fun getRequiredVideoPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    /**
     * Returns all permissions to request for video access on the current Android version.
     * On Android 14+ (API 34+), requests READ_MEDIA_VIDEO alongside
     * READ_MEDIA_VISUAL_USER_SELECTED so partial access is detected gracefully.
     */
    fun getRequiredVideoPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    /**
     * Returns whether the app currently has full, partial (Android 14+ selected media),
     * or no video access.
     */
    fun getVideoAccessLevel(context: Context): VideoAccessLevel {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val fullGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            if (fullGranted) return VideoAccessLevel.FULL

            val partialGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
            return if (partialGranted) VideoAccessLevel.PARTIAL else VideoAccessLevel.NONE
        }
        val permission = getRequiredVideoPermission()
        val granted = ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        return if (granted) VideoAccessLevel.FULL else VideoAccessLevel.NONE
    }

    /**
     * Checks whether full or partial video access permission is currently granted.
     */
    fun hasVideoPermission(context: Context): Boolean {
        return getVideoAccessLevel(context) != VideoAccessLevel.NONE
    }
}

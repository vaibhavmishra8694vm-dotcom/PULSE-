package com.vgm.player.ui.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object VideoPermissionHelper {

    /**
     * Returns READ_MEDIA_VIDEO on Android 13 (API 33) and higher,
     * or READ_EXTERNAL_STORAGE on Android 12L (API 32) and lower.
     */
    fun getRequiredVideoPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    /**
     * Checks whether the required video access permission is currently granted.
     */
    fun hasVideoPermission(context: Context): Boolean {
        val permission = getRequiredVideoPermission()
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }
}

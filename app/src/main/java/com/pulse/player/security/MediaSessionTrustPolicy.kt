package com.pulse.player.security

/**
 * Pure access-control decision helper for Media3 MediaSessionService connections.
 *
 * Only allows the app's own process (`callerPackage == ownPackage`) and system-trusted
 * controllers (SystemUI notification shade, Bluetooth/AVRCP, Android Auto, Wear OS, etc.
 * where `controllerInfo.isTrusted == true`). Untrusted third-party apps are denied.
 */
object MediaSessionTrustPolicy {

    fun isTrustedController(
        callerPackage: String?,
        ownPackage: String,
        isSystemTrusted: Boolean
    ): Boolean {
        if (isSystemTrusted) return true
        return !callerPackage.isNullOrBlank() && callerPackage == ownPackage
    }
}

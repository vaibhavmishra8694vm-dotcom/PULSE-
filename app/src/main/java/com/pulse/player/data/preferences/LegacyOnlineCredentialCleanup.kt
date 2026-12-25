package com.pulse.player.data.preferences

import android.content.Context
import com.pulse.player.security.runCatchingCancellable
import java.io.File
import java.security.KeyStore

/**
 * One-time cleanup for legacy online catalog API credentials from earlier versions of Pulse.
 *
 * Deletes only the retired DataStore file (and backup/temp siblings) plus the Android Keystore
 * key alias used to encrypt it. User media files and playback databases are never touched.
 */
object LegacyOnlineCredentialCleanup {
    private const val CLEANUP_PREFS = "pulse_legacy_cleanup"
    private const val KEY_ONLINE_CREDENTIALS_REMOVED = "online_api_credentials_removed_v1"
    private const val LEGACY_DATASTORE_BASE = "pulse_online_api_credentials.preferences_pb"
    private const val LEGACY_KEYSTORE_ALIAS = "pulse_online_api_key_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    fun runOnceIfNeeded(context: Context) {
        val prefs = context.getSharedPreferences(CLEANUP_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ONLINE_CREDENTIALS_REMOVED, false)) return

        val filesDeleted = deleteLegacyCredentialFiles(context)
        val keyDeleted = deleteLegacyKeystoreEntry()

        if (filesDeleted && keyDeleted) {
            prefs.edit().putBoolean(KEY_ONLINE_CREDENTIALS_REMOVED, true).apply()
        }
    }

    private fun deleteLegacyCredentialFiles(context: Context): Boolean {
        val datastoreDir = File(context.filesDir, "datastore")
        if (!datastoreDir.exists()) return true

        val targets = listOf(
            File(datastoreDir, LEGACY_DATASTORE_BASE),
            File(datastoreDir, "$LEGACY_DATASTORE_BASE.bak"),
            File(datastoreDir, "$LEGACY_DATASTORE_BASE.tmp"),
            File(datastoreDir, "$LEGACY_DATASTORE_BASE.lock"),
        )
        var allSucceeded = true
        for (target in targets) {
            if (target.exists()) {
                val deleted = runCatchingCancellable { target.delete() }.getOrDefault(false)
                if (!deleted && target.exists()) {
                    allSucceeded = false
                }
            }
        }
        return allSucceeded
    }

    private fun deleteLegacyKeystoreEntry(): Boolean {
        return runCatchingCancellable {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            if (keyStore.containsAlias(LEGACY_KEYSTORE_ALIAS)) {
                keyStore.deleteEntry(LEGACY_KEYSTORE_ALIAS)
            }
            true
        }.getOrDefault(false)
    }
}

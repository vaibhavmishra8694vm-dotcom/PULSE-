package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulse.player.BuildConfig
import com.pulse.player.domain.model.ApiKeyValidationError
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.SaveApiKeyResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

internal val Context.onlineApiKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulse_online_api_credentials"
)

/**
 * Optional build-time default key lookup. Defaults to BuildConfig fields which remain empty
 * unless explicitly supplied via build environment/Gradle properties.
 */
fun interface OnlineApiBuildDefaults {
    fun defaultKeyFor(source: OnlineAudioSource): String?

    companion object {
        val BuildConfigDefaults = OnlineApiBuildDefaults { source ->
            when (source) {
                OnlineAudioSource.JAMENDO -> BuildConfig.JAMENDO_CLIENT_ID.trim().ifBlank { null }
                OnlineAudioSource.AUDIUS -> BuildConfig.AUDIUS_API_KEY.trim().ifBlank { null }
            }
        }
    }
}

class DataStoreOnlineApiKeyRepository(
    private val dataStore: DataStore<Preferences>,
    private val cipher: OnlineApiKeyCipher = AndroidKeystoreApiKeyCipher(),
    private val buildDefaults: OnlineApiBuildDefaults = OnlineApiBuildDefaults.BuildConfigDefaults
) : OnlineApiKeyRepository {

    constructor(
        context: Context,
        cipher: OnlineApiKeyCipher = AndroidKeystoreApiKeyCipher(),
        buildDefaults: OnlineApiBuildDefaults = OnlineApiBuildDefaults.BuildConfigDefaults
    ) : this(
        dataStore = context.applicationContext.onlineApiKeyDataStore,
        cipher = cipher,
        buildDefaults = buildDefaults
    )

    private object Keys {
        val JAMENDO_API_KEY = stringPreferencesKey("jamendo_api_key_encrypted")
        val AUDIUS_API_KEY = stringPreferencesKey("audius_api_key_encrypted")

        fun keyFor(source: OnlineAudioSource): Preferences.Key<String> = when (source) {
            OnlineAudioSource.JAMENDO -> JAMENDO_API_KEY
            OnlineAudioSource.AUDIUS -> AUDIUS_API_KEY
        }
    }

    override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                OnlineAudioSource.entries.associateWith { source ->
                    val encodedUserKey = prefs[Keys.keyFor(source)]
                    val decryptedUserKey = encodedUserKey
                        ?.let { cipher.decrypt(it) }
                        ?.trim()
                        ?.ifBlank { null }
                    val buildKey = buildDefaults.defaultKeyFor(source)?.trim()?.ifBlank { null }
                    OnlineProviderConfigState(
                        source = source,
                        hasUserApiKey = decryptedUserKey != null,
                        hasBuildDefaultKey = buildKey != null,
                        maskedKeyPreview = decryptedUserKey?.let(::maskApiKey)
                    )
                }
            }

    override suspend fun getEffectiveApiKey(source: OnlineAudioSource): String? {
        val prefs = runCatching { dataStore.data.first() }.getOrElse { emptyPreferences() }
        val userKey = prefs[Keys.keyFor(source)]
            ?.let { cipher.decrypt(it) }
            ?.trim()
            ?.ifBlank { null }
        if (userKey != null) return userKey
        return buildDefaults.defaultKeyFor(source)?.trim()?.ifBlank { null }
    }

    override suspend fun saveApiKey(source: OnlineAudioSource, rawKey: String): SaveApiKeyResult {
        val trimmed = rawKey.trim()
        val validationError = validateApiKeyInput(trimmed)
        if (validationError != null) {
            return SaveApiKeyResult.Invalid(validationError)
        }
        val encrypted = cipher.encrypt(trimmed)
        dataStore.edit { prefs ->
            prefs[Keys.keyFor(source)] = encrypted
        }
        return SaveApiKeyResult.Saved
    }

    override suspend fun clearApiKey(source: OnlineAudioSource) {
        dataStore.edit { prefs ->
            prefs.remove(Keys.keyFor(source))
        }
    }

    companion object {
        const val MAX_API_KEY_LENGTH: Int = 256

        fun validateApiKeyInput(trimmedKey: String): ApiKeyValidationError? {
            if (trimmedKey.isEmpty()) return ApiKeyValidationError.EMPTY
            if (trimmedKey.length > MAX_API_KEY_LENGTH) return ApiKeyValidationError.TOO_LONG
            if (trimmedKey.any { it.isWhitespace() }) return ApiKeyValidationError.CONTAINS_WHITESPACE
            if (trimmedKey.any { Character.isISOControl(it) || it.code < 0x21 || it.code > 0x7E }) {
                return ApiKeyValidationError.CONTAINS_INVALID_CHARACTERS
            }
            return null
        }

        fun maskApiKey(key: String): String {
            val cleaned = key.trim()
            return if (cleaned.length >= 6) {
                "••••${cleaned.takeLast(4)}"
            } else {
                "••••"
            }
        }
    }
}

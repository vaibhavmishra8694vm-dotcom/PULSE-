package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulse.player.BuildConfig
import com.pulse.player.data.online.OnlineCatalogUrlHelper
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
import java.net.URI

internal val Context.onlineApiKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulse_online_api_credentials"
)

/**
 * Optional build-time default credential / endpoint lookup. Defaults to BuildConfig fields
 * which remain empty unless explicitly supplied via build environment/Gradle properties.
 */
fun interface OnlineApiBuildDefaults {
    fun defaultKeyFor(source: OnlineAudioSource): String?

    companion object {
        val BuildConfigDefaults = OnlineApiBuildDefaults { source ->
            when (source) {
                OnlineAudioSource.JAMENDO -> BuildConfig.JAMENDO_CLIENT_ID.trim().ifBlank { null }
                OnlineAudioSource.JIOSAAVN -> OnlineCatalogUrlHelper.validateCatalogBaseUrl(
                    BuildConfig.JIOSAAVN_BASE_URL
                )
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
        val JIOSAAVN_BASE_URL = stringPreferencesKey("jiosaavn_base_url_encrypted")

        fun keyFor(source: OnlineAudioSource): Preferences.Key<String> = when (source) {
            OnlineAudioSource.JAMENDO -> JAMENDO_API_KEY
            OnlineAudioSource.JIOSAAVN -> JIOSAAVN_BASE_URL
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
                    val encodedUserValue = prefs[Keys.keyFor(source)]
                    val decryptedUserValue = encodedUserValue
                        ?.let { cipher.decrypt(it) }
                        ?.trim()
                        ?.ifBlank { null }
                        ?.let { raw ->
                            if (source.usesBaseUrlConfig) {
                                OnlineCatalogUrlHelper.validateCatalogBaseUrl(raw)
                            } else {
                                raw
                            }
                        }
                    val buildValue = buildDefaults.defaultKeyFor(source)
                        ?.trim()
                        ?.ifBlank { null }
                        ?.let { raw ->
                            if (source.usesBaseUrlConfig) {
                                OnlineCatalogUrlHelper.validateCatalogBaseUrl(raw)
                            } else {
                                raw
                            }
                        }
                    val preview = when {
                        decryptedUserValue == null -> null
                        source.usesBaseUrlConfig -> decryptedUserValue.removePrefix("https://")
                        else -> maskApiKey(decryptedUserValue)
                    }
                    OnlineProviderConfigState(
                        source = source,
                        hasUserApiKey = decryptedUserValue != null,
                        hasBuildDefaultKey = buildValue != null,
                        maskedKeyPreview = preview,
                        savedBaseUrl = if (source.usesBaseUrlConfig) decryptedUserValue else null
                    )
                }
            }

    override suspend fun getEffectiveApiKey(source: OnlineAudioSource): String? {
        val prefs = runCatching { dataStore.data.first() }.getOrElse { emptyPreferences() }
        val userValue = prefs[Keys.keyFor(source)]
            ?.let { cipher.decrypt(it) }
            ?.trim()
            ?.ifBlank { null }
            ?.let { raw ->
                if (source.usesBaseUrlConfig) {
                    OnlineCatalogUrlHelper.validateCatalogBaseUrl(raw)
                } else {
                    raw
                }
            }
        if (userValue != null) return userValue
        val buildValue = buildDefaults.defaultKeyFor(source)?.trim()?.ifBlank { null } ?: return null
        return if (source.usesBaseUrlConfig) {
            OnlineCatalogUrlHelper.validateCatalogBaseUrl(buildValue)
        } else {
            buildValue
        }
    }

    override suspend fun saveApiKey(source: OnlineAudioSource, rawKey: String): SaveApiKeyResult {
        val trimmed = rawKey.trim()
        val normalizedToSave: String = if (source.usesBaseUrlConfig) {
            val urlError = validateBaseUrlInput(trimmed)
            if (urlError != null) {
                return SaveApiKeyResult.Invalid(urlError)
            }
            OnlineCatalogUrlHelper.validateCatalogBaseUrl(trimmed)
                ?: return SaveApiKeyResult.Invalid(ApiKeyValidationError.INVALID_BASE_URL)
        } else {
            val validationError = validateApiKeyInput(trimmed)
            if (validationError != null) {
                return SaveApiKeyResult.Invalid(validationError)
            }
            trimmed
        }

        val encrypted = cipher.encrypt(normalizedToSave)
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

        fun validateBaseUrlInput(trimmedUrl: String): ApiKeyValidationError? {
            if (trimmedUrl.isEmpty()) return ApiKeyValidationError.EMPTY
            if (trimmedUrl.length > MAX_API_KEY_LENGTH) return ApiKeyValidationError.TOO_LONG
            if (trimmedUrl.any { it.isWhitespace() }) return ApiKeyValidationError.CONTAINS_WHITESPACE
            if (trimmedUrl.any { Character.isISOControl(it) || it.code < 0x21 || it.code > 0x7E }) {
                return ApiKeyValidationError.CONTAINS_INVALID_CHARACTERS
            }
            val httpsValidated = OnlineCatalogUrlHelper.validateHttpsUrl(trimmedUrl)
                ?: return ApiKeyValidationError.INVALID_BASE_URL
            val uri = runCatching { URI(httpsValidated) }.getOrNull()
                ?: return ApiKeyValidationError.INVALID_BASE_URL
            if (!uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) {
                return ApiKeyValidationError.INVALID_BASE_URL
            }
            val host = uri.host?.trim().orEmpty()
            if (host.isEmpty() || OnlineCatalogUrlHelper.isBlockedPrivateOrLoopbackHost(host)) {
                return ApiKeyValidationError.UNSAFE_HOST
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

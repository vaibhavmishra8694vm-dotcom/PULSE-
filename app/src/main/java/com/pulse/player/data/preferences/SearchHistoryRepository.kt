package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.IOException

interface SearchHistoryRepository {
    val recentSearches: Flow<List<String>>
    suspend fun addSearchQuery(query: String)
    suspend fun removeSearchQuery(query: String)
    suspend fun clearSearchHistory()
}

class DataStoreSearchHistoryRepository(
    private val context: Context
) : SearchHistoryRepository {

    private object Keys {
        val RECENT_SEARCHES = stringPreferencesKey("recent_search_queries_json")
    }

    override val recentSearches: Flow<List<String>> = context.pulseDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodeQueries(prefs[Keys.RECENT_SEARCHES])
        }

    override suspend fun addSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        context.pulseDataStore.edit { prefs ->
            val current = decodeQueries(prefs[Keys.RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(cleaned, ignoreCase = true) }
            current.add(0, cleaned)
            val trimmedList = current.take(MAX_RECENT_QUERIES)
            prefs[Keys.RECENT_SEARCHES] = encodeQueries(trimmedList)
        }
    }

    override suspend fun removeSearchQuery(query: String) {
        context.pulseDataStore.edit { prefs ->
            val current = decodeQueries(prefs[Keys.RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(query, ignoreCase = true) }
            prefs[Keys.RECENT_SEARCHES] = encodeQueries(current)
        }
    }

    override suspend fun clearSearchHistory() {
        context.pulseDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_SEARCHES)
        }
    }

    private fun decodeQueries(rawJson: String?): List<String> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeQueries(queries: List<String>): String {
        val array = JSONArray()
        queries.forEach { array.put(it) }
        return array.toString()
    }

    private companion object {
        const val MAX_RECENT_QUERIES = 10
    }
}

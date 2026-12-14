package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulse.player.domain.model.SortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

internal val Context.pulseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulse_player_preferences"
)

interface SortPreferencesRepository {
    val sortOption: Flow<SortOption>
    suspend fun setSortOption(sortOption: SortOption)
    suspend fun resetToDefault() {}
}

class DataStoreSortPreferencesRepository(
    private val context: Context
) : SortPreferencesRepository {

    private object Keys {
        val SORT_OPTION = stringPreferencesKey("library_sort_option")
    }

    override val sortOption: Flow<SortOption> = context.pulseDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            val rawName = preferences[Keys.SORT_OPTION]
            SortOption.entries.firstOrNull { it.name == rawName } ?: SortOption.TITLE_ASC
        }

    override suspend fun setSortOption(sortOption: SortOption) {
        context.pulseDataStore.edit { preferences ->
            preferences[Keys.SORT_OPTION] = sortOption.name
        }
    }

    override suspend fun resetToDefault() {
        context.pulseDataStore.edit { preferences ->
            preferences.remove(Keys.SORT_OPTION)
        }
    }
}

package com.vidbay.player.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vidbay.player.data.model.AspectRatioMode
import com.vidbay.player.data.model.SortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.vidbayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vidbay_preferences"
)

data class UserPreferences(
    val sortOption: SortOption = SortOption.DATE_DESC,
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT
)

class UserPreferencesRepository(context: Context) {

    private val dataStore: DataStore<Preferences> = context.applicationContext.vidbayDataStore

    val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                sortOption = SortOption.fromKey(prefs[KEY_SORT_OPTION]),
                defaultPlaybackSpeed = (prefs[KEY_PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
                defaultAspectRatio = AspectRatioMode.fromKey(prefs[KEY_ASPECT_RATIO])
            )
        }

    suspend fun setSortOption(option: SortOption) {
        dataStore.edit { prefs ->
            prefs[KEY_SORT_OPTION] = option.key
        }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun setDefaultAspectRatio(mode: AspectRatioMode) {
        dataStore.edit { prefs ->
            prefs[KEY_ASPECT_RATIO] = mode.key
        }
    }

    companion object {
        private val KEY_SORT_OPTION = stringPreferencesKey("sort_option")
        private val KEY_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        private val KEY_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
    }
}

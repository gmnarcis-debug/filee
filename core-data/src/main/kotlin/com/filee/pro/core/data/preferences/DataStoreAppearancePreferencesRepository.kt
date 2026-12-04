package com.filee.pro.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.filee.pro.core.domain.preferences.AppearancePreferences
import com.filee.pro.core.domain.preferences.AppearancePreferencesRepository
import com.filee.pro.core.domain.preferences.AppearanceThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.fileeAppearanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "filee_appearance_preferences"
)

class DataStoreAppearancePreferencesRepository(
    private val dataStore: DataStore<Preferences>
) : AppearancePreferencesRepository {

    constructor(context: Context) : this(context.applicationContext.fileeAppearanceDataStore)

    override val preferences: Flow<AppearancePreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val modeName = prefs[KEY_THEME_MODE]
            val themeMode = AppearanceThemeMode.entries.firstOrNull { it.name == modeName }
                ?: AppearanceThemeMode.SYSTEM
            val useDynamicColor = prefs[KEY_USE_DYNAMIC_COLOR] ?: false
            AppearancePreferences(
                themeMode = themeMode,
                useDynamicColor = useDynamicColor
            )
        }

    override suspend fun setThemeMode(mode: AppearanceThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    override suspend fun setUseDynamicColor(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_DYNAMIC_COLOR] = enabled
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
    }
}

package com.filee.pro.core.domain.preferences

import kotlinx.coroutines.flow.Flow

enum class AppearanceThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class AppearancePreferences(
    val themeMode: AppearanceThemeMode = AppearanceThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false
)

interface AppearancePreferencesRepository {
    val preferences: Flow<AppearancePreferences>
    suspend fun setThemeMode(mode: AppearanceThemeMode)
    suspend fun setUseDynamicColor(enabled: Boolean)
}

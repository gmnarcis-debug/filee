package com.filee.pro

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.filee.pro.core.data.preferences.DataStoreAppearancePreferencesRepository
import com.filee.pro.core.domain.preferences.AppearancePreferences
import com.filee.pro.core.domain.preferences.AppearancePreferencesRepository
import com.filee.pro.core.domain.preferences.AppearanceThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    application: Application,
    private val repository: AppearancePreferencesRepository
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(
        application = application,
        repository = DataStoreAppearancePreferencesRepository(application)
    )

    val appearancePreferences: StateFlow<AppearancePreferences> = repository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppearancePreferences()
        )

    fun updateThemeMode(mode: AppearanceThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUseDynamicColor(enabled)
        }
    }
}

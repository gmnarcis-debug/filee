package com.filee.pro.core.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.filee.pro.core.domain.preferences.AppearancePreferences
import com.filee.pro.core.domain.preferences.AppearanceThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36])
class DataStoreAppearancePreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists themeMode and useDynamicColor across repository restarts`() = runTest {
        val prefsFile = tempFolder.newFile("appearance_test.preferences_pb")

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = DataStoreAppearancePreferencesRepository(ds1)

        assertEquals(
            AppearancePreferences(AppearanceThemeMode.SYSTEM, useDynamicColor = false),
            repo1.preferences.first()
        )

        repo1.setThemeMode(AppearanceThemeMode.DARK)
        repo1.setUseDynamicColor(true)
        assertEquals(
            AppearancePreferences(AppearanceThemeMode.DARK, useDynamicColor = true),
            repo1.preferences.first()
        )
        scope1.cancel()

        // Simulate app restart with a fresh DataStore instance backed by the same file
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = DataStoreAppearancePreferencesRepository(ds2)

        assertEquals(
            AppearancePreferences(AppearanceThemeMode.DARK, useDynamicColor = true),
            repo2.preferences.first()
        )
        scope2.cancel()
    }
}

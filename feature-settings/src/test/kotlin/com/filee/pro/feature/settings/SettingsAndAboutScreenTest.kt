package com.filee.pro.feature.settings

import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.filee.pro.core.common.config.AppIdentityConfig
import com.filee.pro.core.common.config.MyketConfig
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34, 36])
class SettingsAndAboutScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun supportEmailIsNeverVisibleInUiText_andIntentUsesSendTo() {
        var launchedIntent: Intent? = null

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                SettingsScreen(
                    currentTheme = ThemePreference.LIGHT,
                    onThemeChange = {},
                    useDynamicColor = false,
                    onDynamicColorChange = {},
                    appVersionName = "1.0.0",
                    onBack = {},
                    onLaunchIntent = { intent ->
                        launchedIntent = intent
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("gmnarcis", substring = true, ignoreCase = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("@gmail.com", substring = true, ignoreCase = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithText(AppIdentityConfig.DEVELOPER_NAME_FA, substring = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithText(AppIdentityConfig.MANAGER_NAME_FA, substring = true)
            .assertCountEquals(0)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("about_identity_card"))
        composeRule.onNodeWithText(AppIdentityConfig.APP_DISPLAY_NAME_FA).assertIsDisplayed()
        composeRule.onNodeWithTag("about_version_fa").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("support_email_button"))
        composeRule.onNodeWithTag("support_email_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(launchedIntent)
        assertEquals(Intent.ACTION_SENDTO, launchedIntent?.action)
        assertTrue(launchedIntent?.dataString?.startsWith("mailto:gmnarcis@gmail.com") == true)
    }

    @Test
    fun developerAppsButtonOpensOfficialMyketDeveloperUrl() {
        var launchedIntent: Intent? = null

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.SYSTEM, dynamicColor = false) {
                SettingsScreen(
                    currentTheme = ThemePreference.SYSTEM,
                    onThemeChange = {},
                    useDynamicColor = false,
                    onDynamicColorChange = {},
                    appVersionName = "1.0.0",
                    onBack = {},
                    onLaunchIntent = { intent ->
                        launchedIntent = intent
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("myket_developer_apps_button"))
        composeRule.onNodeWithTag("myket_developer_apps_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(launchedIntent)
        assertEquals(Intent.ACTION_VIEW, launchedIntent?.action)
        assertEquals(MyketConfig.DEVELOPER_PAGE_URL, launchedIntent?.dataString)
    }

    @Test
    fun themeSelectorUpdatesPreferenceAndLicensesDialogShowsAttributions() {
        var selectedTheme = ThemePreference.SYSTEM

        composeRule.setContent {
            FileeTheme(themePreference = selectedTheme, dynamicColor = false) {
                SettingsScreen(
                    currentTheme = selectedTheme,
                    onThemeChange = { selectedTheme = it },
                    useDynamicColor = false,
                    onDynamicColorChange = {},
                    appVersionName = "1.0.0",
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("English", substring = true, ignoreCase = true)
            .assertCountEquals(0)

        composeRule.onNodeWithTag("theme_option_dark").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemePreference.DARK, selectedTheme)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("open_source_licenses_button"))
        composeRule.onNodeWithTag("open_source_licenses_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("licenses_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("SIL OFL 1.1", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("licenses_close_button").performClick()
        composeRule.waitForIdle()
    }
}

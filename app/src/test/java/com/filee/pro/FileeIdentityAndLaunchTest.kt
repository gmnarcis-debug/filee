package com.filee.pro

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.common.config.AppIdentityConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34, 36])
class FileeIdentityAndLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun applicationIdentityMatchesLockedManifestAndGradleContract() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("red.line.filee", BuildConfig.APPLICATION_ID)
        assertEquals("red.line.filee", context.packageName)
        assertEquals("فیلو پرو", context.getString(R.string.app_name))
    }

    @Test
    fun splashLasts3000MsAndTransitionsToHomeThenSettingsAndSyncsSystemBars() {
        composeRule.mainClock.autoAdvance = false
        val recordedDarkBars = mutableListOf<Boolean>()

        composeRule.setContent {
            FileeAppRoot(
                appVersionName = "1.0.0",
                onExitApp = {},
                onSystemBarDarkThemeChanged = { recordedDarkBars.add(it) },
                reduceMotionOverride = false
            )
        }

        composeRule.onNodeWithTag("splash_overlay").assertIsDisplayed()
        assertTrue(recordedDarkBars.firstOrNull() == true)

        // Just before 3000ms: splash should still be visible
        composeRule.mainClock.advanceTimeBy(2900L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("splash_overlay").assertCountEquals(1)

        // Past 3000ms: splash completes and HomeScreen is shown (without developer jargon)
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("splash_overlay").assertCountEquals(0)
        composeRule.onNodeWithTag("home_hero_banner").assertIsDisplayed()
        composeRule.onAllNodesWithText("Milestone", substring = true, ignoreCase = true)
            .assertCountEquals(0)

        // Restore normal Compose clock before UI navigation and LazyColumn scrolling
        composeRule.mainClock.autoAdvance = true

        // Navigate to Settings/About via visible top bar action and select Dark -> system bars sync to dark=true
        composeRule.onNodeWithTag("top_bar_settings_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_option_light").performClick()
        composeRule.waitForIdle()
        assertFalse(recordedDarkBars.last())

        composeRule.onNodeWithTag("theme_option_dark").performClick()
        composeRule.waitForIdle()
        assertTrue(recordedDarkBars.last())

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("about_identity_card"))
        composeRule.onNodeWithTag("about_identity_card").assertIsDisplayed()
        composeRule.onNodeWithText(AppIdentityConfig.APP_DISPLAY_NAME_FA).assertIsDisplayed()
        composeRule.onAllNodesWithText(AppIdentityConfig.DEVELOPER_NAME_FA, substring = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("gmnarcis", substring = true, ignoreCase = true)
            .assertCountEquals(0)
    }

    @Test
    fun splashRespectsReduceMotionAndCompletes3000MsWindow() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            FileeAppRoot(
                appVersionName = "1.0.0",
                onExitApp = {},
                reduceMotionOverride = true
            )
        }

        composeRule.onNodeWithTag("splash_overlay").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(2950L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("splash_overlay").assertCountEquals(1)

        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("splash_overlay").assertCountEquals(0)
        composeRule.onNodeWithTag("home_hero_banner").assertIsDisplayed()
    }

    @Test
    fun doubleBackExitRequiresSecondPressWithin2000MsAndResetsAfterTimeout() {
        composeRule.mainClock.autoAdvance = false
        var fakeClockMs = 50_000L
        var exitCount = 0

        composeRule.setContent {
            FileeAppRoot(
                appVersionName = "1.0.0",
                onExitApp = { exitCount++ },
                timeProviderMs = { fakeClockMs },
                reduceMotionOverride = true
            )
        }

        // Advance past splash
        composeRule.mainClock.advanceTimeBy(3100L)
        composeRule.waitForIdle()

        // First back press shows Persian hint and does NOT exit
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        assertEquals(0, exitCount)
        composeRule.onNodeWithText("برای خروج، یک بار دیگر دکمه بازگشت را بزنید").assertIsDisplayed()

        // Timeout > 2000ms resets armed state -> next back press re-arms without exiting
        fakeClockMs += 2100L
        composeRule.mainClock.advanceTimeBy(2100L)
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        assertEquals(0, exitCount)

        // Immediate second back within 2000ms exits
        fakeClockMs += 500L
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, exitCount)
    }
}

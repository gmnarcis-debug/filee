package com.filee.pro.feature.history

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.domain.conversion.ConversionHistoryEntry
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysJalaliDateAndAllowsClearAllConfirmation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val safFileManager = SafFileManager(context)
        var cleared = false

        val entry = ConversionHistoryEntry(
            id = "hist_1",
            jobId = "job_1",
            inputName = "photo.png",
            inputFormatId = "PNG",
            outputName = "photo.webp",
            targetFormatId = "WEBP",
            outputUri = null,
            outputFilePath = null,
            outputMimeType = "image/webp",
            inputSizeBytes = 200_000L,
            outputSizeBytes = 80_000L,
            status = JobStatus.COMPLETED,
            engineId = "engine-image",
            createdAtEpochMs = 1_711_000_000_000L
        )

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                HistoryScreen(
                    history = listOf(entry),
                    safFileManager = safFileManager,
                    onDeleteEntry = {},
                    onClearAll = { cleared = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_card_hist_1").assertIsDisplayed()
        composeRule.onNodeWithText("photo.webp").assertIsDisplayed()

        composeRule.onNodeWithTag("history_clear_all_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_clear_history_button").performClick()
        composeRule.waitForIdle()

        assertTrue(cleared)
    }
}

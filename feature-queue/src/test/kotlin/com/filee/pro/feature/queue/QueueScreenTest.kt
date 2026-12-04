package com.filee.pro.feature.queue

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.domain.conversion.ConversionJob
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class QueueScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysRunningAndFailedJobsWithCancelAndRetryActions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val safFileManager = SafFileManager(context)
        var cancelledId: String? = null
        var retriedId: String? = null

        val jobs = listOf(
            ConversionJob(
                id = "job_running",
                batchId = "batch_1",
                inputUris = listOf("content://sample/1"),
                inputName = "video.mp4",
                inputFormatId = "MP4",
                targetFormatId = "WAV",
                inputSizeBytes = 1024L,
                status = JobStatus.RUNNING,
                progressPercent = 45,
                stageFa = "در حال استخراج صدا...",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 2L
            ),
            ConversionJob(
                id = "job_failed",
                batchId = "batch_1",
                inputUris = listOf("content://sample/2"),
                inputName = "doc.pdf",
                inputFormatId = "PDF",
                targetFormatId = "PNG",
                inputSizeBytes = 2048L,
                status = JobStatus.FAILED,
                progressPercent = 0,
                errorMessageFa = "خطای نمونه در پردازش",
                createdAtEpochMs = 3L,
                updatedAtEpochMs = 4L
            )
        )

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                QueueScreen(
                    jobs = jobs,
                    safFileManager = safFileManager,
                    onCancelJob = { cancelledId = it },
                    onRetryJob = { retriedId = it },
                    onRemoveJob = {},
                    onClearCompleted = {},
                    onGoToConvert = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_job_card_job_running").assertIsDisplayed()
        composeRule.onNodeWithText("۴۵٪").assertIsDisplayed()
        composeRule.onNodeWithTag("queue_cancel_job_running")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) { cancelledId == "job_running" }
        assertEquals("job_running", cancelledId)

        composeRule.onNodeWithTag("queue_lazy_column")
            .performScrollToNode(hasTestTag("queue_job_card_job_failed"))
        composeRule.onNodeWithTag("queue_job_card_job_failed").assertIsDisplayed()
        composeRule.onNodeWithTag("queue_retry_job_failed")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) { retriedId == "job_failed" }
        assertEquals("job_failed", retriedId)
    }
}

package com.filee.pro.feature.convert

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.conversion.ConversionCoordinator
import com.filee.pro.core.domain.conversion.ConversionHistoryEntry
import com.filee.pro.core.domain.conversion.ConversionJob
import com.filee.pro.core.domain.conversion.ConversionQueueRepository
import com.filee.pro.core.domain.conversion.HistoryRepository
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.domain.conversion.RecentFilesRepository
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRegistry
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConvertScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun inspectsPreselectedFileDisplaysCompatibleTargetsAndOptionsPanel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val safFileManager = SafFileManager(context)
        val tempPng = File(context.cacheDir, "test_sample.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        }

        val queueRepo = object : ConversionQueueRepository {
            private val state = MutableStateFlow<List<ConversionJob>>(emptyList())
            override val jobs: Flow<List<ConversionJob>> = state
            override suspend fun getJob(jobId: String): ConversionJob? = state.value.firstOrNull { it.id == jobId }
            override suspend fun enqueueJobs(jobs: List<ConversionJob>) { state.value = jobs }
            override suspend fun updateProgress(jobId: String, status: JobStatus, progressPercent: Int, stageFa: String, engineId: String?) {}
            override suspend fun markCompleted(jobId: String, outputUri: String?, outputFilePath: String?, outputName: String, outputMimeType: String, outputSizeBytes: Long, stageFa: String, engineId: String) {}
            override suspend fun markFailed(jobId: String, errorMessageFa: String) {}
            override suspend fun markCancelled(jobId: String) {}
            override suspend fun retryJob(jobId: String) {}
            override suspend fun removeJob(jobId: String) {}
            override suspend fun clearCompleted() {}
        }
        val historyRepo = object : HistoryRepository {
            override val history: Flow<List<ConversionHistoryEntry>> = MutableStateFlow(emptyList())
            override suspend fun record(entry: ConversionHistoryEntry) {}
            override suspend fun deleteEntry(id: String) {}
            override suspend fun clearAll() {}
        }
        val recentRepo = object : RecentFilesRepository {
            override val recentFiles: Flow<List<RecentFileEntry>> = MutableStateFlow(emptyList())
            override suspend fun recordRecent(entry: RecentFileEntry) {}
            override suspend fun clearRecent() {}
        }
        val emptyRegistry = object : EngineRegistry {
            override fun allDescriptors(): List<EngineDescriptor> = emptyList()
            override fun engineById(engineId: String): ConversionEngine? = null
            override fun findEngine(input: FormatDescriptor, target: FormatDescriptor, options: ConversionOptions): ConversionEngine? = null
        }

        val coordinator = ConversionCoordinator(
            safFileManager = safFileManager,
            engineRegistry = emptyRegistry,
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                ConvertScreen(
                    safFileManager = safFileManager,
                    coordinator = coordinator,
                    preselectedUris = listOf(Uri.fromFile(tempPng)),
                    initialCategory = FormatCategory.IMAGE
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("test_sample.png").assertIsDisplayed()
        composeRule.onNodeWithTag("convert_lazy_column")
            .performScrollToNode(hasTestTag("target_format_chip_WEBP"))
        composeRule.onNodeWithTag("target_format_chip_WEBP").assertIsDisplayed()
        composeRule.onNodeWithTag("target_format_chip_WEBP").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("convert_lazy_column")
            .performScrollToNode(hasTestTag("convert_output_estimate_card"))
        composeRule.onNodeWithTag("convert_output_estimate_card").assertIsDisplayed()

        composeRule.onNodeWithTag("convert_lazy_column")
            .performScrollToNode(hasTestTag("start_conversion_button"))
        composeRule.onNodeWithTag("start_conversion_button").assertIsEnabled()
    }
}

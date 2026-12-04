package com.filee.pro.core.conversion

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.domain.conversion.ConversionHistoryEntry
import com.filee.pro.core.domain.conversion.ConversionJob
import com.filee.pro.core.domain.conversion.ConversionQueueRepository
import com.filee.pro.core.domain.conversion.HistoryRepository
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.domain.conversion.RecentFilesRepository
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRegistry
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.storage.SafFileManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConversionCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var saf: SafFileManager
    private lateinit var queueRepo: InMemoryQueueRepo
    private lateinit var historyRepo: InMemoryHistoryRepo
    private lateinit var recentRepo: InMemoryRecentRepo

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        saf = SafFileManager(context)
        queueRepo = InMemoryQueueRepo()
        historyRepo = InMemoryHistoryRepo()
        recentRepo = InMemoryRecentRepo()
    }

    @Test
    fun outputSizeEstimatorProducesSaneRanges() {
        val png = FormatRegistry.findById("PNG")!!
        val jpg = FormatRegistry.findById("JPG")!!
        val zip = FormatRegistry.findById("ZIP")!!

        val jpgEst = OutputSizeEstimator.estimate(
            inputs = listOf(png to 1_000_000L),
            targetFormat = jpg,
            options = ConversionOptions(quality = 75),
            combineIntoSingle = false
        )
        assertNotNull(jpgEst)
        assertTrue(jpgEst.minBytes < jpgEst.maxBytes)
        assertTrue(jpgEst.maxBytes < 1_000_000L)

        val archiveEst = OutputSizeEstimator.estimate(
            inputs = listOf(png to 500_000L, jpg to 500_000L),
            targetFormat = zip,
            options = ConversionOptions(compressionLevel = 9),
            combineIntoSingle = true
        )
        assertNotNull(archiveEst)
        assertTrue(archiveEst.minBytes >= 128L)
    }

    @Test
    fun coordinatorRejectsZeroByteOrCorruptOutputArtifacts() = runTest {
        val brokenEngine = object : ConversionEngine {
            override val descriptor = EngineDescriptor(
                id = EngineIds.PDF,
                nameFa = "تست خراب",
                descriptionFa = "",
                categories = listOf(FormatCategory.DOCUMENT),
                libraryName = "Test",
                libraryVersion = "1.0",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("PNG"),
                supportedOutputFormats = listOf("PDF")
            )

            override fun supports(
                input: FormatDescriptor,
                target: FormatDescriptor,
                options: ConversionOptions
            ): Boolean = input.id == "PNG" && target.id == "PDF"

            override suspend fun convert(
                request: ConversionRequest,
                onProgress: suspend (ConversionProgress) -> Unit
            ): ConversionResult {
                val out = File(request.outputDir, "${request.outputBaseName}.pdf")
                out.writeBytes(ByteArray(0)) // Empty broken PDF
                return ConversionResult.Success(
                    artifacts = listOf(
                        ConversionOutputArtifact(
                            file = out,
                            displayName = out.name,
                            format = request.targetFormat,
                            sizeBytes = 0L,
                            mimeType = request.targetFormat.primaryMimeType
                        )
                    ),
                    engineId = descriptor.id,
                    durationMs = 1L,
                    summaryFa = "broken"
                )
            }
        }

        val coordinator = ConversionCoordinator(
            safFileManager = saf,
            engineRegistry = SingleEngineRegistry(brokenEngine),
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1)
        val input = File(tempFolder.root, "sample.png").apply { writeBytes(pngHeader) }

        val jobs = coordinator.enqueueAndStart(
            uris = listOf(Uri.fromFile(input)),
            targetFormat = FormatRegistry.findById("PDF")!!
        )
        waitForTerminal(jobs.first().id)

        val job = queueRepo.getJob(jobs.first().id)!!
        assertEquals(JobStatus.FAILED, job.status)
        assertTrue(input.exists() && input.length() == pngHeader.size.toLong())
    }

    @Test
    fun coordinatorPreservesOriginalWhenPureSameFormatCompressionBloatsFile() = runTest {
        val bloatEngine = object : ConversionEngine {
            override val descriptor = EngineDescriptor(
                id = EngineIds.IMAGE,
                nameFa = "تست فشرده‌سازی",
                descriptionFa = "",
                categories = listOf(FormatCategory.IMAGE),
                libraryName = "Test",
                libraryVersion = "1.0",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("PNG"),
                supportedOutputFormats = listOf("PNG")
            )

            override fun supports(
                input: FormatDescriptor,
                target: FormatDescriptor,
                options: ConversionOptions
            ): Boolean = input.id == "PNG" && target.id == "PNG"

            override suspend fun convert(
                request: ConversionRequest,
                onProgress: suspend (ConversionProgress) -> Unit
            ): ConversionResult {
                val out = File(request.outputDir, "${request.outputBaseName}.png")
                val bloated = ByteArray(256)
                bloated[0] = 0x89.toByte(); bloated[1] = 0x50; bloated[2] = 0x4E; bloated[3] = 0x47
                out.writeBytes(bloated)
                return ConversionResult.Success(
                    artifacts = listOf(
                        ConversionOutputArtifact(
                            file = out,
                            displayName = out.name,
                            format = request.targetFormat,
                            sizeBytes = out.length(),
                            mimeType = request.targetFormat.primaryMimeType
                        )
                    ),
                    engineId = descriptor.id,
                    durationMs = 1L,
                    summaryFa = "تصویر ذخیره شد"
                )
            }
        }

        val coordinator = ConversionCoordinator(
            safFileManager = saf,
            engineRegistry = SingleEngineRegistry(bloatEngine),
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        val smallPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        val input = File(tempFolder.root, "tiny.png").apply { writeBytes(smallPng) }

        val jobs = coordinator.enqueueAndStart(
            uris = listOf(Uri.fromFile(input)),
            targetFormat = FormatRegistry.findById("PNG")!!
        )
        waitForTerminal(jobs.first().id)

        val job = queueRepo.getJob(jobs.first().id)!!
        assertEquals(JobStatus.COMPLETED, job.status)
        assertEquals(smallPng.size.toLong(), job.outputSizeBytes)
        assertTrue(job.stageFa.contains("فایل اصلی با حجم کمتر حفظ شد"))
    }

    private suspend fun waitForTerminal(jobId: String) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val status = queueRepo.getJob(jobId)?.status
            if (status == JobStatus.COMPLETED || status == JobStatus.FAILED || status == JobStatus.CANCELLED) return
            Thread.sleep(25L)
        }
    }

    private class SingleEngineRegistry(private val engine: ConversionEngine) : EngineRegistry {
        override fun allDescriptors(): List<EngineDescriptor> = listOf(engine.descriptor)
        override fun engineById(engineId: String): ConversionEngine? =
            engine.takeIf { it.descriptor.id == engineId }
        override fun findEngine(
            input: FormatDescriptor,
            target: FormatDescriptor,
            options: ConversionOptions
        ): ConversionEngine? = engine.takeIf { it.supports(input, target, options) }
    }

    private class InMemoryQueueRepo : ConversionQueueRepository {
        private val state = MutableStateFlow<List<ConversionJob>>(emptyList())
        override val jobs: Flow<List<ConversionJob>> = state

        override suspend fun getJob(jobId: String): ConversionJob? = state.value.firstOrNull { it.id == jobId }
        override suspend fun enqueueJobs(jobs: List<ConversionJob>) {
            state.value = state.value + jobs
        }
        override suspend fun updateProgress(
            jobId: String,
            status: JobStatus,
            progressPercent: Int,
            stageFa: String,
            engineId: String?
        ) {
            state.value = state.value.map {
                if (it.id == jobId && it.status != JobStatus.CANCELLED) {
                    it.copy(status = status, progressPercent = progressPercent, stageFa = stageFa, engineId = engineId ?: it.engineId)
                } else it
            }
        }
        override suspend fun markCompleted(
            jobId: String,
            outputUri: String?,
            outputFilePath: String?,
            outputName: String,
            outputMimeType: String,
            outputSizeBytes: Long,
            stageFa: String,
            engineId: String
        ) {
            state.value = state.value.map {
                if (it.id == jobId) {
                    it.copy(
                        status = JobStatus.COMPLETED,
                        progressPercent = 100,
                        outputUri = outputUri,
                        outputFilePath = outputFilePath,
                        outputName = outputName,
                        outputMimeType = outputMimeType,
                        outputSizeBytes = outputSizeBytes,
                        stageFa = stageFa,
                        engineId = engineId
                    )
                } else it
            }
        }
        override suspend fun markFailed(jobId: String, errorMessageFa: String) {
            state.value = state.value.map {
                if (it.id == jobId) it.copy(status = JobStatus.FAILED, errorMessageFa = errorMessageFa, stageFa = errorMessageFa) else it
            }
        }
        override suspend fun markCancelled(jobId: String) {
            state.value = state.value.map {
                if (it.id == jobId) it.copy(status = JobStatus.CANCELLED, stageFa = "لغو شد") else it
            }
        }
        override suspend fun retryJob(jobId: String) {
            state.value = state.value.map {
                if (it.id == jobId) it.copy(status = JobStatus.PENDING, progressPercent = 0) else it
            }
        }
        override suspend fun removeJob(jobId: String) {
            state.value = state.value.filterNot { it.id == jobId }
        }
        override suspend fun clearCompleted() {
            state.value = state.value.filter { it.status == JobStatus.PENDING || it.status == JobStatus.RUNNING }
        }
    }

    private class InMemoryHistoryRepo : HistoryRepository {
        private val state = MutableStateFlow<List<ConversionHistoryEntry>>(emptyList())
        override val history: Flow<List<ConversionHistoryEntry>> = state
        override suspend fun record(entry: ConversionHistoryEntry) { state.value = state.value + entry }
        override suspend fun deleteEntry(id: String) { state.value = state.value.filterNot { it.id == id } }
        override suspend fun clearAll() { state.value = emptyList() }
    }

    private class InMemoryRecentRepo : RecentFilesRepository {
        private val state = MutableStateFlow<List<RecentFileEntry>>(emptyList())
        override val recentFiles: Flow<List<RecentFileEntry>> = state
        override suspend fun recordRecent(entry: RecentFileEntry) { state.value = listOf(entry) + state.value }
        override suspend fun clearRecent() { state.value = emptyList() }
    }
}

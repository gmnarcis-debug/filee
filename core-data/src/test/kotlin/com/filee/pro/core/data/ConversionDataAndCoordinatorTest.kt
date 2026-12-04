package com.filee.pro.core.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.conversion.ConversionCoordinator
import com.filee.pro.core.data.engine.DefaultEngineRegistry
import com.filee.pro.core.data.repository.RoomHistoryRepository
import com.filee.pro.core.data.repository.RoomPresetRepository
import com.filee.pro.core.data.repository.RoomQueueRepository
import com.filee.pro.core.data.repository.RoomRecentFilesRepository
import com.filee.pro.core.database.FileeDatabase
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.storage.SafFileManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class ConversionDataAndCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: FileeDatabase
    private lateinit var queueRepo: RoomQueueRepository
    private lateinit var presetRepo: RoomPresetRepository
    private lateinit var historyRepo: RoomHistoryRepository
    private lateinit var recentRepo: RoomRecentFilesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FileeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        queueRepo = RoomQueueRepository(db.queueDao())
        presetRepo = RoomPresetRepository(db.presetDao())
        historyRepo = RoomHistoryRepository(db.historyDao())
        recentRepo = RoomRecentFilesRepository(db.recentFileDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun presetsSeedExportAndValidateImportedJson() = runTest {
        presetRepo.seedBuiltInPresetsIfNeeded()
        val seeded = presetRepo.presets.first()
        assertTrue(seeded.size >= 8)

        val exportedJson = presetRepo.exportPresetsJson()
        val importedResult = presetRepo.importPresetsJson(exportedJson)
        assertTrue(importedResult.isSuccess)

        val invalidResult = presetRepo.importPresetsJson("{not-valid-json")
        assertTrue(invalidResult.isFailure)

        val unknownTargetResult = presetRepo.importPresetsJson(
            """[{"id":"x","nameFa":"تست","descriptionFa":"","targetFormatId":"NO_SUCH_FMT"}]"""
        )
        assertTrue(unknownTargetResult.isFailure)
    }

    @Test
    fun coordinatorHandlesBatchSuccessErrorIsolationAndCancellation() = runTest {
        val testEngine = object : ConversionEngine {
            override val descriptor = EngineDescriptor(
                id = EngineIds.DATA,
                nameFa = "موتور تست داده",
                descriptionFa = "",
                categories = listOf(FormatCategory.DATA),
                libraryName = "Test",
                libraryVersion = "1.0",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("JSON"),
                supportedOutputFormats = listOf("CSV")
            )

            override fun supports(
                input: FormatDescriptor,
                target: FormatDescriptor,
                options: ConversionOptions
            ): Boolean = input.id == "JSON" && target.id == "CSV"

            override suspend fun convert(
                request: ConversionRequest,
                onProgress: suspend (ConversionProgress) -> Unit
            ): ConversionResult {
                val inputFile = request.inputs.first().file
                if (inputFile.name.contains("bad")) {
                    return ConversionResult.Failure("BAD_FILE", "فایل خراب است")
                }
                if (inputFile.name.contains("slow")) {
                    onProgress(ConversionProgress(30, "در حال انتظار"))
                    delay(5_000L)
                }
                val outFile = File(request.outputDir, "${request.outputBaseName}.csv")
                outFile.writeText("k,v\nok,1\n")
                return ConversionResult.Success(
                    artifacts = listOf(
                        ConversionOutputArtifact(
                            file = outFile,
                            displayName = outFile.name,
                            format = request.targetFormat,
                            sizeBytes = outFile.length(),
                            mimeType = request.targetFormat.primaryMimeType
                        )
                    ),
                    engineId = descriptor.id,
                    durationMs = 5L,
                    summaryFa = "تبدیل آزمایشی موفق"
                )
            }
        }

        val coordinator = ConversionCoordinator(
            safFileManager = SafFileManager(context),
            engineRegistry = DefaultEngineRegistry(listOf(testEngine)),
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        val goodFile = File(tempFolder.root, "good.json").apply { writeText("""{"a":1}""") }
        val badFile = File(tempFolder.root, "bad.json").apply { writeText("""{"a":2}""") }
        val slowFile = File(tempFolder.root, "slow.json").apply { writeText("""{"a":3}""") }

        val jobs = coordinator.enqueueAndStart(
            uris = listOf(Uri.fromFile(goodFile), Uri.fromFile(badFile), Uri.fromFile(slowFile)),
            targetFormat = FormatRegistry.findById("CSV")!!
        )
        assertEquals(3, jobs.size)

        // Wait briefly for good & bad jobs to complete while slow job starts, then cancel slow job
        val slowId = jobs[2].id
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val current = queueRepo.jobs.first()
            val g = current.first { it.id == jobs[0].id }.status
            val b = current.first { it.id == jobs[1].id }.status
            if (g == JobStatus.COMPLETED && b == JobStatus.FAILED) break
            Thread.sleep(50L)
        }
        coordinator.cancelJob(slowId)

        val finalJobs = queueRepo.jobs.first()
        assertEquals(JobStatus.COMPLETED, finalJobs.first { it.id == jobs[0].id }.status)
        assertEquals(JobStatus.FAILED, finalJobs.first { it.id == jobs[1].id }.status)
        assertEquals(JobStatus.CANCELLED, finalJobs.first { it.id == slowId }.status)
        assertTrue(historyRepo.history.first().size >= 2)
    }

    @Test
    fun coordinatorRejectsInvalidMagicHeaderArtifactBeforeExport() = runTest {
        val badHeaderEngine = object : ConversionEngine {
            override val descriptor = EngineDescriptor(
                id = EngineIds.PDF,
                nameFa = "تست PDF",
                descriptionFa = "",
                categories = listOf(FormatCategory.DOCUMENT),
                libraryName = "Test",
                libraryVersion = "1.0",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("TXT"),
                supportedOutputFormats = listOf("PDF")
            )

            override fun supports(
                input: FormatDescriptor,
                target: FormatDescriptor,
                options: ConversionOptions
            ): Boolean = input.id == "TXT" && target.id == "PDF"

            override suspend fun convert(
                request: ConversionRequest,
                onProgress: suspend (ConversionProgress) -> Unit
            ): ConversionResult {
                val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")
                outFile.writeText("NOT_A_PDF_HEADER")
                return ConversionResult.Success(
                    artifacts = listOf(
                        ConversionOutputArtifact(
                            file = outFile,
                            displayName = outFile.name,
                            format = request.targetFormat,
                            sizeBytes = outFile.length(),
                            mimeType = request.targetFormat.primaryMimeType
                        )
                    ),
                    engineId = descriptor.id,
                    durationMs = 2L,
                    summaryFa = "خروجی جعلی"
                )
            }
        }

        val coordinator = ConversionCoordinator(
            safFileManager = SafFileManager(context),
            engineRegistry = DefaultEngineRegistry(listOf(badHeaderEngine)),
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        val txtFile = File(tempFolder.root, "sample.txt").apply { writeText("hello") }
        val jobs = coordinator.enqueueAndStart(
            uris = listOf(Uri.fromFile(txtFile)),
            targetFormat = FormatRegistry.findById("PDF")!!
        )
        assertEquals(1, jobs.size)
        val jobId = jobs.first().id

        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val status = queueRepo.jobs.first().first { it.id == jobId }.status
            if (status == JobStatus.FAILED || status == JobStatus.COMPLETED) break
            Thread.sleep(50L)
        }
        val finalJob = queueRepo.jobs.first().first { it.id == jobId }
        assertEquals(JobStatus.FAILED, finalJob.status)
        assertTrue(finalJob.errorMessageFa?.contains("نامعتبر") == true)
    }

    @Test
    fun coordinatorPreservesOriginalWhenPureCompressionProducesLargerOutput() = runTest {
        val bloatEngine = object : ConversionEngine {
            override val descriptor = EngineDescriptor(
                id = EngineIds.PDF,
                nameFa = "تست فشرده‌سازی PDF",
                descriptionFa = "",
                categories = listOf(FormatCategory.DOCUMENT),
                libraryName = "Test",
                libraryVersion = "1.0",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("PDF"),
                supportedOutputFormats = listOf("PDF")
            )

            override fun supports(
                input: FormatDescriptor,
                target: FormatDescriptor,
                options: ConversionOptions
            ): Boolean = input.id == "PDF" && target.id == "PDF"

            override suspend fun convert(
                request: ConversionRequest,
                onProgress: suspend (ConversionProgress) -> Unit
            ): ConversionResult {
                val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")
                val bloatedBytes = "%PDF-1.4\n".toByteArray() + ByteArray(512) { 'A'.code.toByte() }
                outFile.writeBytes(bloatedBytes)
                return ConversionResult.Success(
                    artifacts = listOf(
                        ConversionOutputArtifact(
                            file = outFile,
                            displayName = outFile.name,
                            format = request.targetFormat,
                            sizeBytes = outFile.length(),
                            mimeType = request.targetFormat.primaryMimeType
                        )
                    ),
                    engineId = descriptor.id,
                    durationMs = 2L,
                    summaryFa = "بهینه‌سازی انجام شد"
                )
            }
        }

        val coordinator = ConversionCoordinator(
            safFileManager = SafFileManager(context),
            engineRegistry = DefaultEngineRegistry(listOf(bloatEngine)),
            queueRepository = queueRepo,
            historyRepository = historyRepo,
            recentFilesRepository = recentRepo
        )

        val smallPdfBytes = "%PDF-1.4\n%%EOF\n".toByteArray()
        val smallPdf = File(tempFolder.root, "tiny.pdf").apply { writeBytes(smallPdfBytes) }
        val jobs = coordinator.enqueueAndStart(
            uris = listOf(Uri.fromFile(smallPdf)),
            targetFormat = FormatRegistry.findById("PDF")!!,
            options = ConversionOptions(compressPdfImages = true)
        )
        assertEquals(1, jobs.size)
        val jobId = jobs.first().id

        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val status = queueRepo.jobs.first().first { it.id == jobId }.status
            if (status == JobStatus.COMPLETED || status == JobStatus.FAILED) break
            Thread.sleep(50L)
        }
        val finalJob = queueRepo.jobs.first().first { it.id == jobId }
        assertEquals(JobStatus.COMPLETED, finalJob.status)
        assertEquals(smallPdfBytes.size.toLong(), finalJob.outputSizeBytes)
        assertTrue(finalJob.stageFa.contains("فایل اصلی با حجم کمتر حفظ شد"))
    }
}

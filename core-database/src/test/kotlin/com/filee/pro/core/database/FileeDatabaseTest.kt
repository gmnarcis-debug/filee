package com.filee.pro.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.database.entity.ConversionJobEntity
import com.filee.pro.core.database.entity.HistoryEntity
import com.filee.pro.core.database.entity.PresetEntity
import com.filee.pro.core.database.entity.RecentFileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FileeDatabaseTest {

    private lateinit var db: FileeDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FileeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun queuePresetHistoryAndRecentDaosPersistAndQueryAccurately() = runTest {
        val queueDao = db.queueDao()
        val presetDao = db.presetDao()
        val historyDao = db.historyDao()
        val recentDao = db.recentFileDao()

        val job = ConversionJobEntity(
            id = "job-1",
            batchId = "batch-1",
            inputUrisSerialized = """["content://sample/1.png"]""",
            inputName = "photo.png",
            inputFormatId = "PNG",
            targetFormatId = "WEBP",
            inputSizeBytes = 1024L,
            outputUri = null,
            outputFilePath = null,
            outputName = null,
            outputMimeType = null,
            outputSizeBytes = 0L,
            statusName = "PENDING",
            progressPercent = 0,
            stageFa = "در صف",
            errorMessageFa = null,
            engineId = "engine-image",
            optionsJson = "{}",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L
        )
        queueDao.insertAll(listOf(job))
        queueDao.updateProgress("job-1", "RUNNING", 60, "تبدیل", "engine-image", 2000L)
        queueDao.markCompleted(
            jobId = "job-1",
            statusName = "COMPLETED",
            outputUri = "content://out/1.webp",
            outputFilePath = "/tmp/1.webp",
            outputName = "photo.webp",
            outputMimeType = "image/webp",
            outputSizeBytes = 512L,
            stageFa = "تکمیل شد",
            engineId = "engine-image",
            updatedAtEpochMs = 3000L
        )
        val loadedJob = queueDao.getById("job-1")
        assertNotNull(loadedJob)
        assertEquals("COMPLETED", loadedJob?.statusName)
        assertEquals(100, loadedJob?.progressPercent)
        assertEquals(512L, loadedJob?.outputSizeBytes)

        presetDao.upsert(
            PresetEntity(
                id = "builtin_1",
                nameFa = "وب‌پک",
                descriptionFa = "فشرده",
                categoryName = "IMAGE",
                inputFormatId = "PNG",
                targetFormatId = "WEBP",
                optionsJson = "{}",
                isBuiltIn = true,
                createdAtEpochMs = 10L
            )
        )
        presetDao.upsert(
            PresetEntity(
                id = "user_1",
                nameFa = "کاربر",
                descriptionFa = "سفارشی",
                categoryName = "IMAGE",
                inputFormatId = "JPG",
                targetFormatId = "PNG",
                optionsJson = "{}",
                isBuiltIn = false,
                createdAtEpochMs = 20L
            )
        )
        presetDao.deleteUserPreset("builtin_1") // Built-in protected from user delete
        presetDao.deleteUserPreset("user_1")
        val remainingPresets = presetDao.observeAll().first()
        assertEquals(1, remainingPresets.size)
        assertTrue(remainingPresets.first().isBuiltIn)

        historyDao.insert(
            HistoryEntity(
                id = "hist-1",
                jobId = "job-1",
                inputName = "photo.png",
                inputFormatId = "PNG",
                outputName = "photo.webp",
                targetFormatId = "WEBP",
                outputUri = "content://out/1.webp",
                outputFilePath = "/tmp/1.webp",
                outputMimeType = "image/webp",
                inputSizeBytes = 1024L,
                outputSizeBytes = 512L,
                statusName = "COMPLETED",
                errorMessageFa = null,
                engineId = "engine-image",
                createdAtEpochMs = 4000L
            )
        )
        assertEquals(1, historyDao.observeAll().first().size)

        recentDao.upsert(
            RecentFileEntity(
                uriString = "content://sample/1.png",
                displayName = "photo.png",
                formatId = "PNG",
                sizeBytes = 1024L,
                lastUsedEpochMs = 5000L
            )
        )
        assertEquals(1, recentDao.observeRecent().first().size)
    }
}

package com.filee.pro.core.storage

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class SafFileManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var safManager: SafFileManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        safManager = SafFileManager(context)
    }

    @Test
    fun sanitizeFileNamePreventsPathTraversalAndReplacesExtensionCleanly() {
        assertEquals("passwd", SafFileManager.sanitizeFileName("../../../etc/passwd"))
        val sanitized = SafFileManager.sanitizeFileName("..\\\\secret:file?.pdf")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("\\"))
        assertFalse(sanitized.contains(":"))

        assertEquals("archive.zip", SafFileManager.replaceExtension("archive.tar.gz", "zip"))
        assertEquals("photo.webp", SafFileManager.replaceExtension("photo.JPG", "webp"))
    }

    @Test
    fun inspectsCopiesAndCleansWorkDirSafely() = runTest {
        val sampleFile = File(tempFolder.root, "doc.json").apply {
            writeText("""{"app":"فایلی","ok":true}""")
        }
        val uri = Uri.fromFile(sampleFile)

        val meta = safManager.inspectUri(uri).getOrThrow()
        assertEquals("doc.json", meta.displayName)
        assertEquals("JSON", meta.detectedFormat?.id)

        val workDir = safManager.workDirForJob("job_test_1")
        val copied = safManager.copyUriToWorkFile(uri, workDir).getOrThrow()
        assertTrue(copied.exists())
        assertEquals(sampleFile.readText(), copied.readText())

        safManager.cleanupJobWorkDir("job_test_1")
        assertFalse(workDir.exists())
    }
}

package com.filee.pro.engine.archive

import com.filee.pro.core.engineapi.ArchiveOperation
import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = ArchiveConversionEngine()

    @Test
    fun packsMultipleFilesToZipAndConvertsZipToTarGzAndTarXz() = runTest {
        val f1 = File(tempFolder.root, "hello.txt").apply { writeText("سلام فایلی") }
        val f2 = File(tempFolder.root, "data.json").apply { writeText("""{"ok":true}""") }

        val zipDir = File(tempFolder.root, "pack").apply { mkdirs() }
        val packRes = engine.convert(
            ConversionRequest(
                jobId = "arch1",
                inputs = listOf(
                    ConversionInputFile(f1, f1.name, FormatRegistry.findById("TXT")!!, f1.length()),
                    ConversionInputFile(f2, f2.name, FormatRegistry.findById("JSON")!!, f2.length())
                ),
                targetFormat = FormatRegistry.findById("ZIP")!!,
                outputDir = zipDir,
                outputBaseName = "bundle",
                options = ConversionOptions(archiveOperation = ArchiveOperation.CREATE_ARCHIVE)
            )
        )
        assertTrue(packRes is ConversionResult.Success)
        val zipFile = (packRes as ConversionResult.Success).artifacts.first().file
        assertTrue(zipFile.exists() && zipFile.length() > 0)

        val tgzDir = File(tempFolder.root, "tgz").apply { mkdirs() }
        val tgzRes = engine.convert(
            ConversionRequest(
                jobId = "arch2",
                inputs = listOf(ConversionInputFile(zipFile, zipFile.name, FormatRegistry.findById("ZIP")!!, zipFile.length())),
                targetFormat = FormatRegistry.findById("TAR_GZ")!!,
                outputDir = tgzDir,
                outputBaseName = "bundle"
            )
        )
        assertTrue(tgzRes is ConversionResult.Success)
        val tgzFile = (tgzRes as ConversionResult.Success).artifacts.first().file

        val txzDir = File(tempFolder.root, "txz").apply { mkdirs() }
        val txzRes = engine.convert(
            ConversionRequest(
                jobId = "arch3",
                inputs = listOf(ConversionInputFile(tgzFile, tgzFile.name, FormatRegistry.findById("TAR_GZ")!!, tgzFile.length())),
                targetFormat = FormatRegistry.findById("TAR_XZ")!!,
                outputDir = txzDir,
                outputBaseName = "bundle"
            )
        )
        assertTrue(txzRes is ConversionResult.Success)
        assertTrue((txzRes as ConversionResult.Success).artifacts.first().file.length() > 0)
    }

    @Test
    fun blocksZipSlipPathTraversalEntries() = runTest {
        val evilZip = File(tempFolder.root, "evil.zip")
        ZipOutputStream(evilZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../../escaped.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }

        val outDir = File(tempFolder.root, "evil_out").apply { mkdirs() }
        val res = engine.convert(
            ConversionRequest(
                jobId = "arch_evil",
                inputs = listOf(ConversionInputFile(evilZip, evilZip.name, FormatRegistry.findById("ZIP")!!, evilZip.length())),
                targetFormat = FormatRegistry.findById("TAR")!!,
                outputDir = outDir,
                outputBaseName = "blocked"
            )
        )
        assertTrue(res is ConversionResult.Failure)
    }

    @Test
    fun extractsArchiveAndAppliesCompressionLevelAndEnforcesExtractedByteLimit() = runTest {
        val textContent = "Filee Pro Compression Benchmark Line\n".repeat(400)
        val src = File(tempFolder.root, "repeat.txt").apply { writeText(textContent) }
        val txtFmt = FormatRegistry.findById("TXT")!!
        val zipFmt = FormatRegistry.findById("ZIP")!!

        val fastDir = File(tempFolder.root, "fast").apply { mkdirs() }
        val maxDir = File(tempFolder.root, "max").apply { mkdirs() }

        val fastRes = engine.convert(
            ConversionRequest(
                jobId = "lvl_1",
                inputs = listOf(ConversionInputFile(src, src.name, txtFmt, src.length())),
                targetFormat = zipFmt,
                outputDir = fastDir,
                outputBaseName = "fast",
                options = ConversionOptions(archiveOperation = ArchiveOperation.CREATE_ARCHIVE, compressionLevel = 1)
            )
        ) as ConversionResult.Success

        val maxRes = engine.convert(
            ConversionRequest(
                jobId = "lvl_9",
                inputs = listOf(ConversionInputFile(src, src.name, txtFmt, src.length())),
                targetFormat = zipFmt,
                outputDir = maxDir,
                outputBaseName = "max",
                options = ConversionOptions(archiveOperation = ArchiveOperation.CREATE_ARCHIVE, compressionLevel = 9)
            )
        ) as ConversionResult.Success

        val zipFile = maxRes.artifacts.single().file
        assertTrue(zipFile.length() <= fastRes.artifacts.single().file.length())

        // EXTRACT_ARCHIVE returns inner repeat.txt cleanly
        val extractDir = File(tempFolder.root, "extracted_out").apply { mkdirs() }
        val extractRes = engine.convert(
            ConversionRequest(
                jobId = "ext_1",
                inputs = listOf(ConversionInputFile(zipFile, zipFile.name, zipFmt, zipFile.length())),
                targetFormat = zipFmt,
                outputDir = extractDir,
                outputBaseName = "out",
                options = ConversionOptions(archiveOperation = ArchiveOperation.EXTRACT_ARCHIVE)
            )
        ) as ConversionResult.Success
        assertTrue(extractRes.artifacts.single().file.readText().contains("Compression Benchmark"))

        // Zip-bomb limit test
        val limitedEngine = ArchiveConversionEngine().apply { maxExtractedBytes = 512L }
        val bombOutDir = File(tempFolder.root, "bomb_out").apply { mkdirs() }
        val bombRes = limitedEngine.convert(
            ConversionRequest(
                jobId = "bomb_1",
                inputs = listOf(ConversionInputFile(zipFile, zipFile.name, zipFmt, zipFile.length())),
                targetFormat = zipFmt,
                outputDir = bombOutDir,
                outputBaseName = "blocked",
                options = ConversionOptions(archiveOperation = ArchiveOperation.EXTRACT_ARCHIVE)
            )
        )
        assertTrue(bombRes is ConversionResult.Failure)
    }
}

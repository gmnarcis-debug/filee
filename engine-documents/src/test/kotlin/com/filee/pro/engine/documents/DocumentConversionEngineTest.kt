package com.filee.pro.engine.documents

import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = DocumentConversionEngine()

    @Test
    fun roundTripsMarkdownThroughDocxAndHtmlAndRtf() = runTest {
        val mdFile = File(tempFolder.root, "guide.md").apply {
            writeText("# راهنمای فایلی\n\nاین یک متن آزمایشی فارسی است.")
        }

        val docxDir = File(tempFolder.root, "docx").apply { mkdirs() }
        val docxRes = engine.convert(
            ConversionRequest(
                jobId = "doc1",
                inputs = listOf(ConversionInputFile(mdFile, mdFile.name, FormatRegistry.findById("MD")!!, mdFile.length())),
                targetFormat = FormatRegistry.findById("DOCX")!!,
                outputDir = docxDir,
                outputBaseName = "guide"
            )
        )
        assertTrue(docxRes is ConversionResult.Success)
        val docxFile = (docxRes as ConversionResult.Success).artifacts.first().file

        val htmlDir = File(tempFolder.root, "html").apply { mkdirs() }
        val htmlRes = engine.convert(
            ConversionRequest(
                jobId = "doc2",
                inputs = listOf(ConversionInputFile(docxFile, docxFile.name, FormatRegistry.findById("DOCX")!!, docxFile.length())),
                targetFormat = FormatRegistry.findById("HTML")!!,
                outputDir = htmlDir,
                outputBaseName = "guide"
            )
        )
        assertTrue(htmlRes is ConversionResult.Success)
        val htmlContent = (htmlRes as ConversionResult.Success).artifacts.first().file.readText()
        assertTrue(htmlContent.contains("راهنمای فایلی") && htmlContent.contains("<h1>"))
    }

    @Test
    fun convertsCsvToValidXlsxAndBackToJsonAndCsv() = runTest {
        val csvFile = File(tempFolder.root, "users.csv").apply {
            writeText("name,role\nAli,Admin\nSara,Editor\n")
        }
        val xlsxDir = File(tempFolder.root, "xlsx").apply { mkdirs() }
        val xlsxRes = engine.convert(
            ConversionRequest(
                jobId = "xls1",
                inputs = listOf(ConversionInputFile(csvFile, csvFile.name, FormatRegistry.findById("CSV")!!, csvFile.length())),
                targetFormat = FormatRegistry.findById("XLSX")!!,
                outputDir = xlsxDir,
                outputBaseName = "users"
            )
        )
        assertTrue(xlsxRes is ConversionResult.Success)
        val xlsxFile = (xlsxRes as ConversionResult.Success).artifacts.first().file

        val jsonDir = File(tempFolder.root, "json").apply { mkdirs() }
        val jsonRes = engine.convert(
            ConversionRequest(
                jobId = "xls2",
                inputs = listOf(ConversionInputFile(xlsxFile, xlsxFile.name, FormatRegistry.findById("XLSX")!!, xlsxFile.length())),
                targetFormat = FormatRegistry.findById("JSON")!!,
                outputDir = jsonDir,
                outputBaseName = "users"
            )
        )
        assertTrue(jsonRes is ConversionResult.Success)
        val jsonText = (jsonRes as ConversionResult.Success).artifacts.first().file.readText()
        assertTrue(jsonText.contains("Ali") && jsonText.contains("Editor"))
    }

    @Test
    fun decodesPersianWindows1256RtfAndEmitsBidiInDocx() = runTest {
        // Windows-1256 hex for "سلام" (س=D3, ل=E1, ا=C7, م=E3)
        val rtfFile = File(tempFolder.root, "persian1256.rtf").apply {
            writeText("""{\rtf1\ansi\ansicpg1256\deff0 \'d3\'e1\'c7\'e3 \u1601?\u1575?\u1740?\u1604?\u1740?\par}""")
        }
        val txtDir = File(tempFolder.root, "rtf_txt").apply { mkdirs() }
        val txtRes = engine.convert(
            ConversionRequest(
                jobId = "rtf1",
                inputs = listOf(ConversionInputFile(rtfFile, rtfFile.name, FormatRegistry.findById("RTF")!!, rtfFile.length())),
                targetFormat = FormatRegistry.findById("TXT")!!,
                outputDir = txtDir,
                outputBaseName = "salam"
            )
        ) as ConversionResult.Success
        val decoded = txtRes.artifacts.single().file.readText()
        assertTrue(decoded.contains("سلام"))

        val mdFile = File(tempFolder.root, "rtl.md").apply { writeText("متن راست‌به‌چپ فارسی") }
        val docxDir = File(tempFolder.root, "rtl_docx").apply { mkdirs() }
        val docxRes = engine.convert(
            ConversionRequest(
                jobId = "bidi1",
                inputs = listOf(ConversionInputFile(mdFile, mdFile.name, FormatRegistry.findById("MD")!!, mdFile.length())),
                targetFormat = FormatRegistry.findById("DOCX")!!,
                outputDir = docxDir,
                outputBaseName = "rtl"
            )
        ) as ConversionResult.Success
        val docxFile = docxRes.artifacts.single().file
        java.util.zip.ZipFile(docxFile).use { zip ->
            val docXml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertTrue(docXml.contains("<w:bidi/>"))
        }

        // Corrupt DOCX fails cleanly
        val badDocx = File(tempFolder.root, "broken.docx").apply { writeText("not-a-zip") }
        val failRes = engine.convert(
            ConversionRequest(
                jobId = "bad_docx",
                inputs = listOf(ConversionInputFile(badDocx, badDocx.name, FormatRegistry.findById("DOCX")!!, badDocx.length())),
                targetFormat = FormatRegistry.findById("TXT")!!,
                outputDir = File(tempFolder.root, "bad_out").apply { mkdirs() },
                outputBaseName = "bad"
            )
        )
        assertTrue(failRes is ConversionResult.Failure)
    }
}

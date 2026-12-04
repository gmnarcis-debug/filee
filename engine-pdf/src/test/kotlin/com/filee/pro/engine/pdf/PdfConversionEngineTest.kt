package com.filee.pro.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.formats.FormatRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.test.runTest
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
class PdfConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var engine: PdfConversionEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        engine = PdfConversionEngine(context)
    }

    @Test
    fun parsesPageRangesAccurately() {
        assertEquals(listOf(1, 2, 3, 5), PdfConversionEngine.parsePageRange("1-3, 5", 6))
        assertEquals(listOf(1, 2, 3, 4), PdfConversionEngine.parsePageRange("", 4))
    }

    @Test
    fun createsPdfFromImagesAndTextThenMergesSplitsAndExtractsText() = runTest {
        val txtFile = File(tempFolder.root, "notes.txt").apply {
            writeText("Hello Filee PDF Engine\nSecond line inside PDF")
        }
        val pdfFmt = FormatRegistry.findById("PDF")!!
        val txtFmt = FormatRegistry.findById("TXT")!!

        // 1. TXT -> PDF
        val txtPdfDir = File(tempFolder.root, "txt_pdf").apply { mkdirs() }
        val txtToPdfRes = engine.convert(
            ConversionRequest(
                jobId = "pdf1",
                inputs = listOf(ConversionInputFile(txtFile, txtFile.name, txtFmt, txtFile.length())),
                targetFormat = pdfFmt,
                outputDir = txtPdfDir,
                outputBaseName = "notes"
            )
        )
        assertTrue(txtToPdfRes is ConversionResult.Success)
        val notesPdf = (txtToPdfRes as ConversionResult.Success).artifacts.first().file
        assertTrue(notesPdf.readBytes().copyOfRange(0, 5).decodeToString() == "%PDF-")

        // 2. PDF -> MD text extraction
        val extractDir = File(tempFolder.root, "extract").apply { mkdirs() }
        val extractRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_extract",
                inputs = listOf(ConversionInputFile(notesPdf, notesPdf.name, pdfFmt, notesPdf.length())),
                targetFormat = FormatRegistry.findById("MD")!!,
                outputDir = extractDir,
                outputBaseName = "extracted"
            )
        )
        assertTrue(extractRes is ConversionResult.Success)
        val extractedText = (extractRes as ConversionResult.Success).artifacts.first().file.readText()
        assertTrue(extractedText.contains("Hello Filee PDF Engine"))

        // 3. PNG -> PDF -> Merge 2 PDFs -> Split page 2
        val png = File(tempFolder.root, "page.png").apply {
            val bmp = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.BLUE)
            outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val imgPdfDir = File(tempFolder.root, "img_pdf").apply { mkdirs() }
        val imgPdfRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_img",
                inputs = listOf(ConversionInputFile(png, png.name, FormatRegistry.findById("PNG")!!, png.length())),
                targetFormat = pdfFmt,
                outputDir = imgPdfDir,
                outputBaseName = "img"
            )
        )
        assertTrue(imgPdfRes is ConversionResult.Success)
        val imgPdf = (imgPdfRes as ConversionResult.Success).artifacts.first().file

        val mergeDir = File(tempFolder.root, "merge").apply { mkdirs() }
        val mergeRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_merge",
                inputs = listOf(
                    ConversionInputFile(notesPdf, notesPdf.name, pdfFmt, notesPdf.length()),
                    ConversionInputFile(imgPdf, imgPdf.name, pdfFmt, imgPdf.length())
                ),
                targetFormat = pdfFmt,
                outputDir = mergeDir,
                outputBaseName = "merged",
                options = ConversionOptions(pdfOperation = PdfOperation.MERGE)
            )
        )
        assertTrue(mergeRes is ConversionResult.Success)
        val mergedPdf = (mergeRes as ConversionResult.Success).artifacts.first().file
        PDDocument.load(mergedPdf).use { doc ->
            assertEquals(2, doc.numberOfPages)
        }

        val splitDir = File(tempFolder.root, "split").apply { mkdirs() }
        val splitRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_split",
                inputs = listOf(ConversionInputFile(mergedPdf, mergedPdf.name, pdfFmt, mergedPdf.length())),
                targetFormat = pdfFmt,
                outputDir = splitDir,
                outputBaseName = "page2",
                options = ConversionOptions(pdfOperation = PdfOperation.SPLIT_PAGES, pageRangeSpec = "2")
            )
        )
        assertTrue(splitRes is ConversionResult.Success)
        val splitPdf = (splitRes as ConversionResult.Success).artifacts.first().file
        PDDocument.load(splitPdf).use { doc ->
            assertEquals(1, doc.numberOfPages)
        }

        // 4. Rotate 90 degrees updates page.rotation
        val rotateDir = File(tempFolder.root, "rotate").apply { mkdirs() }
        val rotateRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_rot",
                inputs = listOf(ConversionInputFile(splitPdf, splitPdf.name, pdfFmt, splitPdf.length())),
                targetFormat = pdfFmt,
                outputDir = rotateDir,
                outputBaseName = "rotated",
                options = ConversionOptions(pdfOperation = PdfOperation.ROTATE_90)
            )
        ) as ConversionResult.Success
        PDDocument.load(rotateRes.artifacts.single().file).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
        }

        // 5. Persian RTL MD -> PDF
        val rtlMd = File(tempFolder.root, "persian.md").apply {
            writeText("# عنوان فارسی\n\nاین متن راست‌به‌چپ برای آزمون PDF است.")
        }
        val rtlPdfDir = File(tempFolder.root, "rtl_pdf").apply { mkdirs() }
        val rtlRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_rtl",
                inputs = listOf(ConversionInputFile(rtlMd, rtlMd.name, FormatRegistry.findById("MD")!!, rtlMd.length())),
                targetFormat = pdfFmt,
                outputDir = rtlPdfDir,
                outputBaseName = "rtl"
            )
        ) as ConversionResult.Success
        val rtlPdf = rtlRes.artifacts.single().file
        assertTrue(rtlPdf.readBytes().copyOfRange(0, 5).decodeToString() == "%PDF-")

        // 6. Corrupt PDF fails gracefully
        val badPdf = File(tempFolder.root, "corrupt.pdf").apply { writeText("not-a-pdf") }
        val failRes = engine.convert(
            ConversionRequest(
                jobId = "pdf_bad",
                inputs = listOf(ConversionInputFile(badPdf, badPdf.name, pdfFmt, badPdf.length())),
                targetFormat = txtFmt,
                outputDir = File(tempFolder.root, "bad_pdf_out").apply { mkdirs() },
                outputBaseName = "bad"
            )
        )
        assertTrue(failRes is ConversionResult.Failure)
    }
}

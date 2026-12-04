package com.filee.pro.engine.ebook

import android.graphics.Bitmap
import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class EbookConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = EbookConversionEngine()

    @Test
    fun markdownConvertsToEpubThenFb2HtmlTxtAndPdf() = runTest {
        val outDir = tempFolder.newFolder("ebook_out")
        val mdFmt = FormatRegistry.findById("MD")!!
        val epubFmt = FormatRegistry.findById("EPUB")!!
        val fb2Fmt = FormatRegistry.findById("FB2")!!
        val htmlFmt = FormatRegistry.findById("HTML")!!
        val txtFmt = FormatRegistry.findById("TXT")!!
        val pdfFmt = FormatRegistry.findById("PDF")!!

        val mdFile = tempFolder.newFile("story.md").apply {
            writeText(
                """
                # داستان آزمایشی فایلی

                ## فصل اول
                این یک متن آزمایشی برای بررسی ساخت کتاب EPUB است.

                ## فصل دوم
                تبدیل آفلاین بدون نیاز به سرور انجام می‌شود.
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }

        // MD -> EPUB
        val epubRes = engine.convert(
            ConversionRequest("e1", listOf(ConversionInputFile(mdFile, mdFile.name, mdFmt, mdFile.length())), epubFmt, outDir, "book")
        ) as ConversionResult.Success
        val epubFile = epubRes.artifacts.single().file

        ZipFile(epubFile).use { zip ->
            val mimeEntry = zip.getEntry("mimetype")
            assertEquals(ZipEntry.STORED, mimeEntry.method)
            assertEquals("application/epub+zip", zip.getInputStream(mimeEntry).bufferedReader().readText())
            assertTrue(zip.getEntry("META-INF/container.xml") != null)
            assertTrue(zip.getEntry("OEBPS/content.opf") != null)
        }

        // EPUB -> FB2
        val fb2Res = engine.convert(
            ConversionRequest("e2", listOf(ConversionInputFile(epubFile, epubFile.name, epubFmt, epubFile.length())), fb2Fmt, outDir, "book")
        ) as ConversionResult.Success
        val fb2File = fb2Res.artifacts.single().file
        val fb2Xml = fb2File.readText(StandardCharsets.UTF_8)
        assertTrue(fb2Xml.contains("<FictionBook"))
        assertTrue(fb2Xml.contains("فصل اول"))

        // FB2 -> HTML, TXT, PDF
        val htmlRes = engine.convert(
            ConversionRequest("e3", listOf(ConversionInputFile(fb2File, fb2File.name, fb2Fmt, fb2File.length())), htmlFmt, outDir, "book")
        ) as ConversionResult.Success
        assertTrue(htmlRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("داستان آزمایشی فایلی"))

        val txtRes = engine.convert(
            ConversionRequest("e4", listOf(ConversionInputFile(fb2File, fb2File.name, fb2Fmt, fb2File.length())), txtFmt, outDir, "book")
        ) as ConversionResult.Success
        assertTrue(txtRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("تبدیل آفلاین"))

        val pdfRes = engine.convert(
            ConversionRequest("e5", listOf(ConversionInputFile(epubFile, epubFile.name, epubFmt, epubFile.length())), pdfFmt, outDir, "book")
        ) as ConversionResult.Success
        val pdfBytes = pdfRes.artifacts.single().file.readBytes()
        assertEquals("%PDF", String(pdfBytes.copyOfRange(0, 4), StandardCharsets.US_ASCII))
    }

    @Test
    fun cbzArchiveConvertsToPdfAndExtractsPngPages() = runTest {
        val cbzFmt = FormatRegistry.findById("CBZ")!!
        val pdfFmt = FormatRegistry.findById("PDF")!!
        val pngFmt = FormatRegistry.findById("PNG")!!
        val outDir = tempFolder.newFolder("cbz_out")

        val cbzFile = tempFolder.newFile("comic.cbz")
        ZipOutputStream(cbzFile.outputStream()).use { zos ->
            repeat(2) { idx ->
                val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                bmp.setPixel(10, 10, android.graphics.Color.RED)
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                bmp.recycle()
                zos.putNextEntry(ZipEntry("0${idx + 1}.png"))
                zos.write(bos.toByteArray())
                zos.closeEntry()
            }
        }

        val pdfRes = engine.convert(
            ConversionRequest("c1", listOf(ConversionInputFile(cbzFile, cbzFile.name, cbzFmt, cbzFile.length())), pdfFmt, outDir, "comic")
        ) as ConversionResult.Success
        assertTrue(pdfRes.artifacts.single().file.readText(StandardCharsets.US_ASCII).startsWith("%PDF"))

        val pngRes = engine.convert(
            ConversionRequest("c2", listOf(ConversionInputFile(cbzFile, cbzFile.name, cbzFmt, cbzFile.length())), pngFmt, outDir, "comic")
        ) as ConversionResult.Success
        assertEquals(2, pngRes.artifacts.size)
        assertTrue(pngRes.artifacts.all { it.file.exists() && it.sizeBytes > 0 })
    }

    @Test
    fun epubDecodesUrlEncodedSpineHrefsAndRejectsCorruptZip() = runTest {
        val epubFmt = FormatRegistry.findById("EPUB")!!
        val txtFmt = FormatRegistry.findById("TXT")!!
        val outDir = tempFolder.newFolder("encoded_epub_out")

        val epubFile = tempFolder.newFile("encoded.epub")
        ZipOutputStream(epubFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write(
                """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zos.write(
                """
                <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Encoded</dc:title></metadata>
                  <manifest><item id="c1" href="part%20one.xhtml" media-type="application/xhtml+xml"/></manifest>
                  <spine><itemref idref="c1"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("OEBPS/part one.xhtml"))
            zos.write("""<html xmlns="http://www.w3.org/1999/xhtml"><body><p>فصل رمزگشایی‌شده</p></body></html>""".toByteArray())
            zos.closeEntry()
        }

        val txtRes = engine.convert(
            ConversionRequest("enc1", listOf(ConversionInputFile(epubFile, epubFile.name, epubFmt, epubFile.length())), txtFmt, outDir, "decoded")
        ) as ConversionResult.Success
        assertTrue(txtRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("فصل رمزگشایی‌شده"))

        val corruptEpub = tempFolder.newFile("bad.epub").apply { writeText("corrupt-zip") }
        val failRes = engine.convert(
            ConversionRequest("enc_bad", listOf(ConversionInputFile(corruptEpub, corruptEpub.name, epubFmt, corruptEpub.length())), txtFmt, outDir, "bad")
        )
        assertTrue(failRes is ConversionResult.Failure)
    }
}

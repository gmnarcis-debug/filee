package com.filee.pro.core.formats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FormatDetectionAndRouteTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun registryCoversAll18Categories() {
        val coveredCategories = FormatRegistry.allFormats.map { it.category }.toSet()
        assertEquals(FormatCategory.entries.toSet(), coveredCategories)
        assertEquals(18, FormatCategory.entries.size)
    }

    @Test
    fun detectsPngAndPdfAndJpgByMagicBytesEvenWithWrongExtension() {
        val pngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
        )
        val pngResult = FormatDetector.detect("renamed.bin", null, pngHeader)
        assertEquals("PNG", pngResult.format?.id)
        assertEquals(DetectionSource.MAGIC_BYTES, pngResult.source)

        val pdfHeader = "%PDF-1.7\n".toByteArray(StandardCharsets.US_ASCII)
        val pdfResult = FormatDetector.detect("mystery.txt", "text/plain", pdfHeader)
        assertEquals("PDF", pdfResult.format?.id)
        assertEquals(DetectionSource.MAGIC_BYTES, pdfResult.source)

        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val jpgResult = FormatDetector.detect("photo.unknown", null, jpgHeader)
        assertEquals("JPG", jpgResult.format?.id)
    }

    @Test
    fun detectsZipInnerFormatsDocxAndEpub() {
        val docxFile = File(tempFolder.root, "sample.zip")
        ZipOutputStream(docxFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write("<Types/>".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write("<w:document/>".toByteArray())
            zip.closeEntry()
        }
        assertEquals("DOCX", FormatDetector.detectFile(docxFile).format?.id)

        val epubFile = File(tempFolder.root, "book.zip")
        ZipOutputStream(epubFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write("<container/>".toByteArray())
            zip.closeEntry()
        }
        assertEquals("EPUB", FormatDetector.detectFile(epubFile).format?.id)
    }

    @Test
    fun detectsSubtitlesGeoJsonObjAndDxfByContentSniffing() {
        val srt = "1\n00:00:01,000 --> 00:00:03,500\nسلام فایلی\n".toByteArray(StandardCharsets.UTF_8)
        assertEquals("SRT", FormatDetector.detect("sub.txt", null, srt).format?.id)

        val vtt = "WEBVTT\n\n00:01.000 --> 00:04.000\nHi\n".toByteArray(StandardCharsets.UTF_8)
        assertEquals("VTT", FormatDetector.detect("captions", null, vtt).format?.id)

        val geoJson = """{"type":"FeatureCollection","features":[]}""".toByteArray(StandardCharsets.UTF_8)
        assertEquals("GEOJSON", FormatDetector.detect("map.json", null, geoJson).format?.id)

        val dxf = "0\nSECTION\n2\nENTITIES\n0\nENDSEC\n0\nEOF\n".toByteArray(StandardCharsets.US_ASCII)
        assertEquals("DXF", FormatDetector.detect("plan.txt", null, dxf).format?.id)
    }

    @Test
    fun routePlannerPlansDirectAndMultiStepRoutesAndBlocksDesktopOnly() {
        val png = FormatRegistry.findById("PNG")!!
        val pdf = FormatRegistry.findById("PDF")!!
        val dxf = FormatRegistry.findById("DXF")!!
        val dwg = FormatRegistry.findById("DWG")!!
        val rar = FormatRegistry.findById("RAR")!!
        val obj = FormatRegistry.findById("OBJ")!!
        val stl = FormatRegistry.findById("STL")!!

        val pngToPdf = ConversionRoutePlanner.planRoute(png, pdf)
        assertTrue(pngToPdf is RoutePlanResult.Supported)
        assertEquals(1, (pngToPdf as RoutePlanResult.Supported).steps.size)

        val dxfToStl = ConversionRoutePlanner.planRoute(dxf, stl)
        assertTrue(dxfToStl is RoutePlanResult.Supported)
        assertEquals(2, (dxfToStl as RoutePlanResult.Supported).steps.size)
        assertEquals(obj.id, dxfToStl.steps.first().targetFormatId)

        val dwgToSvg = ConversionRoutePlanner.planRoute(dwg, FormatRegistry.findById("SVG")!!)
        assertTrue(dwgToSvg is RoutePlanResult.Unsupported)
        assertTrue((dwgToSvg as RoutePlanResult.Unsupported).isDesktopOnly)

        val rarToZip = ConversionRoutePlanner.planRoute(rar, FormatRegistry.findById("ZIP")!!)
        assertTrue(rarToZip is RoutePlanResult.Unsupported)
        assertTrue((rarToZip as RoutePlanResult.Unsupported).isDesktopOnly)

        assertNotNull(ConversionRoutePlanner.compatibleTargetsFor(png).firstOrNull { it.id == "JPG" })
    }
}

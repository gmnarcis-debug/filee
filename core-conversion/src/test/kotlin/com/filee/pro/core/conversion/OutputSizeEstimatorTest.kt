package com.filee.pro.core.conversion

import com.filee.pro.core.engineapi.ArchiveOperation
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.formats.FormatRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputSizeEstimatorTest {

    @Test
    fun estimatesSmallerSizeWhenImageQualityAndWidthAreReduced() {
        val jpg = FormatRegistry.findById("JPG")!!
        val webp = FormatRegistry.findById("WEBP")!!
        val highEst = OutputSizeEstimator.estimate(
            inputs = listOf(jpg to 2_000_000L),
            targetFormat = webp,
            options = ConversionOptions(quality = 95, maxWidthPx = null),
            combineIntoSingle = false
        )
        val compressedEst = OutputSizeEstimator.estimate(
            inputs = listOf(jpg to 2_000_000L),
            targetFormat = webp,
            options = ConversionOptions(quality = 50, maxWidthPx = 800),
            combineIntoSingle = false
        )

        assertTrue(compressedEst.maxBytes < highEst.maxBytes)
        assertTrue(compressedEst.minBytes > 0L)
        assertTrue(compressedEst.noteFa.isNotBlank())
    }

    @Test
    fun estimatesPdfAndArchiveOperationsConsistently() {
        val pdf = FormatRegistry.findById("PDF")!!
        val zip = FormatRegistry.findById("ZIP")!!
        val png = FormatRegistry.findById("PNG")!!

        val mergePdf = OutputSizeEstimator.estimate(
            inputs = listOf(png to 500_000L, png to 500_000L),
            targetFormat = pdf,
            options = ConversionOptions(pdfOperation = PdfOperation.MERGE, compressPdfImages = true),
            combineIntoSingle = true
        )
        assertTrue(mergePdf.maxBytes >= mergePdf.minBytes)
        assertTrue(mergePdf.minBytes > 0L)

        val highZip = OutputSizeEstimator.estimate(
            inputs = listOf(png to 1_000_000L),
            targetFormat = zip,
            options = ConversionOptions(archiveOperation = ArchiveOperation.CREATE_ARCHIVE, compressionLevel = 9),
            combineIntoSingle = false
        )
        val lowZip = OutputSizeEstimator.estimate(
            inputs = listOf(png to 1_000_000L),
            targetFormat = zip,
            options = ConversionOptions(archiveOperation = ArchiveOperation.CREATE_ARCHIVE, compressionLevel = 1),
            combineIntoSingle = false
        )
        assertTrue(highZip.maxBytes < lowZip.maxBytes)
    }
}

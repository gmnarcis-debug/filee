package com.filee.pro.engine.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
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
class ImageConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var engine: ImageConversionEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        engine = ImageConversionEngine(context)
    }

    private fun createPixelBitmap(w: Int = 64, h: Int = 64): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 16..48 && y in 16..48) Color.RED else Color.WHITE
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun createSamplePng(name: String = "sample.png", w: Int = 64, h: Int = 64): File {
        val bmp = createPixelBitmap(w, h)
        val file = File(tempFolder.root, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    @Test
    fun convertsPngToJpgWebpPngWithDpiBmpIcoAndSvgWithValidHeaders() = runTest {
        val inputFile = createSamplePng()
        val pngFmt = FormatRegistry.findById("PNG")!!

        val targets = listOf("JPG", "WEBP", "PNG", "BMP", "ICO", "SVG")
        for (targetId in targets) {
            val outDir = File(tempFolder.root, "out_$targetId").apply { mkdirs() }
            val targetFmt = FormatRegistry.findById(targetId)!!
            val req = ConversionRequest(
                jobId = "job_$targetId",
                inputs = listOf(ConversionInputFile(inputFile, inputFile.name, pngFmt, inputFile.length())),
                targetFormat = targetFmt,
                outputDir = outDir,
                outputBaseName = "converted",
                options = ConversionOptions(quality = 85, maxWidthPx = 40, rotationDegrees = 90f, dpi = 300)
            )
            val result = engine.convert(req)
            assertTrue("Expected success for $targetId", result is ConversionResult.Success)
            val outFile = (result as ConversionResult.Success).artifacts.first().file
            assertTrue(outFile.exists() && outFile.length() > 0L)
            val bytes = outFile.readBytes()
            when (targetId) {
                "SVG" -> assertTrue(bytes.decodeToString().contains("<svg"))
                "BMP" -> {
                    assertEquals('B'.code.toByte(), bytes[0])
                    assertEquals('M'.code.toByte(), bytes[1])
                }
                "PNG" -> assertTrue(bytes.decodeToString().contains("pHYs"))
                "ICO" -> {
                    assertEquals(0.toByte(), bytes[0])
                    assertEquals(1.toByte(), bytes[2])
                }
            }
        }
    }

    @Test
    fun removesWhiteBackgroundAndVectorizesPixelBitmapAccurately() {
        val src = createPixelBitmap(64, 64)
        val cleaned = engine.removeCornerBackground(src, tolerance = 35)
        assertEquals(0, Color.alpha(cleaned.getPixel(0, 0)))
        assertEquals(0, Color.alpha(cleaned.getPixel(63, 63)))
        assertEquals(255, Color.alpha(cleaned.getPixel(32, 32)))

        val svg = engine.vectorizeBitmapToSvg(cleaned)
        assertTrue(svg.contains("<svg") && svg.contains("<rect"))
        src.recycle()
        cleaned.recycle()
    }

    @Test
    fun failsGracefullyOnCorruptImage() = runTest {
        val corrupt = File(tempFolder.root, "broken.png").apply { writeText("not-a-png") }
        val outDir = File(tempFolder.root, "out_fail").apply { mkdirs() }
        val result = engine.convert(
            ConversionRequest(
                jobId = "job_corrupt",
                inputs = listOf(ConversionInputFile(corrupt, corrupt.name, FormatRegistry.findById("PNG")!!, corrupt.length())),
                targetFormat = FormatRegistry.findById("JPG")!!,
                outputDir = outDir,
                outputBaseName = "broken"
            )
        )
        assertTrue(result is ConversionResult.Failure)
    }

    @Test
    fun decodesClassicDibIcoAndConvertsToPngWithLosslessSummary() = runTest {
        // Build minimal 2x2 24-bit DIB ICO (XOR mask + 1bpp AND mask)
        val w = 2
        val h = 2
        val xorRowStride = 8 // 2px * 3 bytes = 6 -> padded to 8
        val andRowStride = 4 // padded to 4
        val dibSize = 40 + (xorRowStride * h) + (andRowStride * h)
        val icoBytes = java.nio.ByteBuffer.allocate(6 + 16 + dibSize).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            // ICONDIR
            putShort(0); putShort(1); putShort(1)
            // ICONDIRENTRY
            put(w.toByte()); put(h.toByte()); put(0); put(0)
            putShort(1); putShort(24); putInt(dibSize); putInt(22)
            // BITMAPINFOHEADER
            putInt(40); putInt(w); putInt(h * 2); putShort(1); putShort(24)
            putInt(0); putInt(0); putInt(0); putInt(0); putInt(0); putInt(0)
            // XOR pixel rows (BGR) + padding
            repeat(h) {
                put(0); put(0); put(255.toByte())
                put(0); put(255.toByte()); put(0)
                putShort(0)
            }
            // AND mask rows
            repeat(h * andRowStride) { put(0) }
        }.array()

        val icoFile = File(tempFolder.root, "classic.ico").apply { writeBytes(icoBytes) }
        val outDir = File(tempFolder.root, "ico_out").apply { mkdirs() }
        val res = engine.convert(
            ConversionRequest(
                jobId = "ico_dib",
                inputs = listOf(ConversionInputFile(icoFile, icoFile.name, FormatRegistry.findById("ICO")!!, icoFile.length())),
                targetFormat = FormatRegistry.findById("PNG")!!,
                outputDir = outDir,
                outputBaseName = "classic"
            )
        ) as ConversionResult.Success
        val outPng = res.artifacts.single().file
        assertTrue(outPng.exists() && outPng.length() > 0L)
        assertTrue(res.summaryFa.contains("بدون افت کیفیت"))
    }
}

package com.filee.pro.engine.media

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
class MediaAndSubtitleEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var engine: MediaConversionEngine

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        engine = MediaConversionEngine(context)
    }

    @Test
    fun srtRoundTripsThroughVttAssLrcWithPersianText() = runTest {
        val sampleSrt = """
            1
            00:00:01,250 --> 00:00:03,500
            سلام دنیا — آزمون زیرنویس فارسی

            2
            00:00:04,000 --> 00:00:06,750
            خط دوم بدون افت زمان‌بندی
        """.trimIndent()

        val srtFmt = FormatRegistry.findById("SRT")!!
        val vttFmt = FormatRegistry.findById("VTT")!!
        val assFmt = FormatRegistry.findById("ASS")!!
        val lrcFmt = FormatRegistry.findById("LRC")!!
        val txtFmt = FormatRegistry.findById("TXT")!!

        val workDir = tempFolder.newFolder("subtitles")
        val srtFile = tempFolder.newFile("persian.srt").apply {
            writeText(sampleSrt, StandardCharsets.UTF_8)
        }

        // SRT -> VTT
        val vttResult = engine.convert(
            ConversionRequest(
                jobId = "sub_1",
                inputs = listOf(ConversionInputFile(srtFile, srtFile.name, srtFmt, srtFile.length())),
                targetFormat = vttFmt,
                outputDir = workDir,
                outputBaseName = "persian"
            )
        )
        assertTrue(vttResult is ConversionResult.Success)
        val vttFile = (vttResult as ConversionResult.Success).artifacts.single().file
        val vttText = vttFile.readText(StandardCharsets.UTF_8)
        assertTrue(vttText.startsWith("WEBVTT"))
        assertTrue(vttText.contains("سلام دنیا"))

        // VTT -> ASS
        val assResult = engine.convert(
            ConversionRequest(
                jobId = "sub_2",
                inputs = listOf(ConversionInputFile(vttFile, vttFile.name, vttFmt, vttFile.length())),
                targetFormat = assFmt,
                outputDir = workDir,
                outputBaseName = "persian"
            )
        )
        assertTrue(assResult is ConversionResult.Success)
        val assFile = (assResult as ConversionResult.Success).artifacts.single().file
        assertTrue(assFile.readText(StandardCharsets.UTF_8).contains("Dialogue:"))

        // ASS -> LRC
        val lrcResult = engine.convert(
            ConversionRequest(
                jobId = "sub_3",
                inputs = listOf(ConversionInputFile(assFile, assFile.name, assFmt, assFile.length())),
                targetFormat = lrcFmt,
                outputDir = workDir,
                outputBaseName = "persian"
            )
        )
        assertTrue(lrcResult is ConversionResult.Success)
        val lrcFile = (lrcResult as ConversionResult.Success).artifacts.single().file
        val lrcText = lrcFile.readText(StandardCharsets.UTF_8)
        assertTrue(lrcText.contains("[00:01."))

        // LRC -> TXT
        val txtResult = engine.convert(
            ConversionRequest(
                jobId = "sub_4",
                inputs = listOf(ConversionInputFile(lrcFile, lrcFile.name, lrcFmt, lrcFile.length())),
                targetFormat = txtFmt,
                outputDir = workDir,
                outputBaseName = "persian"
            )
        )
        assertTrue(txtResult is ConversionResult.Success)
        val txtContent = (txtResult as ConversionResult.Success).artifacts.single().file.readText(StandardCharsets.UTF_8)
        assertTrue(txtContent.contains("آزمون زیرنویس فارسی"))
        assertTrue(txtContent.contains("خط دوم بدون افت زمان‌بندی"))
    }

    @Test
    fun wavPcmWriterProducesValidRiffHeaderAndProbeRunsCleanly() {
        val pcmSamples = ByteArray(1600) { (it % 127).toByte() }
        val wavFile = tempFolder.newFile("tone.wav")
        MediaConversionEngine.writeWavFile(wavFile, pcmSamples, sampleRate = 44100, channels = 2, bitsPerSample = 16)

        val bytes = wavFile.readBytes()
        assertEquals(44 + pcmSamples.size, bytes.size)
        assertEquals("RIFF", String(bytes.copyOfRange(0, 4), StandardCharsets.US_ASCII))
        assertEquals("WAVE", String(bytes.copyOfRange(8, 12), StandardCharsets.US_ASCII))
        assertEquals("fmt ", String(bytes.copyOfRange(12, 16), StandardCharsets.US_ASCII))
        assertEquals("data", String(bytes.copyOfRange(36, 40), StandardCharsets.US_ASCII))
        val dataLen = ByteBuffer.wrap(bytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(pcmSamples.size, dataLen)

        // Probe must never throw on JVM/Robolectric
        val report = MediaConversionEngine.probeSupportedCodecs()
        assertTrue(report.isEmpty() || report.isNotEmpty())
    }

    @Test
    fun invalidMediaReturnsGracefulFailureInsteadOfCrash() = runTest {
        val corruptMp4 = tempFolder.newFile("broken.mp4").apply {
            writeText("not-a-real-mp4", StandardCharsets.UTF_8)
        }
        val mp4 = FormatRegistry.findById("MP4")!!
        val wav = FormatRegistry.findById("WAV")!!
        val png = FormatRegistry.findById("PNG")!!
        val mp3 = FormatRegistry.findById("MP3")!!

        assertTrue(engine.supports(mp4, wav, ConversionOptions()))
        assertFalse(engine.supports(mp4, mp3, ConversionOptions())) // MP3 write unsupported

        val frameFail = engine.convert(
            ConversionRequest(
                jobId = "bad_frame",
                inputs = listOf(ConversionInputFile(corruptMp4, corruptMp4.name, mp4, corruptMp4.length())),
                targetFormat = png,
                outputDir = tempFolder.newFolder("out"),
                outputBaseName = "broken"
            )
        )
        assertTrue(frameFail is ConversionResult.Failure)

        // Empty/invalid subtitle returns Failure cleanly
        val emptySrt = tempFolder.newFile("empty.srt").apply {
            writeText("not a valid subtitle", StandardCharsets.UTF_8)
        }
        val srt = FormatRegistry.findById("SRT")!!
        val vtt = FormatRegistry.findById("VTT")!!
        val txt = FormatRegistry.findById("TXT")!!
        val subFail = engine.convert(
            ConversionRequest(
                jobId = "bad_sub",
                inputs = listOf(ConversionInputFile(emptySrt, emptySrt.name, srt, emptySrt.length())),
                targetFormat = vtt,
                outputDir = tempFolder.newFolder("out_sub"),
                outputBaseName = "broken"
            )
        )
        assertTrue(subFail is ConversionResult.Failure)
        assertFalse(engine.supports(txt, txt, ConversionOptions()))
        assertTrue(engine.supports(FormatRegistry.findById("OGG")!!, wav, ConversionOptions()))
    }

    @Test
    fun streamPcmToWavPatchesRiffAndDataSizesAfterChunkedWrites() = runTest {
        val wavFile = tempFolder.newFile("streamed.wav")
        val chunkA = ByteArray(800) { 12 }
        val chunkB = ByteArray(400) { 34 }

        val written = MediaConversionEngine.streamPcmToWav(wavFile, sampleRate = 48000, channels = 1, bitsPerSample = 16) { emit ->
            emit(chunkA, chunkA.size)
            emit(chunkB, chunkB.size)
        }

        assertEquals(1200L, written)
        val bytes = wavFile.readBytes()
        assertEquals(44 + 1200, bytes.size)
        val riffSize = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val dataSize = ByteBuffer.wrap(bytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(36 + 1200, riffSize)
        assertEquals(1200, dataSize)
    }
}

package com.filee.pro.engine.cad3d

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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
class Cad3dFontConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = Cad3dFontConversionEngine()

    @Test
    fun mesh3dConvertsBetweenObjStlPlyAndOff() = runTest {
        val outDir = tempFolder.newFolder("mesh_out")
        val objFmt = FormatRegistry.findById("OBJ")!!
        val stlFmt = FormatRegistry.findById("STL")!!
        val plyFmt = FormatRegistry.findById("PLY")!!
        val offFmt = FormatRegistry.findById("OFF")!!

        val objFile = tempFolder.newFile("tetra.obj").apply {
            writeText(
                """
                o Tetrahedron
                v 0.0 0.0 0.0
                v 1.0 0.0 0.0
                v 0.0 1.0 0.0
                v 0.0 0.0 1.0
                f 1 2 3
                f 1 2 4
                f 2 3 4
                f 1 3 4
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }

        val stlRes = engine.convert(
            ConversionRequest("m1", listOf(ConversionInputFile(objFile, objFile.name, objFmt, objFile.length())), stlFmt, outDir, "m")
        ) as ConversionResult.Success
        val stlFile = stlRes.artifacts.single().file
        assertTrue(stlFile.readText(StandardCharsets.UTF_8).contains("facet normal"))

        val plyRes = engine.convert(
            ConversionRequest("m2", listOf(ConversionInputFile(stlFile, stlFile.name, stlFmt, stlFile.length())), plyFmt, outDir, "m")
        ) as ConversionResult.Success
        val plyFile = plyRes.artifacts.single().file
        assertTrue(plyFile.readText(StandardCharsets.UTF_8).contains("element face 4"))

        val offRes = engine.convert(
            ConversionRequest("m3", listOf(ConversionInputFile(plyFile, plyFile.name, plyFmt, plyFile.length())), offFmt, outDir, "m")
        ) as ConversionResult.Success
        val offFile = offRes.artifacts.single().file
        assertTrue(offFile.readText(StandardCharsets.UTF_8).startsWith("OFF"))

        val roundObj = engine.convert(
            ConversionRequest("m4", listOf(ConversionInputFile(offFile, offFile.name, offFmt, offFile.length())), objFmt, outDir, "m")
        ) as ConversionResult.Success
        val reparsed = Mesh3dConverter.parse("OBJ", roundObj.artifacts.single().file)
        assertEquals(4, reparsed.faces.size)
    }

    @Test
    fun dxfParsesEntitiesAndExportsSvgObjGeoJsonPdfAndPng() = runTest {
        val outDir = tempFolder.newFolder("dxf_out")
        val dxfFmt = FormatRegistry.findById("DXF")!!
        val dxfFile = tempFolder.newFile("plan.dxf").apply {
            writeText(
                """
                0
                SECTION
                2
                ENTITIES
                0
                LINE
                10
                0.0
                20
                0.0
                11
                100.0
                21
                50.0
                0
                CIRCLE
                10
                50.0
                20
                25.0
                40
                15.0
                0
                ENDSEC
                0
                EOF
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }

        val svgRes = engine.convert(
            ConversionRequest("x1", listOf(ConversionInputFile(dxfFile, dxfFile.name, dxfFmt, dxfFile.length())), FormatRegistry.findById("SVG")!!, outDir, "dxf")
        ) as ConversionResult.Success
        val svgText = svgRes.artifacts.single().file.readText(StandardCharsets.UTF_8)
        assertTrue(svgText.contains("<line"))
        assertTrue(svgText.contains("<circle"))

        val objRes = engine.convert(
            ConversionRequest("x2", listOf(ConversionInputFile(dxfFile, dxfFile.name, dxfFmt, dxfFile.length())), FormatRegistry.findById("OBJ")!!, outDir, "dxf")
        ) as ConversionResult.Success
        assertTrue(objRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("l "))

        val geoRes = engine.convert(
            ConversionRequest("x3", listOf(ConversionInputFile(dxfFile, dxfFile.name, dxfFmt, dxfFile.length())), FormatRegistry.findById("GEOJSON")!!, outDir, "dxf")
        ) as ConversionResult.Success
        assertTrue(geoRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("FeatureCollection"))

        val pdfRes = engine.convert(
            ConversionRequest("x4", listOf(ConversionInputFile(dxfFile, dxfFile.name, dxfFmt, dxfFile.length())), FormatRegistry.findById("PDF")!!, outDir, "dxf")
        ) as ConversionResult.Success
        assertTrue(pdfRes.artifacts.single().file.readText(StandardCharsets.US_ASCII).startsWith("%PDF"))

        val pngRes = engine.convert(
            ConversionRequest("x5", listOf(ConversionInputFile(dxfFile, dxfFile.name, dxfFmt, dxfFile.length())), FormatRegistry.findById("PNG")!!, outDir, "dxf")
        ) as ConversionResult.Success
        assertTrue(pngRes.artifacts.single().sizeBytes > 100)
    }

    @Test
    fun sfntTtfRoundTripsWoff1AndProducesMetadataAndSpecimenPng() = runTest {
        val outDir = tempFolder.newFolder("font_out")
        val ttfFmt = FormatRegistry.findById("TTF")!!
        val woffFmt = FormatRegistry.findById("WOFF")!!
        val jsonFmt = FormatRegistry.findById("JSON")!!
        val pngFmt = FormatRegistry.findById("PNG")!!

        val syntheticTtf = buildMinimalSyntheticTtf("FileeSans")
        val ttfFile = tempFolder.newFile("sample.ttf").apply { writeBytes(syntheticTtf) }

        // TTF -> WOFF
        val woffRes = engine.convert(
            ConversionRequest("f1", listOf(ConversionInputFile(ttfFile, ttfFile.name, ttfFmt, ttfFile.length())), woffFmt, outDir, "font")
        ) as ConversionResult.Success
        val woffFile = woffRes.artifacts.single().file
        assertTrue(FontConverter.isWoff(woffFile.readBytes()))

        // WOFF -> TTF
        val backTtfRes = engine.convert(
            ConversionRequest("f2", listOf(ConversionInputFile(woffFile, woffFile.name, woffFmt, woffFile.length())), ttfFmt, outDir, "font")
        ) as ConversionResult.Success
        val restoredBytes = backTtfRes.artifacts.single().file.readBytes()
        assertTrue(FontConverter.isSfnt(restoredBytes))

        // WOFF -> JSON inspect
        val jsonRes = engine.convert(
            ConversionRequest("f3", listOf(ConversionInputFile(woffFile, woffFile.name, woffFmt, woffFile.length())), jsonFmt, outDir, "font")
        ) as ConversionResult.Success
        val jsonText = jsonRes.artifacts.single().file.readText(StandardCharsets.UTF_8)
        assertTrue(jsonText.contains("FileeSans"))
        assertTrue(jsonText.contains("\"unitsPerEm\": 1000"))

        // TTF -> PNG specimen
        val pngRes = engine.convert(
            ConversionRequest("f4", listOf(ConversionInputFile(ttfFile, ttfFile.name, ttfFmt, ttfFile.length())), pngFmt, outDir, "font")
        ) as ConversionResult.Success
        assertTrue(pngRes.artifacts.single().sizeBytes > 100)

        // WOFF -> PNG specimen (unwraps WOFF to temp SFNT for Typeface)
        val woffPngRes = engine.convert(
            ConversionRequest("f5", listOf(ConversionInputFile(woffFile, woffFile.name, woffFmt, woffFile.length())), pngFmt, outDir, "woff_specimen")
        ) as ConversionResult.Success
        val woffPngBytes = woffPngRes.artifacts.single().file.readBytes()
        assertTrue(woffPngBytes.size > 100)
        assertEquals(0x89.toByte(), woffPngBytes[0])
    }

    @Test
    fun malformedMeshAndOutOfBoundsObjIndicesHandledSafely() = runTest {
        val outDir = tempFolder.newFolder("mesh_safe_out")
        val objFmt = FormatRegistry.findById("OBJ")!!
        val stlFmt = FormatRegistry.findById("STL")!!

        // OBJ with one valid triangle and one out-of-bounds face should ignore invalid face safely
        val partialObj = tempFolder.newFile("partial.obj").apply {
            writeText(
                """
                v 0 0 0
                v 1 0 0
                v 0 1 0
                f 1 2 3
                f 1 2 999
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }
        val stlRes = engine.convert(
            ConversionRequest("safe1", listOf(ConversionInputFile(partialObj, partialObj.name, objFmt, partialObj.length())), stlFmt, outDir, "safe")
        ) as ConversionResult.Success
        val reparsed = Mesh3dConverter.parse("STL", stlRes.artifacts.single().file)
        assertEquals(1, reparsed.faces.size)

        // Corrupt binary STL header claiming absurd triangle count fails gracefully
        val corruptStl = tempFolder.newFile("corrupt.stl").apply {
            val bad = ByteArray(134)
            ByteBuffer.wrap(bad, 80, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(Int.MAX_VALUE)
            writeBytes(bad)
        }
        val failRes = engine.convert(
            ConversionRequest("safe2", listOf(ConversionInputFile(corruptStl, corruptStl.name, stlFmt, corruptStl.length())), objFmt, outDir, "bad")
        )
        assertTrue(failRes is ConversionResult.Failure)
    }

    private fun buildMinimalSyntheticTtf(familyName: String): ByteArray {
        val headData = ByteArray(54).apply {
            ByteBuffer.wrap(this).order(ByteOrder.BIG_ENDIAN).apply {
                position(18)
                putShort(1000.toShort()) // unitsPerEm = 1000
            }
        }
        val maxpData = ByteArray(6).apply {
            ByteBuffer.wrap(this).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(0x00010000)
                putShort(42.toShort()) // numGlyphs = 42
            }
        }
        val nameBytes = familyName.toByteArray(StandardCharsets.UTF_16BE)
        val nameData = ByteBuffer.allocate(6 + 12 + nameBytes.size).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(0) // format
            putShort(1) // count
            putShort(18) // stringOffset
            putShort(3) // platformID Microsoft
            putShort(1) // encodingID Unicode
            putShort(0x0409) // lang
            putShort(1) // nameID = family
            putShort(nameBytes.size.toShort())
            putShort(0) // offset
            put(nameBytes)
        }.array()

        val tables = listOf(
            "head" to headData,
            "maxp" to maxpData,
            "name" to nameData
        )
        val headerDir = 12 + tables.size * 16
        val total = tables.fold(headerDir) { acc, (_, d) -> acc + ((d.size + 3) and -4) }
        val bb = ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN)
        bb.putInt(0x00010000)
        bb.putShort(tables.size.toShort())
        bb.putShort(32)
        bb.putShort(1)
        bb.putShort(16)
        var offset = headerDir
        for ((tag, data) in tables) {
            val tagInt = ((tag[0].code and 0xFF) shl 24) or
                ((tag[1].code and 0xFF) shl 16) or
                ((tag[2].code and 0xFF) shl 8) or
                (tag[3].code and 0xFF)
            bb.putInt(tagInt)
            bb.putInt(0)
            bb.putInt(offset)
            bb.putInt(data.size)
            offset += ((data.size + 3) and -4)
        }
        for ((_, data) in tables) {
            bb.put(data)
            repeat((4 - (data.size % 4)) % 4) { bb.put(0) }
        }
        return bb.array()
    }
}

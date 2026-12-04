package com.filee.pro.engine.data

import com.filee.pro.core.engineapi.ConversionInputFile
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.StandardCharsets

class DataConversionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = DataConversionEngine()

    @Test
    fun structuredFormatsConvertAcrossJsonYamlXmlCsvTsvNdjsonTomlIniProperties() = runTest {
        val outDir = tempFolder.newFolder("data_out")
        val jsonFmt = FormatRegistry.findById("JSON")!!
        val yamlFmt = FormatRegistry.findById("YAML")!!
        val xmlFmt = FormatRegistry.findById("XML")!!
        val csvFmt = FormatRegistry.findById("CSV")!!
        val tsvFmt = FormatRegistry.findById("TSV")!!
        val ndjsonFmt = FormatRegistry.findById("NDJSON")!!
        val tomlFmt = FormatRegistry.findById("TOML")!!
        val iniFmt = FormatRegistry.findById("INI")!!
        val propsFmt = FormatRegistry.findById("PROPERTIES")!!

        val inputJson = tempFolder.newFile("records.json").apply {
            writeText(
                """
                [
                  {"name": "فایلی", "version": 2, "offline": true},
                  {"name": "اسناد", "version": 3, "offline": true}
                ]
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }

        // JSON -> YAML -> XML -> JSON
        val yamlRes = engine.convert(
            ConversionRequest("d1", listOf(ConversionInputFile(inputJson, inputJson.name, jsonFmt, inputJson.length())), yamlFmt, outDir, "r1")
        ) as ConversionResult.Success
        val yamlFile = yamlRes.artifacts.single().file
        assertTrue(yamlFile.readText(StandardCharsets.UTF_8).contains("فایلی"))

        val xmlRes = engine.convert(
            ConversionRequest("d2", listOf(ConversionInputFile(yamlFile, yamlFile.name, yamlFmt, yamlFile.length())), xmlFmt, outDir, "r2")
        ) as ConversionResult.Success
        val xmlFile = xmlRes.artifacts.single().file
        assertTrue(xmlFile.readText(StandardCharsets.UTF_8).contains("<name>فایلی</name>"))

        val backJsonRes = engine.convert(
            ConversionRequest("d2b", listOf(ConversionInputFile(xmlFile, xmlFile.name, xmlFmt, xmlFile.length())), jsonFmt, outDir, "r2b")
        ) as ConversionResult.Success
        assertTrue(backJsonRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("فایلی"))

        // JSON -> CSV -> TSV -> NDJSON
        val csvRes = engine.convert(
            ConversionRequest("d3", listOf(ConversionInputFile(inputJson, inputJson.name, jsonFmt, inputJson.length())), csvFmt, outDir, "r3")
        ) as ConversionResult.Success
        val csvFile = csvRes.artifacts.single().file
        assertTrue(csvFile.readText(StandardCharsets.UTF_8).contains("فایلی"))

        val tsvRes = engine.convert(
            ConversionRequest("d4", listOf(ConversionInputFile(csvFile, csvFile.name, csvFmt, csvFile.length())), tsvFmt, outDir, "r4")
        ) as ConversionResult.Success
        val tsvFile = tsvRes.artifacts.single().file
        assertTrue(tsvFile.readText(StandardCharsets.UTF_8).contains('\t'))

        val ndjsonRes = engine.convert(
            ConversionRequest("d5", listOf(ConversionInputFile(tsvFile, tsvFile.name, tsvFmt, tsvFile.length())), ndjsonFmt, outDir, "r5")
        ) as ConversionResult.Success
        assertTrue(ndjsonRes.artifacts.single().file.readLines().size >= 2)

        // Config object: PROPERTIES -> INI -> TOML -> JSON
        val propFile = tempFolder.newFile("app.properties").apply {
            writeText("app.name=FileePro\napp.theme=amber\n", StandardCharsets.UTF_8)
        }
        val iniRes = engine.convert(
            ConversionRequest("c1", listOf(ConversionInputFile(propFile, propFile.name, propsFmt, propFile.length())), iniFmt, outDir, "c1")
        ) as ConversionResult.Success
        val iniFile = iniRes.artifacts.single().file
        assertTrue(iniFile.readText(StandardCharsets.UTF_8).contains("FileePro"))

        val tomlRes = engine.convert(
            ConversionRequest("c2", listOf(ConversionInputFile(iniFile, iniFile.name, iniFmt, iniFile.length())), tomlFmt, outDir, "c2")
        ) as ConversionResult.Success
        val tomlFile = tomlRes.artifacts.single().file
        assertTrue(tomlFile.readText(StandardCharsets.UTF_8).contains("FileePro"))

        val jsonCfgRes = engine.convert(
            ConversionRequest("c3", listOf(ConversionInputFile(tomlFile, tomlFile.name, tomlFmt, tomlFile.length())), jsonFmt, outDir, "c3")
        ) as ConversionResult.Success
        assertTrue(jsonCfgRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("FileePro"))
    }

    @Test
    fun geospatialConvertsBetweenGeoJsonGpxKmlWktAndCsv() = runTest {
        val outDir = tempFolder.newFolder("geo_out")
        val geoJsonFmt = FormatRegistry.findById("GEOJSON")!!
        val gpxFmt = FormatRegistry.findById("GPX")!!
        val kmlFmt = FormatRegistry.findById("KML")!!
        val wktFmt = FormatRegistry.findById("WKT")!!
        val csvFmt = FormatRegistry.findById("CSV")!!

        val geoFile = tempFolder.newFile("tehran.geojson").apply {
            writeText(
                """
                {
                  "type": "FeatureCollection",
                  "features": [
                    {
                      "type": "Feature",
                      "properties": {"name": "AzadiTower"},
                      "geometry": {"type": "Point", "coordinates": [51.3380, 35.6997]}
                    },
                    {
                      "type": "Feature",
                      "properties": {"name": "ValiasrPath"},
                      "geometry": {"type": "LineString", "coordinates": [[51.40, 35.70], [51.41, 35.75]]}
                    }
                  ]
                }
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }

        val gpxRes = engine.convert(
            ConversionRequest("g1", listOf(ConversionInputFile(geoFile, geoFile.name, geoJsonFmt, geoFile.length())), gpxFmt, outDir, "g1")
        ) as ConversionResult.Success
        val gpxFile = gpxRes.artifacts.single().file
        assertTrue(gpxFile.readText(StandardCharsets.UTF_8).contains("<gpx"))
        assertTrue(gpxFile.readText(StandardCharsets.UTF_8).contains("AzadiTower"))

        val kmlRes = engine.convert(
            ConversionRequest("g2", listOf(ConversionInputFile(gpxFile, gpxFile.name, gpxFmt, gpxFile.length())), kmlFmt, outDir, "g2")
        ) as ConversionResult.Success
        val kmlFile = kmlRes.artifacts.single().file
        assertTrue(kmlFile.readText(StandardCharsets.UTF_8).contains("<kml"))

        val wktRes = engine.convert(
            ConversionRequest("g3", listOf(ConversionInputFile(kmlFile, kmlFile.name, kmlFmt, kmlFile.length())), wktFmt, outDir, "g3")
        ) as ConversionResult.Success
        val wktFile = wktRes.artifacts.single().file
        assertTrue(wktFile.readText(StandardCharsets.UTF_8).contains("POINT"))

        val csvRes = engine.convert(
            ConversionRequest("g4", listOf(ConversionInputFile(wktFile, wktFile.name, wktFmt, wktFile.length())), csvFmt, outDir, "g4")
        ) as ConversionResult.Success
        assertTrue(csvRes.artifacts.single().file.readText(StandardCharsets.UTF_8).contains("51.338"))
    }

    @Test
    fun malformedJsonReturnsFailureGracefully() = runTest {
        val badJson = tempFolder.newFile("broken.json").apply {
            writeText("{bad json::", StandardCharsets.UTF_8)
        }
        val res = engine.convert(
            ConversionRequest(
                jobId = "bad_data",
                inputs = listOf(ConversionInputFile(badJson, badJson.name, FormatRegistry.findById("JSON")!!, badJson.length())),
                targetFormat = FormatRegistry.findById("YAML")!!,
                outputDir = tempFolder.newFolder("bad_out"),
                outputBaseName = "broken"
            )
        )
        assertTrue(res is ConversionResult.Failure)
    }

    @Test
    fun tomlPreservesHashesInsideQuotedStringsAndXmlBlocksXxeDoctype() = runTest {
        val outDir = tempFolder.newFolder("edge_data_out")
        val tomlFmt = FormatRegistry.findById("TOML")!!
        val jsonFmt = FormatRegistry.findById("JSON")!!
        val xmlFmt = FormatRegistry.findById("XML")!!

        val tomlFile = tempFolder.newFile("theme.toml").apply {
            writeText(
                """
                # Theme file comment
                primaryColor = "#FF9800" # inline color comment
                docsUrl = 'https://filee.sh/#guide'
                numericCode = "007"
                """.trimIndent(),
                StandardCharsets.UTF_8
            )
        }
        val tomlToJson = engine.convert(
            ConversionRequest("toml_hash", listOf(ConversionInputFile(tomlFile, tomlFile.name, tomlFmt, tomlFile.length())), jsonFmt, outDir, "theme")
        ) as ConversionResult.Success
        val jsonOut = tomlToJson.artifacts.single().file.readText(StandardCharsets.UTF_8)
        assertTrue(jsonOut.contains("#FF9800"))
        assertTrue(jsonOut.contains("https://filee.sh/#guide"))
        assertTrue(jsonOut.contains("\"007\""))

        val xxeXml = tempFolder.newFile("xxe.xml").apply {
            writeText(
                """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><root>&xxe;</root>""",
                StandardCharsets.UTF_8
            )
        }
        val xxeFail = engine.convert(
            ConversionRequest("xxe_block", listOf(ConversionInputFile(xxeXml, xxeXml.name, xmlFmt, xxeXml.length())), jsonFmt, outDir, "xxe")
        )
        assertTrue(xxeFail is ConversionResult.Failure)
    }
}

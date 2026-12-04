package com.filee.pro.engine.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

data class GeoPoint(val lat: Double, val lon: Double, val ele: Double? = null)

data class GeoFeature(
    val name: String,
    val geometryType: String, // "Point", "LineString", "Polygon"
    val points: List<GeoPoint>
)

object GeospatialConverter {

    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun convert(rawText: String, sourceFormatId: String, targetFormatId: String): String {
        val features = parse(rawText.removePrefix("\uFEFF"), sourceFormatId)
        return format(features, targetFormatId)
    }

    fun parse(raw: String, formatId: String): List<GeoFeature> = when (formatId) {
        "GEOJSON" -> parseGeoJson(raw)
        "GPX" -> parseGpx(raw)
        "KML" -> parseKml(raw)
        "WKT" -> parseWkt(raw)
        "CSV" -> parseGeoCsv(raw)
        else -> emptyList()
    }

    fun format(features: List<GeoFeature>, formatId: String): String = when (formatId) {
        "GEOJSON" -> formatGeoJson(features)
        "GPX" -> formatGpx(features)
        "KML" -> formatKml(features)
        "WKT" -> formatWkt(features)
        "CSV" -> formatGeoCsv(features)
        else -> error("Unsupported geospatial target: $formatId")
    }

    private fun parseGeoJson(raw: String): List<GeoFeature> {
        val root = prettyJson.parseToJsonElement(raw).jsonObject
        val featuresArray = when (root["type"]?.jsonPrimitive?.content) {
            "FeatureCollection" -> root["features"]?.jsonArray ?: JsonArray(emptyList())
            "Feature" -> JsonArray(listOf(root))
            else -> return emptyList()
        }
        return featuresArray.mapIndexedNotNull { idx, elem ->
            val obj = elem.jsonObject
            val props = obj["properties"] as? JsonObject
            val name = props?.get("name")?.jsonPrimitive?.content ?: "Feature_${idx + 1}"
            val geom = obj["geometry"] as? JsonObject ?: return@mapIndexedNotNull null
            val gType = geom["type"]?.jsonPrimitive?.content ?: return@mapIndexedNotNull null
            val coords = geom["coordinates"] ?: return@mapIndexedNotNull null
            val points = when (gType) {
                "Point" -> listOfNotNull(parseCoordArray(coords.jsonArray))
                "LineString" -> coords.jsonArray.mapNotNull { parseCoordArray(it.jsonArray) }
                "Polygon" -> coords.jsonArray.firstOrNull()?.jsonArray?.mapNotNull { parseCoordArray(it.jsonArray) }.orEmpty()
                else -> emptyList()
            }
            if (points.isEmpty()) null else GeoFeature(name, gType, points)
        }
    }

    private fun parseCoordArray(arr: JsonArray): GeoPoint? {
        if (arr.size < 2) return null
        val lon = arr[0].jsonPrimitive.doubleOrNull ?: return null
        val lat = arr[1].jsonPrimitive.doubleOrNull ?: return null
        val ele = arr.getOrNull(2)?.jsonPrimitive?.doubleOrNull
        return GeoPoint(lat = lat, lon = lon, ele = ele)
    }

    private fun parseXmlDoc(raw: String): Document {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        return dbf.newDocumentBuilder().parse(InputSource(StringReader(raw)))
    }

    private fun firstDirectChildText(el: Element, localName: String): String? {
        val list = el.childNodes
        for (i in 0 until list.length) {
            val node = list.item(i)
            if (node is Element && node.tagName.substringAfter(':').equals(localName, ignoreCase = true)) {
                return node.textContent?.trim()
            }
        }
        return null
    }

    private fun collectElements(doc: Document, targetLocalName: String): List<Element> {
        val out = mutableListOf<Element>()
        val all = doc.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val el = all.item(i) as? Element ?: continue
            if (el.tagName.substringAfter(':').equals(targetLocalName, ignoreCase = true)) {
                out.add(el)
            }
        }
        return out
    }

    private fun parseGpx(raw: String): List<GeoFeature> {
        val doc = parseXmlDoc(raw)
        val features = mutableListOf<GeoFeature>()

        for (wpt in collectElements(doc, "wpt")) {
            val lat = wpt.getAttribute("lat").toDoubleOrNull() ?: continue
            val lon = wpt.getAttribute("lon").toDoubleOrNull() ?: continue
            val ele = firstDirectChildText(wpt, "ele")?.toDoubleOrNull()
            val name = firstDirectChildText(wpt, "name").orEmpty().ifBlank { "Waypoint" }
            features.add(GeoFeature(name = name, geometryType = "Point", points = listOf(GeoPoint(lat, lon, ele))))
        }

        for (trk in collectElements(doc, "trk") + collectElements(doc, "rte")) {
            val name = firstDirectChildText(trk, "name").orEmpty().ifBlank { "Track" }
            val pts = mutableListOf<GeoPoint>()
            val nested = trk.getElementsByTagName("*")
            for (i in 0 until nested.length) {
                val ptEl = nested.item(i) as? Element ?: continue
                val local = ptEl.tagName.substringAfter(':').lowercase(Locale.US)
                if (local == "trkpt" || local == "rtept") {
                    val lat = ptEl.getAttribute("lat").toDoubleOrNull()
                    val lon = ptEl.getAttribute("lon").toDoubleOrNull()
                    val ele = firstDirectChildText(ptEl, "ele")?.toDoubleOrNull()
                    if (lat != null && lon != null) pts.add(GeoPoint(lat, lon, ele))
                }
            }
            if (pts.isNotEmpty()) {
                features.add(GeoFeature(name = name, geometryType = "LineString", points = pts))
            }
        }
        return features
    }

    private fun parseKml(raw: String): List<GeoFeature> {
        val doc = parseXmlDoc(raw)
        val features = mutableListOf<GeoFeature>()

        for (pm in collectElements(doc, "placemark")) {
            val name = firstDirectChildText(pm, "name").orEmpty().ifBlank { "Placemark" }
            val hasPolygon = pm.getElementsByTagName("*").let { nodes ->
                (0 until nodes.length).any { (nodes.item(it) as? Element)?.tagName?.substringAfter(':')?.equals("polygon", true) == true }
            }
            val hasLine = pm.getElementsByTagName("*").let { nodes ->
                (0 until nodes.length).any { (nodes.item(it) as? Element)?.tagName?.substringAfter(':')?.equals("linestring", true) == true }
            }
            val geomType = when {
                hasPolygon -> "Polygon"
                hasLine -> "LineString"
                else -> "Point"
            }

            val coordsRaw = StringBuilder()
            val nodes = pm.getElementsByTagName("*")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                if (el.tagName.substringAfter(':').equals("coordinates", ignoreCase = true)) {
                    coordsRaw.append(' ').append(el.textContent.orEmpty())
                }
            }
            val pts = coordsRaw.toString().trim().split(Regex("""\s+""")).mapNotNull { token ->
                val parts = token.split(',')
                if (parts.size >= 2) {
                    val lon = parts[0].toDoubleOrNull()
                    val lat = parts[1].toDoubleOrNull()
                    val ele = parts.getOrNull(2)?.toDoubleOrNull()
                    if (lat != null && lon != null) GeoPoint(lat, lon, ele) else null
                } else null
            }
            if (pts.isNotEmpty()) {
                features.add(GeoFeature(name = name, geometryType = geomType, points = pts))
            }
        }
        return features
    }

    private fun parseWkt(raw: String): List<GeoFeature> {
        val features = mutableListOf<GeoFeature>()
        raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, line ->
            val upper = line.uppercase(Locale.US)
            val body = line.substringAfter('(', "").substringBeforeLast(')', "").trim()
            val cleanBody = body.trim('(', ')')
            val pts = cleanBody.split(',').mapNotNull { pair ->
                val nums = pair.trim().split(Regex("""\s+"""))
                val lon = nums.getOrNull(0)?.toDoubleOrNull()
                val lat = nums.getOrNull(1)?.toDoubleOrNull()
                val ele = nums.getOrNull(2)?.toDoubleOrNull()
                if (lat != null && lon != null) GeoPoint(lat, lon, ele) else null
            }
            val type = when {
                upper.startsWith("POLYGON") -> "Polygon"
                upper.startsWith("LINESTRING") -> "LineString"
                else -> "Point"
            }
            if (pts.isNotEmpty()) features.add(GeoFeature("WKT_${idx + 1}", type, pts))
        }
        return features
    }

    private fun parseGeoCsv(raw: String): List<GeoFeature> {
        val lines = raw.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val headers = lines.first().split(',').map { it.trim().lowercase(Locale.US) }
        val latIdx = headers.indexOfFirst { it in setOf("lat", "latitude", "y") }.takeIf { it >= 0 } ?: 1
        val lonIdx = headers.indexOfFirst { it in setOf("lon", "lng", "longitude", "x") }.takeIf { it >= 0 } ?: 2
        val nameIdx = headers.indexOfFirst { it in setOf("name", "title", "id") }.takeIf { it >= 0 } ?: 0
        val eleIdx = headers.indexOfFirst { it in setOf("ele", "elevation", "alt", "z") }

        return lines.drop(1).mapIndexedNotNull { idx, row ->
            val cols = row.split(',').map { it.trim() }
            val lat = cols.getOrNull(latIdx)?.toDoubleOrNull() ?: return@mapIndexedNotNull null
            val lon = cols.getOrNull(lonIdx)?.toDoubleOrNull() ?: return@mapIndexedNotNull null
            val ele = if (eleIdx >= 0) cols.getOrNull(eleIdx)?.toDoubleOrNull() else null
            val name = cols.getOrNull(nameIdx)?.ifBlank { null } ?: "Point_${idx + 1}"
            GeoFeature(name, "Point", listOf(GeoPoint(lat, lon, ele)))
        }
    }

    private fun formatGeoJson(features: List<GeoFeature>): String {
        val fc = buildJsonObject {
            put("type", JsonPrimitive("FeatureCollection"))
            put(
                "features",
                buildJsonArray {
                    features.forEach { f ->
                        add(
                            buildJsonObject {
                                put("type", JsonPrimitive("Feature"))
                                put("properties", buildJsonObject { put("name", JsonPrimitive(f.name)) })
                                put(
                                    "geometry",
                                    buildJsonObject {
                                        put("type", JsonPrimitive(f.geometryType))
                                        put(
                                            "coordinates",
                                            when (f.geometryType) {
                                                "Point" -> coordJson(f.points.first())
                                                "Polygon" -> buildJsonArray {
                                                    add(buildJsonArray { f.points.forEach { add(coordJson(it)) } })
                                                }
                                                else -> buildJsonArray { f.points.forEach { add(coordJson(it)) } }
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                }
            )
        }
        return prettyJson.encodeToString(JsonObject.serializer(), fc)
    }

    private fun coordJson(pt: GeoPoint): JsonArray = buildJsonArray {
        add(JsonPrimitive(pt.lon))
        add(JsonPrimitive(pt.lat))
        if (pt.ele != null) add(JsonPrimitive(pt.ele))
    }

    private fun formatGpx(features: List<GeoFeature>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append("\n<gpx version=\"1.1\" creator=\"Filee\">\n")
        features.forEach { f ->
            if (f.geometryType == "Point" && f.points.size == 1) {
                val p = f.points.first()
                append("  <wpt lat=\"${p.lat}\" lon=\"${p.lon}\"><name>${escapeXml(f.name)}</name>")
                if (p.ele != null) append("<ele>${p.ele}</ele>")
                append("</wpt>\n")
            } else {
                append("  <trk><name>${escapeXml(f.name)}</name><trkseg>\n")
                f.points.forEach { p ->
                    append("    <trkpt lat=\"${p.lat}\" lon=\"${p.lon}\">")
                    if (p.ele != null) append("<ele>${p.ele}</ele>")
                    append("</trkpt>\n")
                }
                append("  </trkseg></trk>\n")
            }
        }
        append("</gpx>\n")
    }

    private fun formatKml(features: List<GeoFeature>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append("\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n")
        features.forEach { f ->
            append("  <Placemark><name>${escapeXml(f.name)}</name>")
            val coords = f.points.joinToString(" ") { p ->
                if (p.ele != null) "${p.lon},${p.lat},${p.ele}" else "${p.lon},${p.lat},0"
            }
            when (f.geometryType) {
                "Point" -> append("<Point><coordinates>$coords</coordinates></Point>")
                "Polygon" -> append("<Polygon><outerBoundaryIs><LinearRing><coordinates>$coords</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                else -> append("<LineString><coordinates>$coords</coordinates></LineString>")
            }
            append("</Placemark>\n")
        }
        append("</Document></kml>\n")
    }

    private fun formatWkt(features: List<GeoFeature>): String = features.joinToString("\n") { f ->
        val coords = f.points.joinToString(", ") { "${it.lon} ${it.lat}" }
        when (f.geometryType) {
            "Point" -> "POINT (${f.points.first().lon} ${f.points.first().lat})"
            "Polygon" -> "POLYGON (($coords))"
            else -> "LINESTRING ($coords)"
        }
    }

    private fun formatGeoCsv(features: List<GeoFeature>): String = buildString {
        append("name,lat,lon,ele\n")
        features.forEach { f ->
            f.points.forEach { p ->
                append("${f.name.replace(',', ' ')},${p.lat},${p.lon},${p.ele ?: ""}\n")
            }
        }
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

package com.filee.pro.engine.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object StructuredDataConverter {

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    fun convert(
        rawText: String,
        sourceFormatId: String,
        targetFormatId: String,
        pretty: Boolean = true,
        csvDelimiter: Char = ','
    ): String {
        val model = parse(rawText.removePrefix("\uFEFF"), sourceFormatId, csvDelimiter)
        return serialize(model, targetFormatId, pretty, csvDelimiter)
    }

    fun parse(raw: String, formatId: String, csvDelimiter: Char = ','): Any? {
        return when (formatId) {
            "JSON" -> jsonElementToKotlin(prettyJson.parseToJsonElement(raw))
            "NDJSON" -> raw.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { line -> jsonElementToKotlin(prettyJson.parseToJsonElement(line)) }
            "YAML" -> Yaml(SafeConstructor(LoaderOptions())).load<Any>(raw)
            "XML" -> parseXml(raw)
            "CSV" -> parseDelimitedToRecords(raw, csvDelimiter)
            "TSV" -> parseDelimitedToRecords(raw, '\t')
            "PROPERTIES" -> parseProperties(raw)
            "INI" -> parseIni(raw)
            "TOML" -> parseToml(raw)
            else -> error("Unsupported data source format: $formatId")
        }
    }

    fun serialize(model: Any?, formatId: String, pretty: Boolean = true, csvDelimiter: Char = ','): String {
        return when (formatId) {
            "JSON" -> {
                val elem = kotlinToJsonElement(model)
                if (pretty) prettyJson.encodeToString(JsonElement.serializer(), elem)
                else compactJson.encodeToString(JsonElement.serializer(), elem)
            }
            "NDJSON" -> {
                val list = when (model) {
                    is List<*> -> model
                    else -> listOf(model)
                }
                list.joinToString("\n") { item ->
                    compactJson.encodeToString(JsonElement.serializer(), kotlinToJsonElement(item))
                }
            }
            "YAML" -> {
                val opts = DumperOptions().apply {
                    defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
                    isPrettyFlow = true
                    indent = 2
                }
                Yaml(opts).dump(model)
            }
            "XML" -> serializeToXml(model)
            "CSV" -> serializeToDelimited(model, csvDelimiter)
            "TSV" -> serializeToDelimited(model, '\t')
            "PROPERTIES" -> serializeToProperties(model)
            "INI" -> serializeToIni(model)
            "TOML" -> serializeToToml(model)
            else -> error("Unsupported data target format: $formatId")
        }
    }

    private fun jsonElementToKotlin(element: JsonElement): Any? = when (element) {
        is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) element.content
            else element.booleanOrNull ?: element.longOrNull ?: element.doubleOrNull ?: element.content
        }
        is JsonArray -> element.map { jsonElementToKotlin(it) }
        is JsonObject -> element.entries.associate { (k, v) -> k to jsonElementToKotlin(v) }
    }

    private fun kotlinToJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(
            value.entries.associate { (k, v) -> k.toString() to kotlinToJsonElement(v) }
        )
        is Iterable<*> -> JsonArray(value.map { kotlinToJsonElement(it) })
        else -> JsonPrimitive(value.toString())
    }

    private fun parseDelimitedToRecords(raw: String, delimiter: Char): List<Map<String, Any?>> {
        val rows = parseDelimitedRows(raw, delimiter)
        if (rows.isEmpty()) return emptyList()
        val headers = rows.first().mapIndexed { idx, h -> h.ifBlank { "col_${idx + 1}" } }
        return rows.drop(1).map { row ->
            linkedMapOf<String, Any?>().apply {
                headers.forEachIndexed { idx, key ->
                    val rawVal = row.getOrNull(idx) ?: ""
                    put(key, coerceScalar(rawVal))
                }
            }
        }
    }

    private fun serializeToDelimited(model: Any?, delimiter: Char): String {
        val records: List<Map<String, Any?>> = when (model) {
            is List<*> -> model.mapIndexed { idx, item ->
                when (item) {
                    is Map<*, *> -> flattenMap(item)
                    else -> mapOf("value" to item, "index" to idx)
                }
            }
            is Map<*, *> -> listOf(flattenMap(model))
            else -> listOf(mapOf("value" to model))
        }
        if (records.isEmpty()) return ""
        val columns = LinkedHashSet<String>()
        records.forEach { rec -> columns.addAll(rec.keys) }
        val colList = columns.toList()

        val allRows = buildList {
            add(colList)
            records.forEach { rec ->
                add(colList.map { key -> rec[key]?.toString().orEmpty() })
            }
        }
        return allRows.joinToString("\n") { row ->
            row.joinToString(delimiter.toString()) { cell ->
                if (cell.contains(delimiter) || cell.contains('"') || cell.contains('\n')) {
                    "\"${cell.replace("\"", "\"\"")}\""
                } else {
                    cell
                }
            }
        }
    }

    private fun flattenMap(
        map: Map<*, *>,
        prefix: String = ""
    ): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        map.forEach { (k, v) ->
            val key = if (prefix.isEmpty()) k.toString() else "$prefix.$k"
            when (v) {
                is Map<*, *> -> out.putAll(flattenMap(v, key))
                is List<*> -> out[key] = v.joinToString("; ")
                else -> out[key] = v
            }
        }
        return out
    }

    private fun parseXml(raw: String): Any {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        val doc = dbf.newDocumentBuilder().parse(InputSource(StringReader(raw)))
        val root = doc.documentElement ?: return emptyMap<String, Any?>()

        fun elementToValue(el: Element): Any? {
            val attrs = linkedMapOf<String, Any?>()
            val attrMap = el.attributes
            for (i in 0 until attrMap.length) {
                val attr = attrMap.item(i)
                attrs["@${attr.nodeName}"] = coerceScalar(attr.nodeValue.orEmpty())
            }

            val children = linkedMapOf<String, MutableList<Any?>>()
            val textSb = StringBuilder()
            val childNodes = el.childNodes
            for (i in 0 until childNodes.length) {
                val child = childNodes.item(i)
                when (child.nodeType) {
                    Node.ELEMENT_NODE -> {
                        val childEl = child as Element
                        children.getOrPut(childEl.tagName) { mutableListOf() }.add(elementToValue(childEl))
                    }
                    Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                        textSb.append(child.nodeValue.orEmpty())
                    }
                }
            }
            val cleanText = textSb.toString().trim()
            return if (attrs.isEmpty() && children.isEmpty()) {
                coerceScalar(cleanText)
            } else {
                linkedMapOf<String, Any?>().apply {
                    putAll(attrs)
                    children.forEach { (k, list) ->
                        put(k, if (list.size == 1) list.first() else list)
                    }
                    if (cleanText.isNotEmpty()) put("#text", coerceScalar(cleanText))
                }
            }
        }

        return mapOf(root.tagName to elementToValue(root))
    }

    private fun serializeToXml(model: Any?): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")

        fun writeNode(tag: String, value: Any?, indent: Int) {
            val pad = "  ".repeat(indent)
            val safeTag = tag.replace(Regex("""[^a-zA-Z0-9_\-.]"""), "_").ifBlank { "item" }
            when (value) {
                is Map<*, *> -> {
                    sb.append("$pad<$safeTag>\n")
                    value.forEach { (k, v) -> writeNode(k.toString(), v, indent + 1) }
                    sb.append("$pad</$safeTag>\n")
                }
                is List<*> -> {
                    sb.append("$pad<$safeTag>\n")
                    value.forEach { item -> writeNode("item", item, indent + 1) }
                    sb.append("$pad</$safeTag>\n")
                }
                else -> {
                    val text = escapeXml(value?.toString().orEmpty())
                    sb.append("$pad<$safeTag>$text</$safeTag>\n")
                }
            }
        }

        when (model) {
            is Map<*, *> -> {
                if (model.size == 1) {
                    val only = model.entries.first()
                    writeNode(only.key.toString(), only.value, 0)
                } else {
                    writeNode("root", model, 0)
                }
            }
            is List<*> -> {
                sb.append("<records>\n")
                model.forEach { writeNode("record", it, 1) }
                sb.append("</records>\n")
            }
            else -> writeNode("value", model, 0)
        }
        return sb.toString()
    }

    private fun parseProperties(raw: String): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) return@forEach
            val sepIdx = trimmed.indexOfFirst { it == '=' || it == ':' }
            if (sepIdx > 0) {
                val key = trimmed.substring(0, sepIdx).trim()
                val value = trimmed.substring(sepIdx + 1).trim()
                result[key] = coerceScalar(value)
            }
        }
        return result
    }

    private fun serializeToProperties(model: Any?): String {
        val flat = when (model) {
            is Map<*, *> -> flattenMap(model)
            is List<*> -> model.mapIndexed { idx, v -> "item.$idx" to v }.toMap()
            else -> mapOf("value" to model)
        }
        return flat.entries.joinToString("\n") { (k, v) -> "$k=${v ?: ""}" }
    }

    private fun parseIni(raw: String): Map<String, Any?> {
        val root = linkedMapOf<String, Any?>()
        var currentSection: MutableMap<String, Any?>? = null
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEach
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                val secName = trimmed.substring(1, trimmed.length - 1).trim()
                val map = linkedMapOf<String, Any?>()
                root[secName] = map
                currentSection = map
            } else {
                val idx = trimmed.indexOf('=')
                if (idx > 0) {
                    val key = trimmed.substring(0, idx).trim()
                    val valStr = trimmed.substring(idx + 1).trim().removeSurrounding("\"")
                    val target = currentSection ?: root
                    target[key] = coerceScalar(valStr)
                }
            }
        }
        return root
    }

    private fun serializeToIni(model: Any?): String {
        val map = when (model) {
            is Map<*, *> -> model
            is List<*> -> model.mapIndexed { i, v -> "item_$i" to v }.toMap()
            else -> mapOf("value" to model)
        }
        val sb = StringBuilder()
        val topPrimitives = linkedMapOf<String, Any?>()
        val sections = linkedMapOf<String, Map<*, *>>()
        map.forEach { (k, v) ->
            if (v is Map<*, *>) sections[k.toString()] = v
            else topPrimitives[k.toString()] = v
        }
        topPrimitives.forEach { (k, v) -> sb.append("$k = ${v ?: ""}\n") }
        sections.forEach { (sec, entries) ->
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append("[$sec]\n")
            flattenMap(entries).forEach { (k, v) -> sb.append("$k = ${v ?: ""}\n") }
        }
        return sb.toString()
    }

    private fun parseToml(raw: String): Map<String, Any?> {
        val root = linkedMapOf<String, Any?>()
        var currentSection: MutableMap<String, Any?>? = null
        raw.lines().forEach { line ->
            val clean = stripTomlCommentOutsideQuotes(line).trim()
            if (clean.isEmpty()) return@forEach
            if (clean.startsWith("[") && clean.endsWith("]")) {
                val sec = clean.trim('[', ']').trim()
                val map = linkedMapOf<String, Any?>()
                root[sec] = map
                currentSection = map
            } else {
                val eq = clean.indexOf('=')
                if (eq > 0) {
                    val key = clean.substring(0, eq).trim()
                    val rawVal = clean.substring(eq + 1).trim()
                    val parsed: Any? = when {
                        rawVal.startsWith("[") && rawVal.endsWith("]") -> {
                            rawVal.substring(1, rawVal.length - 1)
                                .split(',')
                                .map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                                .filter { it.isNotEmpty() }
                        }
                        (rawVal.startsWith("\"") && rawVal.endsWith("\"") && rawVal.length >= 2) -> {
                            rawVal.substring(1, rawVal.length - 1).replace("\\\"", "\"")
                        }
                        (rawVal.startsWith("'") && rawVal.endsWith("'") && rawVal.length >= 2) -> {
                            rawVal.substring(1, rawVal.length - 1)
                        }
                        else -> coerceScalar(rawVal)
                    }
                    (currentSection ?: root)[key] = parsed
                }
            }
        }
        return root
    }

    private fun stripTomlCommentOutsideQuotes(line: String): String {
        var inDouble = false
        var inSingle = false
        var escaped = false
        for (i in line.indices) {
            val ch = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            when {
                inDouble && ch == '\\' -> escaped = true
                !inSingle && ch == '"' -> inDouble = !inDouble
                !inDouble && ch == '\'' -> inSingle = !inSingle
                !inDouble && !inSingle && ch == '#' -> return line.substring(0, i)
            }
        }
        return line
    }

    private fun serializeToToml(model: Any?): String {
        val map = when (model) {
            is Map<*, *> -> model
            is List<*> -> mapOf("items" to model)
            else -> mapOf("value" to model)
        }
        fun formatTomlValue(v: Any?): String = when (v) {
            null -> "\"\""
            is Boolean, is Number -> v.toString()
            is List<*> -> "[${v.joinToString(", ") { formatTomlValue(it) }}]"
            else -> "\"${v.toString().replace("\"", "\\\"")}\""
        }
        val sb = StringBuilder()
        val sections = linkedMapOf<String, Map<*, *>>()
        map.forEach { (k, v) ->
            if (v is Map<*, *>) sections[k.toString()] = v
            else sb.append("$k = ${formatTomlValue(v)}\n")
        }
        sections.forEach { (sec, entries) ->
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append("[$sec]\n")
            flattenMap(entries).forEach { (k, v) -> sb.append("$k = ${formatTomlValue(v)}\n") }
        }
        return sb.toString()
    }

    private fun parseDelimitedRows(raw: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < raw.length && raw[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else inQuotes = !inQuotes
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(cell.toString())
                    cell.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < raw.length && raw[i + 1] == '\n') i++
                    currentRow.add(cell.toString())
                    cell.clear()
                    if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun coerceScalar(raw: String): Any {
        val trimmed = raw.trim()
        if (trimmed.equals("true", ignoreCase = true)) return true
        if (trimmed.equals("false", ignoreCase = true)) return false
        trimmed.toLongOrNull()?.let { return it }
        trimmed.toDoubleOrNull()?.let { return it }
        return trimmed
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}

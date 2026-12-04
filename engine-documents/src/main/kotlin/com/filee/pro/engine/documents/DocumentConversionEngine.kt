package com.filee.pro.engine.documents

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class DocumentConversionEngine : ConversionEngine {

    private val supportedInputs = setOf("TXT", "MD", "HTML", "RTF", "DOCX", "XLSX", "PPTX", "CSV", "TSV")
    private val supportedOutputs = setOf("TXT", "MD", "HTML", "RTF", "DOCX", "XLSX", "CSV", "TSV", "JSON", "PDF")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.DOCUMENTS,
        nameFa = "موتور اسناد اداری و نشانه‌گذاری",
        descriptionFa = "تبدیل آفلاین DOCX، XLSX، PPTX، Markdown، HTML، RTF، CSV و ساخت PDF فارسی",
        categories = listOf(
            FormatCategory.DOCUMENT,
            FormatCategory.SPREADSHEET,
            FormatCategory.PRESENTATION,
            FormatCategory.MARKUP
        ),
        libraryName = "Filee OOXML & Markup Engine (Kotlin + XmlPullParser)",
        libraryVersion = "1.0.0",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = supportedInputs.toList(),
        supportedOutputFormats = supportedOutputs.toList(),
        limitationsFa = "فرمت باینری قدیمی .doc و فرمول‌های پیچیده اکسل نیازمند LibreOffice دسکتاپ هستند."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        return when (input.id) {
            "TXT", "MD", "HTML", "RTF", "DOCX" -> target.id in setOf("TXT", "MD", "HTML", "RTF", "DOCX", "PDF")
            "XLSX" -> target.id in setOf("CSV", "TSV", "JSON", "HTML", "TXT", "MD", "PDF", "XLSX")
            "CSV", "TSV" -> target.id in setOf("XLSX", "PDF", "HTML", "MD")
            "PPTX" -> target.id in setOf("TXT", "MD", "HTML", "PDF")
            else -> false
        }
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            val input = request.inputs.firstOrNull()
                ?: return@withContext ConversionResult.Failure("NO_INPUT", "فایل سندی ارسال نشده است.")
            val target = request.targetFormat
            onProgress(ConversionProgress(20, "در حال خواندن و تحلیل ساختار سند..."))

            // Spreadsheet paths: XLSX / CSV / TSV
            if (input.format.id in setOf("XLSX", "CSV", "TSV") &&
                target.id in setOf("XLSX", "CSV", "TSV", "JSON", "HTML", "TXT", "MD", "PDF")
            ) {
                val rows = when (input.format.id) {
                    "XLSX" -> readXlsxRows(input.file)
                    "CSV" -> parseDelimited(input.file.readText(StandardCharsets.UTF_8), ',')
                    else -> parseDelimited(input.file.readText(StandardCharsets.UTF_8), '\t')
                }
                onProgress(ConversionProgress(65, "در حال تولید خروجی جدولی ${target.id}..."))
                val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
                writeTableOutput(rows, target, outFile)
                onProgress(ConversionProgress(100, "تکمیل شد"))
                return@withContext singleSuccess(
                    outFile,
                    target,
                    startMs,
                    "جدول با ${rows.size} ردیف به ${target.id} تبدیل شد."
                )
            }

            // Presentation path: PPTX -> TXT / MD / HTML / PDF
            if (input.format.id == "PPTX") {
                val slides = readPptxSlides(input.file)
                onProgress(ConversionProgress(65, "در حال ساخت خروجی اسلایدها (${target.id})..."))
                val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
                writeSlidesOutput(slides, input.displayName, target, outFile)
                onProgress(ConversionProgress(100, "تکمیل شد"))
                return@withContext singleSuccess(
                    outFile,
                    target,
                    startMs,
                    "${slides.size} اسلاید استخراج و به ${target.id} تبدیل شد."
                )
            }

            // Document & Markup path: TXT / MD / HTML / RTF / DOCX -> TXT / MD / HTML / RTF / DOCX / PDF
            val docModel = when (input.format.id) {
                "TXT" -> parsePlainText(input.file.readText(StandardCharsets.UTF_8))
                "MD" -> parseMarkdown(input.file.readText(StandardCharsets.UTF_8))
                "HTML" -> parseHtml(input.file.readText(StandardCharsets.UTF_8))
                "RTF" -> parseRtf(input.file.readText(StandardCharsets.ISO_8859_1))
                "DOCX" -> readDocx(input.file)
                else -> return@withContext ConversionResult.Failure(
                    "UNSUPPORTED_DOC",
                    "فرمت ${input.format.id} توسط موتور اسناد پشتیبانی نمی‌شود."
                )
            }

            onProgress(ConversionProgress(70, "در حال نوشتن سند ${target.id}..."))
            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
            writeDocumentModel(docModel, input.displayName, target, outFile)
            onProgress(ConversionProgress(100, "تبدیل سند تکمیل شد"))
            singleSuccess(outFile, target, startMs, "سند با موفقیت به ${target.id} تبدیل شد.")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "DOC_ENGINE_ERROR",
                messageFa = t.message ?: "خطا در پردازش سند رخ داد.",
                cause = t
            )
        }
    }

    private data class DocParagraph(val text: String, val headingLevel: Int = 0)

    private fun parsePlainText(raw: String): List<DocParagraph> =
        raw.lines().map { DocParagraph(it, 0) }

    private fun parseMarkdown(raw: String): List<DocParagraph> {
        return raw.lines().map { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("### ") -> DocParagraph(stripInlineMd(trimmed.drop(4)), 3)
                trimmed.startsWith("## ") -> DocParagraph(stripInlineMd(trimmed.drop(3)), 2)
                trimmed.startsWith("# ") -> DocParagraph(stripInlineMd(trimmed.drop(2)), 1)
                else -> DocParagraph(stripInlineMd(line), 0)
            }
        }
    }

    private fun stripInlineMd(text: String): String = text
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")

    private fun parseHtml(raw: String): List<DocParagraph> {
        val noHead = raw
            .replace(Regex("""<head[\s\S]*?</head>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")

        val blocks = mutableListOf<DocParagraph>()
        val blockRegex = Regex("""<(h[1-3]|p|li|div|blockquote)[^>]*>([\s\S]*?)</\1>""", RegexOption.IGNORE_CASE)
        val matches = blockRegex.findAll(noHead).toList()
        if (matches.isEmpty()) {
            val plain = unescapeHtml(noHead.replace(Regex("""<[^>]+>"""), " ").trim())
            if (plain.isNotEmpty()) blocks.add(DocParagraph(plain, 0))
            return blocks
        }
        matches.forEach { m ->
            val tag = m.groupValues[1].lowercase(Locale.US)
            val level = when (tag) {
                "h1" -> 1
                "h2" -> 2
                "h3" -> 3
                else -> 0
            }
            val inner = unescapeHtml(m.groupValues[2].replace(Regex("""<[^>]+>"""), " ").trim())
            if (inner.isNotEmpty() || level == 0) {
                blocks.add(DocParagraph(inner, level))
            }
        }
        return blocks
    }

    private fun parseRtf(raw: String): List<DocParagraph> {
        // RTF unescaping & control-word stripper supporting Unicode \uN? and \ansicpgXXXX (e.g. Windows-1256 Persian)
        val cpgNum = Regex("""\\ansicpg(\d+)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
        val ansiCharset: Charset = when (cpgNum) {
            1256 -> Charset.forName("windows-1256")
            1252 -> Charset.forName("windows-1252")
            null -> StandardCharsets.ISO_8859_1
            else -> runCatching { Charset.forName("windows-$cpgNum") }.getOrDefault(StandardCharsets.ISO_8859_1)
        }

        val sb = StringBuilder()
        val pendingHexBytes = ByteArrayOutputStream()
        fun flushHexBytes() {
            if (pendingHexBytes.size() > 0) {
                sb.append(String(pendingHexBytes.toByteArray(), ansiCharset))
                pendingHexBytes.reset()
            }
        }

        var i = 0
        var groupDepth = 0
        var skipDestination = false
        val ignoreDestinations = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer")

        while (i < raw.length) {
            val ch = raw[i]
            when (ch) {
                '{' -> {
                    flushHexBytes()
                    groupDepth++
                    i++
                }
                '}' -> {
                    flushHexBytes()
                    if (groupDepth > 0) groupDepth--
                    skipDestination = false
                    i++
                }
                '\\' -> {
                    if (i + 1 >= raw.length) break
                    val next = raw[i + 1]
                    when (next) {
                        '\\', '{', '}' -> {
                            flushHexBytes()
                            if (!skipDestination) sb.append(next)
                            i += 2
                        }
                        '\'' -> {
                            val hex = raw.substring(i + 2, minOf(i + 4, raw.length))
                            val code = hex.toIntOrNull(16)
                            if (!skipDestination && code != null) {
                                pendingHexBytes.write(code)
                            }
                            i += 4
                        }
                        'u' -> {
                            flushHexBytes()
                            val numMatch = Regex("""\\u(-?\d+)\??""").matchAt(raw, i)
                            if (numMatch != null) {
                                val code = numMatch.groupValues[1].toInt()
                                val chCode = if (code < 0) code + 65536 else code
                                if (!skipDestination) sb.append(chCode.toChar())
                                i += numMatch.value.length
                            } else {
                                i += 2
                            }
                        }
                        '*' -> {
                            flushHexBytes()
                            skipDestination = true
                            i += 2
                        }
                        else -> {
                            flushHexBytes()
                            val ctrlMatch = Regex("""\\([a-zA-Z]+)(-?\d+)? ?""").matchAt(raw, i)
                            if (ctrlMatch != null) {
                                val word = ctrlMatch.groupValues[1]
                                if (word in ignoreDestinations) skipDestination = true
                                if (!skipDestination && (word == "par" || word == "line")) {
                                    sb.append('\n')
                                }
                                if (!skipDestination && word == "tab") {
                                    sb.append('\t')
                                }
                                i += ctrlMatch.value.length
                            } else {
                                i += 2
                            }
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    flushHexBytes()
                    if (!skipDestination) sb.append(ch)
                    i++
                }
            }
        }
        flushHexBytes()
        return sb.toString().lines().map { DocParagraph(it.trimEnd(), 0) }
    }

    private fun readDocx(file: File): List<DocParagraph> {
        val paragraphs = mutableListOf<DocParagraph>()
        ZipFile(file).use { zip ->
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("فایل DOCX فاقد بخش word/document.xml است.")
            val xml = zip.getInputStream(docEntry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(xml))

            var inParagraph = false
            val currentText = StringBuilder()
            var headingLevel = 0

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (tag) {
                            "p" -> {
                                inParagraph = true
                                currentText.clear()
                                headingLevel = 0
                            }
                            "pStyle" -> {
                                val styleVal = parser.getAttributeValue(null, "w:val")
                                    ?: parser.getAttributeValue(null, "val")
                                if (styleVal != null && styleVal.startsWith("Heading", ignoreCase = true)) {
                                    headingLevel = styleVal.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 3) ?: 1
                                }
                            }
                            "t" -> if (inParagraph) currentText.append(parser.nextText())
                            "tab" -> if (inParagraph) currentText.append('\t')
                            "br" -> if (inParagraph) currentText.append('\n')
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (tag == "p" && inParagraph) {
                            paragraphs.add(DocParagraph(currentText.toString(), headingLevel))
                            inParagraph = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        return paragraphs
    }

    private fun writeDocumentModel(
        paragraphs: List<DocParagraph>,
        title: String,
        target: FormatDescriptor,
        outFile: File
    ) {
        when (target.id) {
            "TXT" -> {
                outFile.writeText(paragraphs.joinToString("\n") { it.text }, StandardCharsets.UTF_8)
            }

            "MD" -> {
                val md = paragraphs.joinToString("\n") { p ->
                    when (p.headingLevel) {
                        1 -> "# ${p.text}"
                        2 -> "## ${p.text}"
                        3 -> "### ${p.text}"
                        else -> p.text
                    }
                }
                outFile.writeText(md, StandardCharsets.UTF_8)
            }

            "HTML" -> {
                val html = buildString {
                    append("<!DOCTYPE html><html lang=\"fa\" dir=\"auto\"><head><meta charset=\"UTF-8\">")
                    append("<title>${escapeXml(title)}</title>")
                    append("<style>body{font-family:sans-serif;max-width:860px;margin:2rem auto;line-height:1.7;padding:0 1rem;}</style>")
                    append("</head><body>\n")
                    paragraphs.forEach { p ->
                        val escaped = escapeXml(p.text)
                        when (p.headingLevel) {
                            1 -> append("<h1>$escaped</h1>\n")
                            2 -> append("<h2>$escaped</h2>\n")
                            3 -> append("<h3>$escaped</h3>\n")
                            else -> if (p.text.isBlank()) append("<br/>\n") else append("<p>$escaped</p>\n")
                        }
                    }
                    append("</body></html>")
                }
                outFile.writeText(html, StandardCharsets.UTF_8)
            }

            "RTF" -> {
                val rtf = buildString {
                    append("""{\rtf1\ansi\deff0{\fonttbl{\f0 Arial;}}""")
                    paragraphs.forEach { p ->
                        if (p.headingLevel > 0) append("""\b """)
                        p.text.forEach { ch ->
                            when {
                                ch == '\\' || ch == '{' || ch == '}' -> append('\\').append(ch)
                                ch.code in 32..126 -> append(ch)
                                ch.code > 127 -> append("\\u").append(ch.code.toShort().toInt()).append('?')
                            }
                        }
                        if (p.headingLevel > 0) append("""\b0 """)
                        append("\\par\n")
                    }
                    append("}")
                }
                outFile.writeText(rtf, StandardCharsets.ISO_8859_1)
            }

            "DOCX" -> {
                writeDocx(paragraphs, outFile)
            }

            "PDF" -> {
                val plain = paragraphs.joinToString("\n") { it.text }
                renderTextToPdf(plain, outFile)
            }

            else -> error("Unsupported doc target: ${target.id}")
        }
    }

    private fun writeDocx(paragraphs: List<DocParagraph>, outFile: File) {
        ZipOutputStream(outFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            val bodyXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
                paragraphs.forEach { p ->
                    append("<w:p>")
                    val isRtl = containsRtlChars(p.text)
                    if (p.headingLevel > 0 || isRtl) {
                        append("<w:pPr>")
                        if (p.headingLevel > 0) {
                            append("<w:pStyle w:val=\"Heading${p.headingLevel}\"/>")
                        }
                        if (isRtl) {
                            append("<w:bidi/>")
                        }
                        append("</w:pPr>")
                    }
                    append("<w:r><w:t xml:space=\"preserve\">${escapeXml(p.text)}</w:t></w:r></w:p>")
                }
                append("<w:sectPr/></w:body></w:document>")
            }
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(bodyXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun readXlsxRows(file: File): List<List<String>> {
        ZipFile(file).use { zip ->
            val sharedStrings = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                val xml = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
                parser.setInput(StringReader(xml))
                var inSi = false
                val current = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    val tag = parser.name?.substringAfter(':')
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "si" -> {
                                inSi = true
                                current.clear()
                            }
                            "t" -> if (inSi) current.append(parser.nextText())
                        }
                        XmlPullParser.END_TAG -> if (tag == "si" && inSi) {
                            sharedStrings.add(current.toString())
                            inSi = false
                        }
                    }
                    event = parser.next()
                }
            }

            val sheetEntry = zip.entries().asSequence()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name }
                .firstOrNull()
                ?: throw IllegalArgumentException("فایل XLSX فاقد برگه کاری است.")

            val sheetXml = zip.getInputStream(sheetEntry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(sheetXml))

            val rows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            var cellType: String? = null
            var inCell = false
            var colIndex = -1
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            inCell = true
                            cellType = parser.getAttributeValue(null, "t")
                            val ref = parser.getAttributeValue(null, "r")
                            colIndex = ref?.let { parseColIndex(it) } ?: currentRow.size
                        }
                        "v" -> if (inCell) {
                            val raw = parser.nextText()
                            val value = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else raw
                            setCell(currentRow, colIndex, value)
                        }
                        "t" -> if (inCell && cellType == "inlineStr") {
                            setCell(currentRow, colIndex, parser.nextText())
                        }
                    }
                    XmlPullParser.END_TAG -> when (tag) {
                        "c" -> inCell = false
                        "row" -> rows.add(currentRow)
                    }
                }
                event = parser.next()
            }
            return rows
        }
    }

    private fun setCell(row: MutableList<String>, colIndex: Int, value: String) {
        val idx = colIndex.coerceAtLeast(0).coerceAtMost(2000)
        while (row.size <= idx) row.add("")
        row[idx] = value
    }

    private fun parseColIndex(cellRef: String): Int {
        var result = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                result = result * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                result = result * 26 + (ch - 'a' + 1)
            } else break
        }
        return (result - 1).coerceAtLeast(0)
    }

    private fun writeTableOutput(
        rows: List<List<String>>,
        target: FormatDescriptor,
        outFile: File
    ) {
        when (target.id) {
            "CSV" -> outFile.writeText(serializeDelimited(rows, ','), StandardCharsets.UTF_8)
            "TSV" -> outFile.writeText(serializeDelimited(rows, '\t'), StandardCharsets.UTF_8)
            "TXT" -> outFile.writeText(rows.joinToString("\n") { it.joinToString(" | ") }, StandardCharsets.UTF_8)
            "MD" -> {
                val md = buildString {
                    if (rows.isNotEmpty()) {
                        val header = rows.first()
                        append("| ").append(header.joinToString(" | ")).append(" |\n")
                        append("| ").append(header.joinToString(" | ") { "---" }).append(" |\n")
                        rows.drop(1).forEach { r ->
                            append("| ").append(r.joinToString(" | ")).append(" |\n")
                        }
                    }
                }
                outFile.writeText(md, StandardCharsets.UTF_8)
            }
            "HTML" -> {
                val html = buildString {
                    append("<!DOCTYPE html><html lang=\"fa\" dir=\"auto\"><head><meta charset=\"UTF-8\">")
                    append("<style>table{border-collapse:collapse;width:100%;font-family:sans-serif;}th,td{border:1px solid #cbd5e1;padding:6px 10px;text-align:start;}th{background:#f1f5f9;}</style>")
                    append("</head><body><table>")
                    rows.forEachIndexed { rIdx, r ->
                        val tag = if (rIdx == 0) "th" else "td"
                        append("<tr>")
                        r.forEach { cell -> append("<$tag>${escapeXml(cell)}</$tag>") }
                        append("</tr>")
                    }
                    append("</table></body></html>")
                }
                outFile.writeText(html, StandardCharsets.UTF_8)
            }
            "JSON" -> {
                val header = rows.firstOrNull().orEmpty()
                val jsonItems = rows.drop(1).map { row ->
                    val fields = header.mapIndexed { idx, colName ->
                        val key = colName.ifBlank { "col_${idx + 1}" }
                        val valStr = row.getOrNull(idx).orEmpty()
                        "\"${escapeJson(key)}\":\"${escapeJson(valStr)}\""
                    }
                    "{${fields.joinToString(",")}}"
                }
                outFile.writeText("[\n  ${jsonItems.joinToString(",\n  ")}\n]", StandardCharsets.UTF_8)
            }
            "PDF" -> renderTextToPdf(rows.joinToString("\n") { it.joinToString("  |  ") }, outFile)
            "XLSX" -> writeXlsx(rows, outFile)
            else -> error("Unsupported table target: ${target.id}")
        }
    }

    private fun writeXlsx(rows: List<List<String>>, outFile: File) {
        ZipOutputStream(outFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/workbook.xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".toByteArray(StandardCharsets.UTF_8)
            )
            zip.closeEntry()

            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, row ->
                    val rNum = rIdx + 1
                    append("<row r=\"$rNum\">")
                    row.forEachIndexed { cIdx, cell ->
                        val ref = "${colName(cIdx)}$rNum"
                        append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${escapeXml(cell)}</t></is></c>")
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(sheetXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun readPptxSlides(file: File): List<Pair<Int, List<String>>> {
        val slides = mutableListOf<Pair<Int, List<String>>>()
        ZipFile(file).use { zip ->
            val slideEntries = zip.entries().asSequence()
                .filter { it.name.matches(Regex("""ppt/slides/slide\d+\.xml""")) }
                .sortedBy { it.name.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
                .toList()

            slideEntries.forEachIndexed { idx, entry ->
                val xml = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
                parser.setInput(StringReader(xml))
                val lines = mutableListOf<String>()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "t") {
                        val txt = parser.nextText().trim()
                        if (txt.isNotEmpty()) lines.add(txt)
                    }
                    event = parser.next()
                }
                slides.add((idx + 1) to lines)
            }
        }
        return slides
    }

    private fun writeSlidesOutput(
        slides: List<Pair<Int, List<String>>>,
        title: String,
        target: FormatDescriptor,
        outFile: File
    ) {
        when (target.id) {
            "TXT" -> outFile.writeText(
                slides.joinToString("\n\n") { (num, lines) -> "اسلاید $num:\n${lines.joinToString("\n")}" },
                StandardCharsets.UTF_8
            )
            "MD" -> outFile.writeText(
                slides.joinToString("\n\n") { (num, lines) -> "## اسلاید $num\n\n${lines.joinToString("\n")}" },
                StandardCharsets.UTF_8
            )
            "HTML" -> outFile.writeText(
                buildString {
                    append("<!DOCTYPE html><html lang=\"fa\" dir=\"auto\"><head><meta charset=\"UTF-8\"><title>${escapeXml(title)}</title></head><body>")
                    slides.forEach { (num, lines) ->
                        append("<section><h2>اسلاید $num</h2>")
                        lines.forEach { append("<p>${escapeXml(it)}</p>") }
                        append("</section><hr/>")
                    }
                    append("</body></html>")
                },
                StandardCharsets.UTF_8
            )
            "PDF" -> {
                val ptW = 842
                val ptH = 595
                val scale = 2
                val pxW = ptW * scale
                val pxH = ptH * scale
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 15f * scale
                }
                val pages = slides.map { (num, lines) ->
                    val body = "اسلاید $num\n\n${lines.joinToString("\n")}".ifBlank { "اسلاید $num" }
                    val alignment = if (body.any { it in '\u0600'..'\u06FF' }) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    val layout = StaticLayout.Builder
                        .obtain(body, 0, body.length, paint, pxW - 96 * scale)
                        .setAlignment(alignment)
                        .setLineSpacing(4f * scale, 1.2f)
                        .build()
                    val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                    val jpeg = try {
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        canvas.save()
                        canvas.translate(48f * scale, 48f * scale)
                        layout.draw(canvas)
                        canvas.restore()
                        ByteArrayOutputStream().use { bos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                            bos.toByteArray()
                        }
                    } finally {
                        bmp.recycle()
                    }
                    DocPdfPage(jpeg, pxW, pxH, ptW, ptH)
                }
                writeMultiPagePdf14(pages, outFile)
            }
            else -> error("Unsupported PPTX output: ${target.id}")
        }
    }

    private data class DocPdfPage(
        val jpegBytes: ByteArray,
        val pxW: Int,
        val pxH: Int,
        val ptW: Int,
        val ptH: Int
    )

    private fun renderTextToPdf(text: String, outFile: File) {
        val ptW = 595
        val ptH = 842
        val scale = 2
        val pxW = ptW * scale
        val pxH = ptH * scale
        val margin = 42 * scale
        val contentW = pxW - margin * 2
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13f * scale
        }
        val safeText = text.ifBlank { " " }
        val alignment = if (safeText.any { it in '\u0600'..'\u06FF' }) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val layout = StaticLayout.Builder
            .obtain(safeText, 0, safeText.length, paint, contentW)
            .setAlignment(alignment)
            .setLineSpacing(4f * scale, 1.15f)
            .build()

        val pages = mutableListOf<DocPdfPage>()
        val maxBodyH = pxH - margin * 2
        var startLine = 0
        while (startLine < layout.lineCount) {
            val startTop = layout.getLineTop(startLine)
            var endLine = startLine
            while (endLine < layout.lineCount && (layout.getLineBottom(endLine) - startTop) <= maxBodyH) {
                endLine++
            }
            if (endLine == startLine) endLine++
            val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            val jpeg = try {
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.WHITE)
                canvas.save()
                canvas.translate(margin.toFloat(), margin.toFloat() - startTop)
                canvas.clipRect(0, startTop, contentW, layout.getLineBottom(endLine - 1))
                layout.draw(canvas)
                canvas.restore()
                ByteArrayOutputStream().use { bos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                    bos.toByteArray()
                }
            } finally {
                bmp.recycle()
            }
            pages.add(DocPdfPage(jpeg, pxW, pxH, ptW, ptH))
            startLine = endLine
        }
        writeMultiPagePdf14(pages, outFile)
    }

    private fun writeMultiPagePdf14(pages: List<DocPdfPage>, outFile: File) {
        val bos = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        fun writeAscii(s: String) = bos.write(s.toByteArray(StandardCharsets.US_ASCII))

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        val pageObjIds = pages.indices.map { 3 + it * 3 }

        offsets.add(bos.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets.add(bos.size())
        val kidsStr = pageObjIds.joinToString(" ") { "$it 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kidsStr] /Count ${pages.size} >>\nendobj\n")

        pages.forEachIndexed { idx, pg ->
            val pId = 3 + idx * 3
            val cId = pId + 1
            val iId = pId + 2
            val contentStr = String.format(Locale.US, "q %d 0 0 %d 0 0 cm /Im1 Do Q\n", pg.ptW, pg.ptH)

            offsets.add(bos.size())
            writeAscii("$pId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pg.ptW} ${pg.ptH}] /Resources << /XObject << /Im1 $iId 0 R >> >> /Contents $cId 0 R >>\nendobj\n")

            offsets.add(bos.size())
            writeAscii("$cId 0 obj\n<< /Length ${contentStr.length} >>\nstream\n$contentStr\nendstream\nendobj\n")

            offsets.add(bos.size())
            writeAscii("$iId 0 obj\n<< /Type /XObject /Subtype /Image /Width ${pg.pxW} /Height ${pg.pxH} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${pg.jpegBytes.size} >>\nstream\n")
            bos.write(pg.jpegBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val totalObjects = 1 + offsets.size
        val xrefOffset = bos.size()
        writeAscii("xref\n0 $totalObjects\n")
        writeAscii("0000000000 65535 f \n")
        for (off in offsets) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        outFile.writeBytes(bos.toByteArray())
    }

    private fun singleSuccess(
        outFile: File,
        target: FormatDescriptor,
        startMs: Long,
        summaryFa: String
    ): ConversionResult.Success = ConversionResult.Success(
        artifacts = listOf(
            ConversionOutputArtifact(
                file = outFile,
                displayName = outFile.name,
                format = target,
                sizeBytes = outFile.length(),
                mimeType = target.primaryMimeType
            )
        ),
        engineId = descriptor.id,
        durationMs = System.currentTimeMillis() - startMs,
        summaryFa = summaryFa
    )

    companion object {
        fun parseDelimited(raw: String, delimiter: Char): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            val currentCell = StringBuilder()
            var inQuotes = false
            var i = 0
            val text = raw.removePrefix("\uFEFF")

            while (i < text.length) {
                val ch = text[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                            currentCell.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        currentRow.add(currentCell.toString())
                        currentCell.clear()
                    }
                    (ch == '\n' || ch == '\r') && !inQuotes -> {
                        if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                        currentRow.add(currentCell.toString())
                        currentCell.clear()
                        if (currentRow.any { it.isNotEmpty() } || rows.isNotEmpty()) {
                            rows.add(currentRow)
                        }
                        currentRow = mutableListOf()
                    }
                    else -> currentCell.append(ch)
                }
                i++
            }
            if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
                currentRow.add(currentCell.toString())
                rows.add(currentRow)
            }
            return rows
        }

        fun serializeDelimited(rows: List<List<String>>, delimiter: Char): String {
            return rows.joinToString("\n") { row ->
                row.joinToString(delimiter.toString()) { cell ->
                    if (cell.contains(delimiter) || cell.contains('"') || cell.contains('\n')) {
                        "\"${cell.replace("\"", "\"\"")}\""
                    } else {
                        cell
                    }
                }
            }
        }

        private fun colName(index: Int): String {
            var n = index + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.append(('A'.code + rem).toChar())
                n = (n - 1) / 26
            }
            return sb.reverse().toString()
        }

        private fun escapeXml(input: String): String = input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        private fun unescapeHtml(input: String): String = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")

        private fun escapeJson(input: String): String = input
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")

        private fun containsRtlChars(text: String): Boolean = text.any { ch ->
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
        }
    }
}

package com.filee.pro.core.formats

import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipFile

enum class DetectionSource {
    MAGIC_BYTES,
    CONTENT_SNIFFING,
    FILE_EXTENSION,
    MIME_TYPE,
    UNKNOWN
}

data class DetectionResult(
    val format: FormatDescriptor?,
    val source: DetectionSource,
    val confidence: Float
)

object FormatDetector {

    private const val HEADER_PEEK_BYTES = 8192
    private val SRT_TIMESTAMP_REGEX = Regex("""\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}""")
    private val LRC_TIMESTAMP_REGEX = Regex("""(?m)^\[\d{1,2}:\d{2}(?:\.\d{1,3})?]""")

    fun detectFile(file: File, mimeType: String? = null): DetectionResult {
        if (!file.exists() || !file.isFile) {
            return detect(fileName = file.name, mimeType = mimeType, headerBytes = ByteArray(0))
        }
        val header = file.inputStream().use { input ->
            readHeader(input, HEADER_PEEK_BYTES)
        }
        val initial = detect(fileName = file.name, mimeType = mimeType, headerBytes = header)
        if (initial.format?.id == "ZIP" || isZipHeader(header)) {
            val zipSpecific = detectZipInnerFormat(file)
            if (zipSpecific != null) {
                return DetectionResult(zipSpecific, DetectionSource.MAGIC_BYTES, 0.99f)
            }
        }
        return initial
    }

    fun detect(
        fileName: String?,
        mimeType: String? = null,
        headerBytes: ByteArray = ByteArray(0)
    ): DetectionResult {
        val extCandidate = fileName?.let { FormatRegistry.findByExtension(it) }

        if (headerBytes.isNotEmpty()) {
            val magic = detectByMagicBytes(headerBytes, extCandidate)
            if (magic != null) {
                return DetectionResult(magic, DetectionSource.MAGIC_BYTES, 0.98f)
            }

            val sniffed = detectByTextSniffing(headerBytes, extCandidate)
            if (sniffed != null) {
                return DetectionResult(sniffed, DetectionSource.CONTENT_SNIFFING, 0.90f)
            }
        }

        if (extCandidate != null) {
            return DetectionResult(extCandidate, DetectionSource.FILE_EXTENSION, 0.80f)
        }

        val mimeCandidate = FormatRegistry.findByMimeType(mimeType)
        if (mimeCandidate != null) {
            return DetectionResult(mimeCandidate, DetectionSource.MIME_TYPE, 0.70f)
        }

        return DetectionResult(null, DetectionSource.UNKNOWN, 0f)
    }

    fun readHeader(inputStream: InputStream, maxBytes: Int = HEADER_PEEK_BYTES): ByteArray {
        val buffer = ByteArray(maxBytes)
        var offset = 0
        while (offset < maxBytes) {
            val read = inputStream.read(buffer, offset, maxBytes - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == maxBytes) buffer else buffer.copyOf(offset)
    }

    private fun isZipHeader(b: ByteArray): Boolean {
        return b.size >= 4 &&
            b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() &&
            ((b[2] == 0x03.toByte() && b[3] == 0x04.toByte()) ||
                (b[2] == 0x05.toByte() && b[3] == 0x06.toByte()))
    }

    private fun detectZipInnerFormat(file: File): FormatDescriptor? {
        return runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().take(120).map { it.name.lowercase(Locale.US) }.toList()
                when {
                    entries.any { it.startsWith("word/") && it.endsWith("document.xml") } -> FormatRegistry.findById("DOCX")
                    entries.any { it.startsWith("xl/") && it.endsWith("workbook.xml") } -> FormatRegistry.findById("XLSX")
                    entries.any { it.startsWith("ppt/") && it.endsWith("presentation.xml") } -> FormatRegistry.findById("PPTX")
                    entries.contains("meta-inf/container.xml") || entries.contains("mimetype") -> {
                        val mimeEntry = zip.getEntry("mimetype")
                        val mimeText = mimeEntry?.let {
                            zip.getInputStream(it).bufferedReader().use { r -> r.readText().trim() }
                        }
                        if (mimeText == "application/epub+zip" || entries.contains("meta-inf/container.xml")) {
                            FormatRegistry.findById("EPUB")
                        } else null
                    }
                    entries.any { it == "meta-inf/manifest.mf" } &&
                        entries.any { it.endsWith(".class") } -> FormatRegistry.findById("JAR")
                    else -> null
                }
            }
        }.getOrNull()
    }

    private fun detectByMagicBytes(b: ByteArray, extHint: FormatDescriptor?): FormatDescriptor? {
        // PNG
        if (b.size >= 8 &&
            b[0] == 0x89.toByte() && b[1] == 0x50.toByte() && b[2] == 0x4E.toByte() && b[3] == 0x47.toByte() &&
            b[4] == 0x0D.toByte() && b[5] == 0x0A.toByte() && b[6] == 0x1A.toByte() && b[7] == 0x0A.toByte()
        ) {
            return FormatRegistry.findById("PNG")
        }
        // JPEG
        if (b.size >= 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()) {
            return FormatRegistry.findById("JPG")
        }
        // GIF
        if (b.size >= 6 && startsWithAscii(b, "GIF87a") || startsWithAscii(b, "GIF89a")) {
            return FormatRegistry.findById("GIF")
        }
        // BMP
        if (b.size >= 2 && b[0] == 0x42.toByte() && b[1] == 0x4D.toByte()) {
            return FormatRegistry.findById("BMP")
        }
        // ICO (00 00 01 00)
        if (b.size >= 4 && b[0] == 0.toByte() && b[1] == 0.toByte() && b[2] == 1.toByte() && b[3] == 0.toByte()) {
            return FormatRegistry.findById("ICO")
        }
        // RIFF containers (WEBP, WAV, AVI)
        if (b.size >= 12 && startsWithAscii(b, "RIFF")) {
            val subType = asciiSlice(b, 8, 4)
            when (subType) {
                "WEBP" -> return FormatRegistry.findById("WEBP")
                "WAVE" -> return FormatRegistry.findById("WAV")
                "AVI " -> return FormatRegistry.findById("AVI")
            }
        }
        // PDF
        if (startsWithAscii(b, "%PDF-")) {
            return FormatRegistry.findById("PDF")
        }
        // RTF
        if (startsWithAscii(b, "{\\rtf")) {
            return FormatRegistry.findById("RTF")
        }
        // Matroska / WebM EBML
        if (b.size >= 4 &&
            b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()
        ) {
            val ascii = String(b, 0, minOf(b.size, 128), StandardCharsets.ISO_8859_1).lowercase(Locale.US)
            return if (ascii.contains("webm")) FormatRegistry.findById("WEBM") else FormatRegistry.findById("MKV")
        }
        // ISO-BMFF ftyp containers (MP4, M4A, MOV, 3GP, HEIC, AVIF)
        if (b.size >= 12 && asciiSlice(b, 4, 4) == "ftyp") {
            val brand = asciiSlice(b, 8, 4).lowercase(Locale.US)
            return when {
                brand.startsWith("hei") || brand == "mif1" || brand == "msf1" -> FormatRegistry.findById("HEIC")
                brand.startsWith("avi") -> FormatRegistry.findById("AVIF")
                brand == "m4a " -> FormatRegistry.findById("M4A")
                brand == "qt  " -> FormatRegistry.findById("MOV")
                brand.startsWith("3gp") || brand.startsWith("3g2") -> FormatRegistry.findById("THREE_GP")
                else -> {
                    if (extHint?.id in setOf("M4A", "MOV", "THREE_GP", "HEIC", "AVIF")) extHint
                    else FormatRegistry.findById("MP4")
                }
            }
        }
        // FLAC
        if (startsWithAscii(b, "fLaC")) return FormatRegistry.findById("FLAC")
        // OGG
        if (startsWithAscii(b, "OggS")) return FormatRegistry.findById("OGG")
        // MP3 (ID3 or MPEG frame sync)
        if (startsWithAscii(b, "ID3") ||
            (b.size >= 2 && b[0] == 0xFF.toByte() && (b[1].toInt() and 0xE0) == 0xE0)
        ) {
            if (extHint?.id in setOf("MP3", "M4A")) return extHint
            if (startsWithAscii(b, "ID3")) return FormatRegistry.findById("MP3")
        }
        // 7z
        if (b.size >= 6 &&
            b[0] == 0x37.toByte() && b[1] == 0x7A.toByte() && b[2] == 0xBC.toByte() &&
            b[3] == 0xAF.toByte() && b[4] == 0x27.toByte() && b[5] == 0x1C.toByte()
        ) {
            return FormatRegistry.findById("SEVEN_Z")
        }
        // RAR
        if (b.size >= 6 && startsWithAscii(b, "Rar!")) {
            return FormatRegistry.findById("RAR")
        }
        // GZIP / TAR.GZ
        if (b.size >= 2 && b[0] == 0x1F.toByte() && b[1] == 0x8B.toByte()) {
            return if (extHint?.id == "TAR_GZ") extHint else FormatRegistry.findById("GZ")
        }
        // BZIP2
        if (b.size >= 3 && startsWithAscii(b, "BZh")) {
            return FormatRegistry.findById("TAR_BZ2")
        }
        // XZ
        if (b.size >= 6 &&
            b[0] == 0xFD.toByte() && b[1] == 0x37.toByte() && b[2] == 0x7A.toByte() &&
            b[3] == 0x58.toByte() && b[4] == 0x5A.toByte() && b[5] == 0x00.toByte()
        ) {
            return FormatRegistry.findById("TAR_XZ")
        }
        // TAR (ustar at offset 257)
        if (b.size >= 263 && asciiSlice(b, 257, 5) == "ustar") {
            return FormatRegistry.findById("TAR")
        }
        // ZIP-based containers (check header hint for OOXML / EPUB / CBZ / JAR)
        if (isZipHeader(b)) {
            val headerLatin = String(b, 0, minOf(b.size, 512), StandardCharsets.ISO_8859_1).lowercase(Locale.US)
            if (headerLatin.contains("application/epub+zip")) return FormatRegistry.findById("EPUB")
            if (extHint?.id in setOf("DOCX", "XLSX", "PPTX", "EPUB", "CBZ", "JAR")) {
                return extHint
            }
            return FormatRegistry.findById("ZIP")
        }
        // Fonts
        if (startsWithAscii(b, "wOFF")) return FormatRegistry.findById("WOFF")
        if (startsWithAscii(b, "wOF2")) return FormatRegistry.findById("WOFF2")
        if (startsWithAscii(b, "OTTO")) return FormatRegistry.findById("OTF")
        if (b.size >= 4 && b[0] == 0x00.toByte() && b[1] == 0x01.toByte() &&
            b[2] == 0x00.toByte() && b[3] == 0x00.toByte() && extHint?.id == "TTF"
        ) {
            return FormatRegistry.findById("TTF")
        }
        // Binary STL (80-byte header + uint32 triangle count; only if extension is STL or ASCII doesn't look like text)
        if (extHint?.id == "STL" && b.size >= 84) {
            return FormatRegistry.findById("STL")
        }

        return null
    }

    private fun detectByTextSniffing(b: ByteArray, extHint: FormatDescriptor?): FormatDescriptor? {
        // Reject obvious binary blobs with control chars (other than whitespace/BOM)
        var controlCount = 0
        val sampleLen = minOf(b.size, 2048)
        for (i in 0 until sampleLen) {
            val u = b[i].toInt() and 0xFF
            if (u == 0 || (u < 0x20 && u != 0x09 && u != 0x0A && u != 0x0D)) {
                controlCount++
            }
        }
        if (controlCount > sampleLen / 20 + 2) return null

        val rawText = String(b, 0, sampleLen, StandardCharsets.UTF_8)
            .removePrefix("\uFEFF")
            .trimStart()
        if (rawText.isEmpty()) return extHint

        val lower = rawText.lowercase(Locale.US)

        // Subtitles
        if (lower.startsWith("webvtt")) return FormatRegistry.findById("VTT")
        if (lower.contains("[script info]") && lower.contains("[events]")) return FormatRegistry.findById("ASS")
        if (SRT_TIMESTAMP_REGEX.containsMatchIn(rawText)) return FormatRegistry.findById("SRT")
        if (LRC_TIMESTAMP_REGEX.containsMatchIn(rawText)) return FormatRegistry.findById("LRC")

        // XML / SVG / HTML / FB2 / GPX / KML
        if (lower.startsWith("<!doctype html") || lower.startsWith("<html")) {
            return FormatRegistry.findById("HTML")
        }
        if (lower.contains("<svg") && (lower.startsWith("<svg") || lower.startsWith("<?xml"))) {
            return FormatRegistry.findById("SVG")
        }
        if (lower.contains("<fictionbook")) return FormatRegistry.findById("FB2")
        if (lower.contains("<gpx")) return FormatRegistry.findById("GPX")
        if (lower.contains("<kml")) return FormatRegistry.findById("KML")
        if (lower.startsWith("<?xml") || (lower.startsWith("<") && lower.contains(">"))) {
            if (extHint?.id in setOf("HTML", "SVG", "FB2", "GPX", "KML", "XML")) return extHint
            return FormatRegistry.findById("XML")
        }

        // JSON / GeoJSON / NDJSON
        if (lower.startsWith("{") || lower.startsWith("[")) {
            if (lower.contains("\"featurecollection\"") ||
                (lower.contains("\"geometry\"") && lower.contains("\"coordinates\""))
            ) {
                return FormatRegistry.findById("GEOJSON")
            }
            if (extHint?.id == "NDJSON") return extHint
            if (extHint?.id == "GEOJSON") return extHint
            return FormatRegistry.findById("JSON")
        }

        // 3D ASCII & CAD
        if (lower.startsWith("ply\n") || lower.startsWith("ply\r\n")) return FormatRegistry.findById("PLY")
        if (rawText.startsWith("OFF\n") || rawText.startsWith("OFF\r\n")) return FormatRegistry.findById("OFF")
        if (lower.startsWith("solid ") && lower.contains("facet normal")) return FormatRegistry.findById("STL")
        if ((rawText.startsWith("0\nSECTION") || rawText.startsWith("0\r\nSECTION")) &&
            rawText.contains("ENTITIES")
        ) {
            return FormatRegistry.findById("DXF")
        }
        if (extHint?.id == "OBJ" || (rawText.lines().take(12).any { it.startsWith("v ") } &&
                rawText.lines().any { it.startsWith("f ") })) {
            return FormatRegistry.findById("OBJ")
        }

        // WKT Geospatial
        val wktPrefixes = listOf("point(", "point (", "linestring(", "linestring (", "polygon(", "polygon (", "multipoint", "multilinestring", "multipolygon")
        if (wktPrefixes.any { lower.startsWith(it) }) return FormatRegistry.findById("WKT")

        // If extension already gave a specific text format (MD, CSV, TSV, YAML, TOML, INI, PROPERTIES), trust it
        if (extHint != null) return extHint

        val lines = rawText.lines().filter { it.isNotBlank() }.take(6)
        if (lines.size >= 2) {
            val commaCounts = lines.map { it.count { c -> c == ',' } }
            if (commaCounts.first() >= 1 && commaCounts.all { it == commaCounts.first() }) {
                return FormatRegistry.findById("CSV")
            }
            val tabCounts = lines.map { it.count { c -> c == '\t' } }
            if (tabCounts.first() >= 1 && tabCounts.all { it == tabCounts.first() }) {
                return FormatRegistry.findById("TSV")
            }
        }
        if (rawText.startsWith("# ") || rawText.contains("\n## ")) return FormatRegistry.findById("MD")
        return FormatRegistry.findById("TXT")
    }

    private fun startsWithAscii(bytes: ByteArray, prefix: String): Boolean {
        if (bytes.size < prefix.length) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i].code.toByte()) return false
        }
        return true
    }

    private fun asciiSlice(bytes: ByteArray, offset: Int, length: Int): String {
        if (bytes.size < offset + length) return ""
        return String(bytes, offset, length, StandardCharsets.ISO_8859_1)
    }
}

package com.filee.pro.core.formats

data class ConversionStep(
    val sourceFormatId: String,
    val targetFormatId: String,
    val engineId: String
)

sealed interface RoutePlanResult {
    data class Supported(
        val steps: List<ConversionStep>,
        val isMultiStep: Boolean = steps.size > 1
    ) : RoutePlanResult

    data class Unsupported(
        val reasonFa: String,
        val isDesktopOnly: Boolean
    ) : RoutePlanResult
}

object ConversionRoutePlanner {

    private val imageReadFormats = setOf("JPG", "PNG", "WEBP", "BMP", "ICO", "GIF", "HEIC", "AVIF", "SVG")
    private val imageWriteFormats = setOf("JPG", "PNG", "WEBP", "BMP", "ICO", "SVG", "PDF")

    private val videoReadFormats = setOf("MP4", "WEBM", "THREE_GP", "MKV", "MOV", "AVI")
    private val videoWriteFormats = setOf("MP4", "WEBM", "THREE_GP")
    private val audioReadFormats = setOf("MP3", "M4A", "WAV", "FLAC", "OGG")
    private val audioWriteFormats = setOf("M4A", "WAV")
    private val frameExtractImageFormats = setOf("PNG", "JPG", "WEBP")
    private val subtitleFormats = setOf("SRT", "VTT", "ASS", "LRC", "TXT")

    private val archiveFormats = setOf("ZIP", "TAR", "TAR_GZ", "GZ", "TAR_BZ2", "TAR_XZ", "JAR", "CBZ")

    private val structuredDataFormats = setOf(
        "JSON", "CSV", "TSV", "XML", "YAML", "NDJSON", "PROPERTIES", "INI", "TOML"
    )
    private val geoFormats = setOf("GEOJSON", "GPX", "KML", "WKT", "CSV")

    private val docTextMarkupWriteFormats = setOf("TXT", "MD", "HTML", "RTF", "DOCX", "PDF")
    private val mesh3dFormats = setOf("OBJ", "STL", "PLY", "OFF")
    private val fontFormats = setOf("TTF", "OTF", "WOFF")

    private val directEdges: Map<String, List<Pair<String, String>>> by lazy { buildDirectEdges() }

    private fun buildDirectEdges(): Map<String, List<Pair<String, String>>> {
        val map = mutableMapOf<String, MutableList<Pair<String, String>>>()

        fun addEdge(from: String, to: String, engineId: String) {
            map.getOrPut(from) { mutableListOf() }.add(to to engineId)
        }

        // 1. Image & Vector (same-format allowed too for resize/compress/rotate/crop/bg-remove/DPI)
        for (src in imageReadFormats) {
            for (dst in imageWriteFormats) {
                val engine = if (dst == "PDF" && src != "SVG") EngineIds.PDF else EngineIds.IMAGE
                addEdge(src, dst, engine)
            }
        }

        // 2. PDF
        for (dst in setOf("PNG", "JPG", "WEBP", "TXT", "MD", "HTML", "PDF", "CBZ")) {
            val engine = if (dst == "CBZ") EngineIds.EBOOK else EngineIds.PDF
            addEdge("PDF", dst, engine)
        }

        // 3. Video -> Video / Audio / Frame image
        for (src in videoReadFormats) {
            for (dst in videoWriteFormats) {
                addEdge(src, dst, EngineIds.MEDIA)
            }
            for (dst in audioWriteFormats) {
                addEdge(src, dst, EngineIds.MEDIA)
            }
            for (dst in frameExtractImageFormats) {
                addEdge(src, dst, EngineIds.MEDIA)
            }
        }

        // 4. Audio -> Audio
        for (src in audioReadFormats) {
            for (dst in audioWriteFormats) {
                addEdge(src, dst, EngineIds.MEDIA)
            }
        }

        // 5. Subtitles <-> Subtitles / TXT
        for (src in subtitleFormats) {
            for (dst in subtitleFormats) {
                if (src == "TXT" && dst !in setOf("SRT", "VTT", "ASS", "LRC")) continue
                addEdge(src, dst, EngineIds.MEDIA)
            }
        }

        // 6. Archives & 7z read
        for (src in archiveFormats) {
            for (dst in archiveFormats) {
                if (src == "GZ" && dst != "ZIP" && dst != "TAR_GZ" && dst != "GZ") continue
                addEdge(src, dst, EngineIds.ARCHIVE)
            }
        }
        for (dst in setOf("ZIP", "TAR", "TAR_GZ", "TAR_BZ2", "TAR_XZ")) {
            addEdge("SEVEN_Z", dst, EngineIds.ARCHIVE)
        }

        // 7. Documents & Spreadsheets & Presentations
        for (src in setOf("TXT", "MD", "HTML", "RTF", "DOCX")) {
            for (dst in docTextMarkupWriteFormats) {
                val engine = if (dst == "PDF" && src in setOf("TXT", "MD", "HTML")) EngineIds.PDF else EngineIds.DOCUMENTS
                addEdge(src, dst, engine)
            }
        }
        for (dst in setOf("CSV", "TSV", "JSON", "HTML", "TXT", "MD", "PDF", "XLSX")) {
            addEdge("XLSX", dst, EngineIds.DOCUMENTS)
        }
        for (src in setOf("CSV", "TSV")) {
            addEdge(src, "XLSX", EngineIds.DOCUMENTS)
            addEdge(src, "PDF", EngineIds.DOCUMENTS)
            addEdge(src, "HTML", EngineIds.DOCUMENTS)
            addEdge(src, "MD", EngineIds.DOCUMENTS)
        }
        for (dst in setOf("TXT", "MD", "HTML", "PDF")) {
            addEdge("PPTX", dst, EngineIds.DOCUMENTS)
        }

        // 8. Structured Data & Geospatial
        for (src in structuredDataFormats) {
            for (dst in structuredDataFormats) {
                addEdge(src, dst, EngineIds.DATA)
            }
        }
        for (src in geoFormats) {
            for (dst in geoFormats) {
                if (src == "CSV" && dst == "CSV") continue
                addEdge(src, dst, EngineIds.DATA)
            }
        }

        // 9. E-books
        for (dst in setOf("HTML", "MD", "TXT", "PDF", "FB2", "EPUB")) {
            addEdge("EPUB", dst, EngineIds.EBOOK)
        }
        for (dst in setOf("EPUB", "HTML", "MD", "TXT", "PDF", "FB2")) {
            addEdge("FB2", dst, EngineIds.EBOOK)
        }
        for (dst in setOf("PDF", "PNG", "JPG")) {
            addEdge("CBZ", dst, EngineIds.EBOOK)
        }
        for (src in setOf("HTML", "MD", "TXT")) {
            addEdge(src, "EPUB", EngineIds.EBOOK)
            addEdge(src, "FB2", EngineIds.EBOOK)
        }

        // 10. CAD, 3D & Fonts
        for (dst in setOf("SVG", "PNG", "JPG", "WEBP", "PDF", "OBJ", "GEOJSON")) {
            addEdge("DXF", dst, EngineIds.CAD3D)
        }
        for (src in mesh3dFormats) {
            for (dst in mesh3dFormats) {
                addEdge(src, dst, EngineIds.CAD3D)
            }
        }
        for (src in fontFormats) {
            for (dst in setOf("TTF", "OTF", "WOFF", "JSON", "TXT", "PNG")) {
                addEdge(src, dst, EngineIds.CAD3D)
            }
        }

        return map
    }

    fun compatibleTargetsFor(source: FormatDescriptor): List<FormatDescriptor> {
        if (source.supportLevel == SupportLevel.DESKTOP_ONLY || !source.canRead) return emptyList()
        val ids = LinkedHashSet<String>()
        directEdges[source.id]?.forEach { (targetId, _) -> ids.add(targetId) }
        // Add 2-hop reachable targets (skipping identity unless direct)
        val firstHop = ids.toList()
        for (mid in firstHop) {
            directEdges[mid]?.forEach { (secondId, _) ->
                if (secondId != source.id) ids.add(secondId)
            }
        }
        return ids.mapNotNull { FormatRegistry.findById(it) }
            .sortedWith(compareBy<FormatDescriptor> { it.category != source.category }.thenBy { it.extension })
    }

    fun planRoute(source: FormatDescriptor, target: FormatDescriptor): RoutePlanResult {
        if (source.supportLevel == SupportLevel.DESKTOP_ONLY || !source.canRead) {
            return RoutePlanResult.Unsupported(
                reasonFa = source.noteFa.ifBlank {
                    "فرمت ${source.id} نیازمند موتورهای دسکتاپ است و به‌صورت آفلاین در اندروید پشتیبانی نمی‌شود."
                },
                isDesktopOnly = true
            )
        }
        if (target.supportLevel == SupportLevel.DESKTOP_ONLY || !target.canWrite) {
            return RoutePlanResult.Unsupported(
                reasonFa = target.noteFa.ifBlank {
                    "تولید خروجی با فرمت ${target.id} در نسخه آفلاین اندروید پشتیبانی نمی‌شود."
                },
                isDesktopOnly = target.supportLevel == SupportLevel.DESKTOP_ONLY
            )
        }

        val direct = directEdges[source.id]?.firstOrNull { it.first == target.id }
        if (direct != null) {
            return RoutePlanResult.Supported(
                steps = listOf(ConversionStep(source.id, target.id, direct.second))
            )
        }

        // BFS shortest 2-hop path
        val firstHops = directEdges[source.id].orEmpty()
        for ((mid, firstEngine) in firstHops) {
            if (mid == source.id) continue
            val second = directEdges[mid]?.firstOrNull { it.first == target.id }
            if (second != null) {
                return RoutePlanResult.Supported(
                    steps = listOf(
                        ConversionStep(source.id, mid, firstEngine),
                        ConversionStep(mid, target.id, second.second)
                    )
                )
            }
        }

        return RoutePlanResult.Unsupported(
            reasonFa = "تبدیل مستقیم یا چندمرحله‌ای از ${source.id} به ${target.id} تعریف نشده است.",
            isDesktopOnly = false
        )
    }
}

package com.filee.pro.engine.cad3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import com.filee.pro.core.engineapi.PdfPageSize
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

sealed interface DxfEntity {
    data class Line(val x1: Double, val y1: Double, val x2: Double, val y2: Double) : DxfEntity
    data class Polyline(val points: List<Pair<Double, Double>>, val closed: Boolean) : DxfEntity
    data class Circle(val cx: Double, val cy: Double, val r: Double) : DxfEntity
    data class Arc(val cx: Double, val cy: Double, val r: Double, val startDeg: Double, val endDeg: Double) : DxfEntity
    data class Point(val x: Double, val y: Double) : DxfEntity
    data class TextLabel(val x: Double, val y: Double, val text: String) : DxfEntity
}

object DxfCadConverter {

    fun parseAsciiDxf(raw: String): List<DxfEntity> {
        val lines = raw.replace("\r\n", "\n").lines()
        val pairs = mutableListOf<Pair<Int, String>>()
        var i = 0
        while (i + 1 < lines.size) {
            val code = lines[i].trim().toIntOrNull()
            if (code != null) {
                pairs.add(code to lines[i + 1].trim())
                i += 2
            } else {
                i += 1
            }
        }

        val entities = mutableListOf<DxfEntity>()
        var inEntities = false
        var idx = 0
        while (idx < pairs.size) {
            val (code, value) = pairs[idx]
            if (code == 2 && value.equals("ENTITIES", ignoreCase = true)) {
                inEntities = true
                idx++
                continue
            }
            if (inEntities && code == 0 && value.equals("ENDSEC", ignoreCase = true)) {
                break
            }
            if (inEntities && code == 0) {
                val nextEntityIdx = findNextEntityStart(pairs, idx + 1)
                val body = pairs.subList(idx + 1, nextEntityIdx)
                when (value.uppercase(Locale.US)) {
                    "LINE" -> parseLine(body)?.let(entities::add)
                    "LWPOLYLINE" -> parseLwPolyline(body)?.let(entities::add)
                    "CIRCLE" -> parseCircle(body)?.let(entities::add)
                    "ARC" -> parseArc(body)?.let(entities::add)
                    "POINT" -> parsePoint(body)?.let(entities::add)
                    "TEXT", "MTEXT" -> parseText(body)?.let(entities::add)
                    "POLYLINE" -> {
                        val (poly, jumpedIdx) = parseLegacyPolyline(pairs, idx + 1)
                        if (poly != null) entities.add(poly)
                        idx = jumpedIdx
                        continue
                    }
                }
                idx = nextEntityIdx
                continue
            }
            idx++
        }
        return entities
    }

    private fun findNextEntityStart(pairs: List<Pair<Int, String>>, from: Int): Int {
        for (k in from until pairs.size) {
            if (pairs[k].first == 0) return k
        }
        return pairs.size
    }

    private fun parseLine(body: List<Pair<Int, String>>): DxfEntity.Line? {
        var x1 = 0.0; var y1 = 0.0; var x2 = 0.0; var y2 = 0.0
        var hasCoords = false
        for ((c, v) in body) {
            when (c) {
                10 -> { x1 = v.toDoubleOrNull() ?: 0.0; hasCoords = true }
                20 -> y1 = v.toDoubleOrNull() ?: 0.0
                11 -> { x2 = v.toDoubleOrNull() ?: 0.0; hasCoords = true }
                21 -> y2 = v.toDoubleOrNull() ?: 0.0
            }
        }
        return if (hasCoords) DxfEntity.Line(x1, y1, x2, y2) else null
    }

    private fun parseLwPolyline(body: List<Pair<Int, String>>): DxfEntity.Polyline? {
        val points = mutableListOf<Pair<Double, Double>>()
        var curX: Double? = null
        var closed = false
        for ((c, v) in body) {
            when (c) {
                70 -> closed = ((v.toIntOrNull() ?: 0) and 1) == 1
                10 -> curX = v.toDoubleOrNull()
                20 -> {
                    val x = curX
                    val y = v.toDoubleOrNull()
                    if (x != null && y != null) {
                        points.add(x to y)
                        curX = null
                    }
                }
            }
        }
        return if (points.size >= 2) DxfEntity.Polyline(points, closed) else null
    }

    private fun parseLegacyPolyline(
        pairs: List<Pair<Int, String>>,
        startAfterPolyline: Int
    ): Pair<DxfEntity.Polyline?, Int> {
        val points = mutableListOf<Pair<Double, Double>>()
        var closed = false
        var idx = startAfterPolyline
        while (idx < pairs.size) {
            val (c, v) = pairs[idx]
            if (c == 70 && points.isEmpty()) {
                closed = ((v.toIntOrNull() ?: 0) and 1) == 1
            } else if (c == 0 && v.equals("VERTEX", ignoreCase = true)) {
                val nextIdx = findNextEntityStart(pairs, idx + 1)
                var vx: Double? = null; var vy: Double? = null
                for ((vc, vv) in pairs.subList(idx + 1, nextIdx)) {
                    if (vc == 10) vx = vv.toDoubleOrNull()
                    if (vc == 20) vy = vv.toDoubleOrNull()
                }
                if (vx != null && vy != null) points.add(vx to vy)
                idx = nextIdx
                continue
            } else if (c == 0 && v.equals("SEQEND", ignoreCase = true)) {
                return (if (points.size >= 2) DxfEntity.Polyline(points, closed) else null) to
                    findNextEntityStart(pairs, idx + 1)
            } else if (c == 0) {
                return (if (points.size >= 2) DxfEntity.Polyline(points, closed) else null) to idx
            }
            idx++
        }
        return (if (points.size >= 2) DxfEntity.Polyline(points, closed) else null) to idx
    }

    private fun parseCircle(body: List<Pair<Int, String>>): DxfEntity.Circle? {
        var cx = 0.0; var cy = 0.0; var r = 0.0
        for ((c, v) in body) {
            when (c) {
                10 -> cx = v.toDoubleOrNull() ?: 0.0
                20 -> cy = v.toDoubleOrNull() ?: 0.0
                40 -> r = v.toDoubleOrNull() ?: 0.0
            }
        }
        return if (r > 0.0) DxfEntity.Circle(cx, cy, r) else null
    }

    private fun parseArc(body: List<Pair<Int, String>>): DxfEntity.Arc? {
        var cx = 0.0; var cy = 0.0; var r = 0.0; var s = 0.0; var e = 360.0
        for ((c, v) in body) {
            when (c) {
                10 -> cx = v.toDoubleOrNull() ?: 0.0
                20 -> cy = v.toDoubleOrNull() ?: 0.0
                40 -> r = v.toDoubleOrNull() ?: 0.0
                50 -> s = v.toDoubleOrNull() ?: 0.0
                51 -> e = v.toDoubleOrNull() ?: 360.0
            }
        }
        return if (r > 0.0) DxfEntity.Arc(cx, cy, r, s, e) else null
    }

    private fun parsePoint(body: List<Pair<Int, String>>): DxfEntity.Point? {
        var x: Double? = null; var y: Double? = null
        for ((c, v) in body) {
            if (c == 10) x = v.toDoubleOrNull()
            if (c == 20) y = v.toDoubleOrNull()
        }
        return if (x != null && y != null) DxfEntity.Point(x, y) else null
    }

    private fun parseText(body: List<Pair<Int, String>>): DxfEntity.TextLabel? {
        var x = 0.0; var y = 0.0; var text = ""
        for ((c, v) in body) {
            when (c) {
                10 -> x = v.toDoubleOrNull() ?: 0.0
                20 -> y = v.toDoubleOrNull() ?: 0.0
                1 -> text = v
            }
        }
        return if (text.isNotBlank()) DxfEntity.TextLabel(x, y, text) else null
    }

    private data class Bounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
        val width: Double get() = max(1.0, maxX - minX)
        val height: Double get() = max(1.0, maxY - minY)
    }

    private fun computeBounds(entities: List<DxfEntity>): Bounds {
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY

        fun include(x: Double, y: Double) {
            minX = min(minX, x); minY = min(minY, y)
            maxX = max(maxX, x); maxY = max(maxY, y)
        }

        for (e in entities) {
            when (e) {
                is DxfEntity.Line -> {
                    include(e.x1, e.y1); include(e.x2, e.y2)
                }
                is DxfEntity.Polyline -> e.points.forEach { include(it.first, it.second) }
                is DxfEntity.Circle -> {
                    include(e.cx - e.r, e.cy - e.r); include(e.cx + e.r, e.cy + e.r)
                }
                is DxfEntity.Arc -> {
                    include(e.cx - e.r, e.cy - e.r); include(e.cx + e.r, e.cy + e.r)
                }
                is DxfEntity.Point -> include(e.x, e.y)
                is DxfEntity.TextLabel -> include(e.x, e.y)
            }
        }
        if (!minX.isFinite()) return Bounds(0.0, 0.0, 100.0, 100.0)
        return Bounds(minX, minY, maxX, maxY)
    }

    fun toSvg(entities: List<DxfEntity>, targetSize: Int = 1000): String {
        val b = computeBounds(entities)
        val pad = max(b.width, b.height) * 0.05
        val scale = (targetSize - 80.0) / max(b.width + pad * 2, b.height + pad * 2)
        val stroke = max(1.0, targetSize / 400.0)

        fun tx(x: Double) = 40.0 + (x - b.minX + pad) * scale
        fun ty(y: Double) = targetSize - (40.0 + (y - b.minY + pad) * scale)

        return buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $targetSize $targetSize" width="$targetSize" height="$targetSize">""")
            append('\n')
            append("""  <rect width="100%" height="100%" fill="#FFFFFF"/>""").append('\n')
            for (e in entities) {
                when (e) {
                    is DxfEntity.Line -> append(
                        String.format(
                            Locale.US,
                            """  <line x1="%.2f" y1="%.2f" x2="%.2f" y2="%.2f" stroke="#1E293B" stroke-width="%.2f"/>%n""",
                            tx(e.x1), ty(e.y1), tx(e.x2), ty(e.y2), stroke
                        )
                    )
                    is DxfEntity.Polyline -> {
                        val pts = e.points.joinToString(" ") {
                            String.format(Locale.US, "%.2f,%.2f", tx(it.first), ty(it.second))
                        }
                        val tag = if (e.closed) "polygon" else "polyline"
                        append("""  <$tag points="$pts" fill="none" stroke="#1E293B" stroke-width="${String.format(Locale.US, "%.2f", stroke)}"/>""").append('\n')
                    }
                    is DxfEntity.Circle -> append(
                        String.format(
                            Locale.US,
                            """  <circle cx="%.2f" cy="%.2f" r="%.2f" fill="none" stroke="#0F766E" stroke-width="%.2f"/>%n""",
                            tx(e.cx), ty(e.cy), e.r * scale, stroke
                        )
                    )
                    is DxfEntity.Arc -> {
                        val pts = sampleArcPoints(e.cx, e.cy, e.r, e.startDeg, e.endDeg).joinToString(" ") {
                            String.format(Locale.US, "%.2f,%.2f", tx(it.first), ty(it.second))
                        }
                        append("""  <polyline points="$pts" fill="none" stroke="#0F766E" stroke-width="${String.format(Locale.US, "%.2f", stroke)}"/>""").append('\n')
                    }
                    is DxfEntity.Point -> append(
                        String.format(
                            Locale.US,
                            """  <circle cx="%.2f" cy="%.2f" r="2.5" fill="#DC2626"/>%n""",
                            tx(e.x), ty(e.y)
                        )
                    )
                    is DxfEntity.TextLabel -> {
                        val safe = e.text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                        append(
                            String.format(
                                Locale.US,
                                """  <text x="%.2f" y="%.2f" font-size="14" fill="#334155">%s</text>%n""",
                                tx(e.x), ty(e.y), safe
                            )
                        )
                    }
                }
            }
            append("</svg>\n")
        }
    }

    fun renderToCanvas(entities: List<DxfEntity>, canvas: Canvas, width: Int, height: Int) {
        canvas.drawColor(Color.WHITE)
        val b = computeBounds(entities)
        val margin = 40f
        val availW = (width - margin * 2).coerceAtLeast(10f)
        val availH = (height - margin * 2).coerceAtLeast(10f)
        val scale = min(availW / b.width.toFloat(), availH / b.height.toFloat())
        fun sx(x: Double) = margin + ((x - b.minX) * scale).toFloat()
        fun sy(y: Double) = height - (margin + ((y - b.minY) * scale).toFloat())

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = max(2f, width / 400f)
            style = Paint.Style.STROKE
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = max(14f, width / 55f)
        }

        for (e in entities) {
            when (e) {
                is DxfEntity.Line -> canvas.drawLine(sx(e.x1), sy(e.y1), sx(e.x2), sy(e.y2), linePaint)
                is DxfEntity.Polyline -> {
                    for (k in 0 until e.points.size - 1) {
                        val a = e.points[k]; val p = e.points[k + 1]
                        canvas.drawLine(sx(a.first), sy(a.second), sx(p.first), sy(p.second), linePaint)
                    }
                    if (e.closed && e.points.size >= 3) {
                        val a = e.points.last(); val p = e.points.first()
                        canvas.drawLine(sx(a.first), sy(a.second), sx(p.first), sy(p.second), linePaint)
                    }
                }
                is DxfEntity.Circle -> canvas.drawCircle(sx(e.cx), sy(e.cy), (e.r * scale).toFloat(), linePaint)
                is DxfEntity.Arc -> {
                    val r = (e.r * scale).toFloat()
                    val cx = sx(e.cx); val cy = sy(e.cy)
                    val oval = RectF(cx - r, cy - r, cx + r, cy + r)
                    val sweep = ((e.endDeg - e.startDeg + 360.0) % 360.0).let { if (it == 0.0) 360.0 else it }
                    canvas.drawArc(oval, (-e.startDeg).toFloat(), (-sweep).toFloat(), false, linePaint)
                }
                is DxfEntity.Point -> canvas.drawCircle(sx(e.x), sy(e.y), 4f, linePaint)
                is DxfEntity.TextLabel -> canvas.drawText(e.text, sx(e.x), sy(e.y), textPaint)
            }
        }
    }

    fun writeBitmap(entities: List<DxfEntity>, formatId: String, quality: Int, outFile: File) {
        val size = 1200
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            renderToCanvas(entities, Canvas(bmp), size, size)
            val compressFormat = when (formatId) {
                "JPG" -> Bitmap.CompressFormat.JPEG
                "WEBP" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                else -> Bitmap.CompressFormat.PNG
            }
            outFile.outputStream().use { bmp.compress(compressFormat, quality.coerceIn(10, 100), it) }
        } finally {
            bmp.recycle()
        }
    }

    fun writePdf(entities: List<DxfEntity>, pageSize: PdfPageSize, outFile: File) {
        val pageW = if (pageSize == PdfPageSize.LETTER) 612 else 595
        val pageH = if (pageSize == PdfPageSize.LETTER) 792 else 842
        val renderW = pageW * 2
        val renderH = pageH * 2
        val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
        val jpegBytes = try {
            renderToCanvas(entities, Canvas(bmp), renderW, renderH)
            ByteArrayOutputStream().use { bos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, bos)
                bos.toByteArray()
            }
        } finally {
            bmp.recycle()
        }
        writeSingleImagePdf14(
            jpegBytes = jpegBytes,
            imgWidthPx = renderW,
            imgHeightPx = renderH,
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            outFile = outFile
        )
    }

    private fun writeSingleImagePdf14(
        jpegBytes: ByteArray,
        imgWidthPx: Int,
        imgHeightPx: Int,
        pageWidthPt: Int,
        pageHeightPt: Int,
        outFile: File
    ) {
        val bos = ByteArrayOutputStream()
        val offsets = ArrayList<Int>(6)
        fun writeAscii(s: String) = bos.write(s.toByteArray(StandardCharsets.US_ASCII))

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        val contentStr = String.format(Locale.US, "q %d 0 0 %d 0 0 cm /Im1 Do Q\n", pageWidthPt, pageHeightPt)

        offsets.add(bos.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets.add(bos.size())
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")

        offsets.add(bos.size())
        writeAscii("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidthPt $pageHeightPt] /Resources << /XObject << /Im1 5 0 R >> >> /Contents 4 0 R >>\nendobj\n")

        offsets.add(bos.size())
        writeAscii("4 0 obj\n<< /Length ${contentStr.length} >>\nstream\n$contentStr\nendstream\nendobj\n")

        offsets.add(bos.size())
        writeAscii("5 0 obj\n<< /Type /XObject /Subtype /Image /Width $imgWidthPx /Height $imgHeightPx /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n")
        bos.write(jpegBytes)
        writeAscii("\nendstream\nendobj\n")

        val xrefOffset = bos.size()
        writeAscii("xref\n0 6\n")
        writeAscii("0000000000 65535 f \n")
        for (off in offsets) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        writeAscii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        outFile.writeBytes(bos.toByteArray())
    }

    fun toObjWireframe(entities: List<DxfEntity>): String = buildString {
        append("# DXF wireframe exported by Filee Pro\n")
        var vCount = 0
        fun addVertex(x: Double, y: Double): Int {
            vCount++
            append(String.format(Locale.US, "v %.6f %.6f 0.000000\n", x, y))
            return vCount
        }
        for (e in entities) {
            when (e) {
                is DxfEntity.Line -> {
                    val a = addVertex(e.x1, e.y1)
                    val b = addVertex(e.x2, e.y2)
                    append("l $a $b\n")
                }
                is DxfEntity.Polyline -> {
                    val ids = e.points.map { addVertex(it.first, it.second) }
                    if (ids.size >= 2) {
                        append("l ").append(ids.joinToString(" "))
                        if (e.closed) append(' ').append(ids.first())
                        append('\n')
                    }
                }
                is DxfEntity.Circle -> {
                    val pts = sampleArcPoints(e.cx, e.cy, e.r, 0.0, 360.0, 32)
                    val ids = pts.map { addVertex(it.first, it.second) }
                    append("l ").append(ids.joinToString(" ")).append(' ').append(ids.first()).append('\n')
                }
                is DxfEntity.Arc -> {
                    val pts = sampleArcPoints(e.cx, e.cy, e.r, e.startDeg, e.endDeg, 24)
                    val ids = pts.map { addVertex(it.first, it.second) }
                    if (ids.size >= 2) append("l ").append(ids.joinToString(" ")).append('\n')
                }
                is DxfEntity.Point -> addVertex(e.x, e.y)
                is DxfEntity.TextLabel -> Unit
            }
        }
    }

    fun toGeoJson(entities: List<DxfEntity>): String {
        val features = mutableListOf<String>()
        for (e in entities) {
            when (e) {
                is DxfEntity.Line -> features.add(
                    String.format(
                        Locale.US,
                        """{"type":"Feature","geometry":{"type":"LineString","coordinates":[[%.6f,%.6f],[%.6f,%.6f]]},"properties":{"entity":"LINE"}}""",
                        e.x1, e.y1, e.x2, e.y2
                    )
                )
                is DxfEntity.Polyline -> {
                    val ring = (if (e.closed) e.points + e.points.first() else e.points)
                        .joinToString(",") { String.format(Locale.US, "[%.6f,%.6f]", it.first, it.second) }
                    val geom = if (e.closed) """{"type":"Polygon","coordinates":[[$ring]]}"""
                    else """{"type":"LineString","coordinates":[$ring]}"""
                    features.add("""{"type":"Feature","geometry":$geom,"properties":{"entity":"POLYLINE"}}""")
                }
                is DxfEntity.Circle -> {
                    val ring = sampleArcPoints(e.cx, e.cy, e.r, 0.0, 360.0, 32)
                    val closed = (ring + ring.first()).joinToString(",") { String.format(Locale.US, "[%.6f,%.6f]", it.first, it.second) }
                    features.add("""{"type":"Feature","geometry":{"type":"Polygon","coordinates":[[$closed]]},"properties":{"entity":"CIRCLE"}}""")
                }
                is DxfEntity.Arc -> {
                    val pts = sampleArcPoints(e.cx, e.cy, e.r, e.startDeg, e.endDeg, 24)
                        .joinToString(",") { String.format(Locale.US, "[%.6f,%.6f]", it.first, it.second) }
                    features.add("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[$pts]},"properties":{"entity":"ARC"}}""")
                }
                is DxfEntity.Point -> features.add(
                    String.format(
                        Locale.US,
                        """{"type":"Feature","geometry":{"type":"Point","coordinates":[%.6f,%.6f]},"properties":{"entity":"POINT"}}""",
                        e.x, e.y
                    )
                )
                is DxfEntity.TextLabel -> Unit
            }
        }
        return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
    }

    private fun sampleArcPoints(
        cx: Double,
        cy: Double,
        r: Double,
        startDeg: Double,
        endDeg: Double,
        segments: Int = 24
    ): List<Pair<Double, Double>> {
        val sweep = ((endDeg - startDeg + 360.0) % 360.0).let { if (it == 0.0) 360.0 else it }
        return (0..segments).map { step ->
            val deg = startDeg + sweep * (step.toDouble() / segments)
            val rad = Math.toRadians(deg)
            (cx + r * cos(rad)) to (cy + r * sin(rad))
        }
    }
}

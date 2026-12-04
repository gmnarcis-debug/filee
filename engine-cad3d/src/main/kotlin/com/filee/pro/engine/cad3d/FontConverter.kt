package com.filee.pro.engine.cad3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.Inflater

data class FontMetadata(
    val sfntFlavor: String,
    val isCffOpenType: Boolean,
    val numTables: Int,
    val tables: List<String>,
    val unitsPerEm: Int?,
    val numGlyphs: Int?,
    val familyName: String,
    val subfamilyName: String,
    val versionString: String,
    val byteSize: Long
)

object FontConverter {

    private const val WOFF_SIGNATURE = 0x774F4646 // 'wOFF'
    private const val SFNT_TRUETYPE = 0x00010000
    private const val SFNT_OTTO = 0x4F54544F // 'OTTO'
    private const val SFNT_TRUE = 0x74727565 // 'true'

    private data class SfntTable(
        val tag: Int,
        val tagStr: String,
        val checksum: Long,
        val data: ByteArray
    )

    fun isWoff(bytes: ByteArray): Boolean {
        if (bytes.size < 44) return false
        return ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int == WOFF_SIGNATURE
    }

    fun isSfnt(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val flavor = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        return flavor == SFNT_TRUETYPE || flavor == SFNT_OTTO || flavor == SFNT_TRUE
    }

    fun sfntToWoff(sfntBytes: ByteArray): ByteArray {
        val (flavor, tables) = parseSfntTables(sfntBytes)
        val sortedTables = tables.sortedBy { it.tag.toUInt() }
        val numTables = sortedTables.size
        val headerSize = 44
        val dirSize = numTables * 20
        var offset = headerSize + dirSize
        var totalSfntSize = 12 + numTables * 16

        val compressedBlobs = mutableListOf<Pair<SfntTable, ByteArray>>()
        for (tbl in sortedTables) {
            val rawLen = tbl.data.size
            totalSfntSize += ((rawLen + 3) and -4)
            val deflated = deflateZlib(tbl.data)
            val stored = if (deflated.size < rawLen) deflated else tbl.data
            compressedBlobs.add(tbl to stored)
        }

        val totalWoffSize = compressedBlobs.fold(offset) { acc, (_, blob) ->
            acc + ((blob.size + 3) and -4)
        }

        val out = ByteBuffer.allocate(totalWoffSize).order(ByteOrder.BIG_ENDIAN)
        out.putInt(WOFF_SIGNATURE)
        out.putInt(flavor)
        out.putInt(totalWoffSize)
        out.putShort(numTables.toShort())
        out.putShort(0) // reserved
        out.putInt(totalSfntSize)
        out.putShort(1) // majorVersion
        out.putShort(0) // minorVersion
        out.putInt(0) // metaOffset
        out.putInt(0) // metaLength
        out.putInt(0) // metaOrigLength
        out.putInt(0) // privOffset
        out.putInt(0) // privLength

        var dataCursor = offset
        for ((tbl, blob) in compressedBlobs) {
            out.putInt(tbl.tag)
            out.putInt(dataCursor)
            out.putInt(blob.size)
            out.putInt(tbl.data.size)
            out.putInt(tbl.checksum.toInt())
            dataCursor += ((blob.size + 3) and -4)
        }

        for ((_, blob) in compressedBlobs) {
            out.put(blob)
            val pad = (4 - (blob.size % 4)) % 4
            repeat(pad) { out.put(0) }
        }
        return out.array()
    }

    fun woffToSfnt(woffBytes: ByteArray): ByteArray {
        val bb = ByteBuffer.wrap(woffBytes).order(ByteOrder.BIG_ENDIAN)
        require(woffBytes.size >= 44 && bb.int == WOFF_SIGNATURE) { "فایل WOFF1 معتبر نیست." }
        val flavor = bb.int
        bb.int // length
        val numTables = bb.short.toInt() and 0xFFFF
        bb.short // reserved
        bb.int // totalSfntSize
        bb.position(44)

        val tables = mutableListOf<SfntTable>()
        for (i in 0 until numTables) {
            val tag = bb.int
            val offset = bb.int
            val compLength = bb.int
            val origLength = bb.int
            val origChecksum = bb.int.toLong() and 0xFFFFFFFFL
            require(offset >= 44 && compLength >= 0 && offset + compLength <= woffBytes.size) {
                "ساختار جدول WOFF خارج از محدوده است."
            }
            val compressedSlice = woffBytes.copyOfRange(offset, offset + compLength)
            val raw = if (compLength < origLength) inflateZlib(compressedSlice, origLength) else compressedSlice
            tables.add(SfntTable(tag, tagToString(tag), origChecksum, raw))
        }
        return buildSfnt(flavor, tables)
    }

    fun normalizeSfntBytes(bytes: ByteArray): ByteArray {
        val source = if (isWoff(bytes)) woffToSfnt(bytes) else bytes
        val (flavor, tables) = parseSfntTables(source)
        return buildSfnt(flavor, tables)
    }

    fun inspectFont(bytes: ByteArray): FontMetadata {
        val sfntBytes = if (isWoff(bytes)) woffToSfnt(bytes) else bytes
        val (flavor, tables) = parseSfntTables(sfntBytes)
        val tableMap = tables.associateBy { it.tagStr }

        val unitsPerEm = tableMap["head"]?.data?.let { head ->
            if (head.size >= 20) ByteBuffer.wrap(head, 18, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF else null
        }
        val numGlyphs = tableMap["maxp"]?.data?.let { maxp ->
            if (maxp.size >= 6) ByteBuffer.wrap(maxp, 4, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF else null
        }

        val names = tableMap["name"]?.data?.let(::parseNameTable).orEmpty()
        return FontMetadata(
            sfntFlavor = tagToString(flavor).let { if (flavor == SFNT_TRUETYPE) "TrueType (0x00010000)" else it },
            isCffOpenType = flavor == SFNT_OTTO,
            numTables = tables.size,
            tables = tables.map { it.tagStr },
            unitsPerEm = unitsPerEm,
            numGlyphs = numGlyphs,
            familyName = names[1] ?: "Unknown Family",
            subfamilyName = names[2] ?: "Regular",
            versionString = names[5] ?: "1.0",
            byteSize = bytes.size.toLong()
        )
    }

    fun renderSpecimenPng(fontFile: File, bytes: ByteArray, outFile: File) {
        val meta = runCatching { inspectFont(bytes) }.getOrNull()
        var tempSfntFile: File? = null
        val typeface = runCatching {
            when {
                isSfnt(bytes) -> Typeface.createFromFile(fontFile)
                isWoff(bytes) -> {
                    val sfnt = woffToSfnt(bytes)
                    val parent = outFile.parentFile ?: fontFile.parentFile
                    val tmp = File(parent, ".specimen_${System.nanoTime()}.ttf")
                    tmp.writeBytes(sfnt)
                    tempSfntFile = tmp
                    Typeface.createFromFile(tmp)
                }
                else -> Typeface.DEFAULT
            }
        }.getOrDefault(Typeface.DEFAULT)
        tempSfntFile?.delete()

        val width = 1080
        val height = 640
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 44f
                this.typeface = typeface
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(51, 65, 85)
                textSize = 36f
                this.typeface = typeface
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 24f
            }

            val title = meta?.let { "${it.familyName} — ${it.subfamilyName}" } ?: fontFile.nameWithoutExtension
            canvas.drawText(title, 48f, 90f, titlePaint)
            canvas.drawText("آزمایش نمونه حروف فارسی: گچ‌پژ، الفبای استاندارد فایلی", 48f, 200f, bodyPaint)
            canvas.drawText("ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz", 48f, 290f, bodyPaint)
            canvas.drawText("0123456789 ۰۱۲۳۴۵۶۷۸۹ !@#\$%&*()", 48f, 380f, bodyPaint)
            val footer = meta?.let {
                "Flavor: ${it.sfntFlavor} | Tables: ${it.numTables} | Glyphs: ${it.numGlyphs ?: "-"} | UPM: ${it.unitsPerEm ?: "-"}"
            } ?: "Font Specimen — Filee Pro"
            canvas.drawText(footer, 48f, 540f, metaPaint)

            outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bmp.recycle()
        }
    }

    fun toJson(meta: FontMetadata): String {
        val tablesJson = meta.tables.joinToString(",") { "\"${escapeJson(it)}\"" }
        return """{
  "familyName": "${escapeJson(meta.familyName)}",
  "subfamilyName": "${escapeJson(meta.subfamilyName)}",
  "version": "${escapeJson(meta.versionString)}",
  "sfntFlavor": "${escapeJson(meta.sfntFlavor)}",
  "isCffOpenType": ${meta.isCffOpenType},
  "numTables": ${meta.numTables},
  "unitsPerEm": ${meta.unitsPerEm ?: "null"},
  "numGlyphs": ${meta.numGlyphs ?: "null"},
  "byteSize": ${meta.byteSize},
  "tables": [$tablesJson]
}
"""
    }

    fun toTextReport(meta: FontMetadata): String = buildString {
        append("Family: ").append(meta.familyName).append('\n')
        append("Subfamily: ").append(meta.subfamilyName).append('\n')
        append("Version: ").append(meta.versionString).append('\n')
        append("SFNT Flavor: ").append(meta.sfntFlavor).append('\n')
        append("Tables (").append(meta.numTables).append("): ").append(meta.tables.joinToString(", ")).append('\n')
        append("UnitsPerEm: ").append(meta.unitsPerEm ?: "-").append('\n')
        append("Glyphs: ").append(meta.numGlyphs ?: "-").append('\n')
        append("SizeBytes: ").append(meta.byteSize).append('\n')
    }

    private fun parseSfntTables(bytes: ByteArray): Pair<Int, List<SfntTable>> {
        require(isSfnt(bytes)) { "فایل فونت SFNT (TTF/OTF) معتبر نیست." }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val flavor = bb.int
        val numTables = bb.short.toInt() and 0xFFFF
        bb.short // searchRange
        bb.short // entrySelector
        bb.short // rangeShift
        require(bytes.size >= 12 + numTables * 16) { "جدول دایرکتوری فونت ناقص است." }

        val tables = mutableListOf<SfntTable>()
        for (i in 0 until numTables) {
            val tag = bb.int
            val checksum = bb.int.toLong() and 0xFFFFFFFFL
            val offset = bb.int
            val length = bb.int
            require(offset >= 0 && length >= 0 && offset + length <= bytes.size) {
                "جدول ${tagToString(tag)} در فونت معتبر نیست."
            }
            val data = bytes.copyOfRange(offset, offset + length)
            tables.add(SfntTable(tag, tagToString(tag), checksum, data))
        }
        return flavor to tables
    }

    private fun buildSfnt(flavor: Int, tables: List<SfntTable>): ByteArray {
        val sorted = tables.sortedBy { it.tag.toUInt() }
        val numTables = sorted.size
        val headerAndDirSize = 12 + numTables * 16
        val totalSize = sorted.fold(headerAndDirSize) { acc, t -> acc + ((t.data.size + 3) and -4) }

        var maxPow2 = 1
        var entrySelector = 0
        while (maxPow2 * 2 <= numTables) {
            maxPow2 *= 2
            entrySelector++
        }
        val searchRange = maxPow2 * 16
        val rangeShift = numTables * 16 - searchRange

        val bb = ByteBuffer.allocate(totalSize).order(ByteOrder.BIG_ENDIAN)
        bb.putInt(flavor)
        bb.putShort(numTables.toShort())
        bb.putShort(searchRange.toShort())
        bb.putShort(entrySelector.toShort())
        bb.putShort(rangeShift.toShort())

        var dataOffset = headerAndDirSize
        for (tbl in sorted) {
            val checksum = calcTableChecksum(tbl.data)
            bb.putInt(tbl.tag)
            bb.putInt(checksum.toInt())
            bb.putInt(dataOffset)
            bb.putInt(tbl.data.size)
            dataOffset += ((tbl.data.size + 3) and -4)
        }
        for (tbl in sorted) {
            bb.put(tbl.data)
            val pad = (4 - (tbl.data.size % 4)) % 4
            repeat(pad) { bb.put(0) }
        }
        return bb.array()
    }

    private fun parseNameTable(data: ByteArray): Map<Int, String> {
        if (data.size < 6) return emptyMap()
        val bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        bb.short // format
        val count = bb.short.toInt() and 0xFFFF
        val stringOffset = bb.short.toInt() and 0xFFFF
        val result = linkedMapOf<Int, String>()
        for (i in 0 until count) {
            if (bb.remaining() < 12) break
            val platformId = bb.short.toInt() and 0xFFFF
            bb.short // encodingId
            bb.short // languageId
            val nameId = bb.short.toInt() and 0xFFFF
            val length = bb.short.toInt() and 0xFFFF
            val offset = bb.short.toInt() and 0xFFFF
            val absStart = stringOffset + offset
            if (absStart >= 0 && absStart + length <= data.size) {
                val slice = data.copyOfRange(absStart, absStart + length)
                val decoded = if (platformId == 3 || platformId == 0) {
                    String(slice, StandardCharsets.UTF_16BE)
                } else {
                    String(slice, StandardCharsets.ISO_8859_1)
                }.trim('\u0000', ' ')
                if (decoded.isNotEmpty() && (!result.containsKey(nameId) || platformId == 3)) {
                    result[nameId] = decoded
                }
            }
        }
        return result
    }

    private fun calcTableChecksum(data: ByteArray): Long {
        val paddedLen = (data.size + 3) and -4
        var sum = 0L
        var i = 0
        while (i < paddedLen) {
            var word = 0L
            for (b in 0..3) {
                val byteVal = if (i + b < data.size) (data[i + b].toLong() and 0xFFL) else 0L
                word = (word shl 8) or byteVal
            }
            sum = (sum + word) and 0xFFFFFFFFL
            i += 4
        }
        return sum
    }

    private fun deflateZlib(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val bos = ByteArrayOutputStream(input.size)
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            bos.write(buf, 0, count)
        }
        deflater.end()
        return bos.toByteArray()
    }

    private fun inflateZlib(compressed: ByteArray, expectedLen: Int): ByteArray {
        val inflater = Inflater()
        inflater.setInput(compressed)
        val out = ByteArray(expectedLen)
        var offset = 0
        while (!inflater.finished() && offset < expectedLen) {
            val count = inflater.inflate(out, offset, expectedLen - offset)
            if (count == 0 && inflater.needsInput()) break
            offset += count
        }
        inflater.end()
        return out
    }

    private fun tagToString(tag: Int): String {
        val bytes = byteArrayOf(
            ((tag ushr 24) and 0xFF).toByte(),
            ((tag ushr 16) and 0xFF).toByte(),
            ((tag ushr 8) and 0xFF).toByte(),
            (tag and 0xFF).toByte()
        )
        return String(bytes, StandardCharsets.US_ASCII)
    }

    private fun escapeJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
}

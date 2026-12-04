package com.filee.pro.engine.cad3d

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Mesh3d(
    val name: String = "FileeMesh",
    val vertices: List<Vec3>,
    val faces: List<IntArray>
) {
    fun triangulate(): List<Triple<Vec3, Vec3, Vec3>> {
        val triangles = ArrayList<Triple<Vec3, Vec3, Vec3>>(faces.size)
        for (face in faces) {
            if (face.size < 3) continue
            val v0 = vertices.getOrNull(face[0]) ?: continue
            for (i in 1 until face.size - 1) {
                val v1 = vertices.getOrNull(face[i]) ?: continue
                val v2 = vertices.getOrNull(face[i + 1]) ?: continue
                triangles.add(Triple(v0, v1, v2))
            }
        }
        return triangles
    }
}

object Mesh3dConverter {

    private const val MAX_BINARY_STL_TRIANGLES = 2_000_000

    fun parse(formatId: String, file: File): Mesh3d {
        return when (formatId) {
            "OBJ" -> parseObj(file.readText(StandardCharsets.UTF_8))
            "STL" -> parseStl(file.readBytes())
            "PLY" -> parsePly(file.readText(StandardCharsets.UTF_8))
            "OFF" -> parseOff(file.readText(StandardCharsets.UTF_8))
            else -> error("فرمت مش سه‌بعدی پشتیبانی نمی‌شود: $formatId")
        }
    }

    fun write(formatId: String, mesh: Mesh3d, outFile: File) {
        when (formatId) {
            "OBJ" -> outFile.writeText(toObj(mesh), StandardCharsets.UTF_8)
            "STL" -> outFile.writeText(toAsciiStl(mesh), StandardCharsets.UTF_8)
            "PLY" -> outFile.writeText(toAsciiPly(mesh), StandardCharsets.UTF_8)
            "OFF" -> outFile.writeText(toOff(mesh), StandardCharsets.UTF_8)
            else -> error("فرمت خروجی مش سه‌بعدی پشتیبانی نمی‌شود: $formatId")
        }
    }

    private fun parseObj(raw: String): Mesh3d {
        val vertices = mutableListOf<Vec3>()
        val faces = mutableListOf<IntArray>()
        var name = "ObjMesh"
        for (rawLine in raw.lines()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("""\s+"""))
            when (parts[0]) {
                "o", "g" -> if (parts.size > 1) name = parts[1]
                "v" -> if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: 0f
                    val y = parts[2].toFloatOrNull() ?: 0f
                    val z = parts[3].toFloatOrNull() ?: 0f
                    vertices.add(Vec3(x, y, z))
                }
                    "f" -> if (parts.size >= 4) {
                    val indices = parts.drop(1).mapNotNull { token ->
                        val vIdx = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                        val resolved = if (vIdx > 0) vIdx - 1 else vertices.size + vIdx
                        resolved.takeIf { it in vertices.indices }
                    }.toIntArray()
                    if (indices.size >= 3) faces.add(indices)
                }
            }
        }
        require(vertices.isNotEmpty()) { "فایل OBJ فاقد راس‌های معتبر است." }
        return Mesh3d(name = name, vertices = vertices, faces = faces)
    }

    private fun parseStl(bytes: ByteArray): Mesh3d {
        if (bytes.size >= 84) {
            val triCount = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val expectedBinarySize = 84L + triCount.toLong() * 50L
            if (triCount in 1..MAX_BINARY_STL_TRIANGLES && expectedBinarySize == bytes.size.toLong()) {
                return parseBinaryStl(bytes, triCount)
            }
        }
        return parseAsciiStl(String(bytes, StandardCharsets.UTF_8))
    }

    private fun parseBinaryStl(bytes: ByteArray, triCount: Int): Mesh3d {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(84)
        val vertices = mutableListOf<Vec3>()
        val vertexMap = HashMap<Vec3, Int>()
        val faces = mutableListOf<IntArray>()

        fun intern(v: Vec3): Int = vertexMap.getOrPut(v) {
            val idx = vertices.size
            vertices.add(v)
            idx
        }

        repeat(triCount) {
            // skip normal (3 floats)
            bb.float; bb.float; bb.float
            val v0 = intern(Vec3(bb.float, bb.float, bb.float))
            val v1 = intern(Vec3(bb.float, bb.float, bb.float))
            val v2 = intern(Vec3(bb.float, bb.float, bb.float))
            bb.short // attribute byte count
            faces.add(intArrayOf(v0, v1, v2))
        }
        require(faces.isNotEmpty()) { "فایل باینری STL بدون مثلث است." }
        return Mesh3d(name = "BinaryStlMesh", vertices = vertices, faces = faces)
    }

    private fun parseAsciiStl(raw: String): Mesh3d {
        val vertices = mutableListOf<Vec3>()
        val vertexMap = HashMap<Vec3, Int>()
        val faces = mutableListOf<IntArray>()
        val currentTri = mutableListOf<Int>()
        var name = "StlMesh"

        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("solid ", ignoreCase = true)) {
                name = line.substringAfter(" ").trim().ifBlank { name }
            } else if (line.startsWith("vertex ", ignoreCase = true)) {
                val parts = line.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    val v = Vec3(
                        parts[1].toFloatOrNull() ?: 0f,
                        parts[2].toFloatOrNull() ?: 0f,
                        parts[3].toFloatOrNull() ?: 0f
                    )
                    val idx = vertexMap.getOrPut(v) {
                        val next = vertices.size
                        vertices.add(v)
                        next
                    }
                    currentTri.add(idx)
                    if (currentTri.size == 3) {
                        faces.add(currentTri.toIntArray())
                        currentTri.clear()
                    }
                }
            }
        }
        require(faces.isNotEmpty()) { "فایل متنی STL فاقد مثلث معتبر است." }
        return Mesh3d(name = name, vertices = vertices, faces = faces)
    }

    private fun parsePly(raw: String): Mesh3d {
        val lines = raw.replace("\r\n", "\n").lines()
        var vertexCount = 0
        var faceCount = 0
        var headerEnd = -1
        var isAscii = false

        for (i in lines.indices) {
            val line = lines[i].trim()
            when {
                line.startsWith("format ascii", ignoreCase = true) -> isAscii = true
                line.startsWith("element vertex ") -> vertexCount = line.substringAfter("element vertex ").trim().toIntOrNull() ?: 0
                line.startsWith("element face ") -> faceCount = line.substringAfter("element face ").trim().toIntOrNull() ?: 0
                line == "end_header" -> {
                    headerEnd = i
                    break
                }
            }
        }
        require(headerEnd >= 0 && isAscii && vertexCount > 0) {
            "در حال حاضر فقط فایل‌های PLY متنی (ASCII) با هدر استاندارد پشتیبانی می‌شوند."
        }

        val dataLines = lines.drop(headerEnd + 1).map { it.trim() }.filter { it.isNotEmpty() }
        val vertices = mutableListOf<Vec3>()
        for (i in 0 until minOf(vertexCount, dataLines.size)) {
            val parts = dataLines[i].split(Regex("""\s+"""))
            if (parts.size >= 3) {
                vertices.add(
                    Vec3(
                        parts[0].toFloatOrNull() ?: 0f,
                        parts[1].toFloatOrNull() ?: 0f,
                        parts[2].toFloatOrNull() ?: 0f
                    )
                )
            }
        }
        val faces = mutableListOf<IntArray>()
        val faceStart = vertexCount
        for (i in faceStart until minOf(faceStart + faceCount, dataLines.size)) {
            val parts = dataLines[i].split(Regex("""\s+"""))
            val count = parts.firstOrNull()?.toIntOrNull() ?: continue
            if (count >= 3 && parts.size >= 1 + count) {
                val face = parts.subList(1, 1 + count).mapNotNull { it.toIntOrNull() }.toIntArray()
                if (face.size >= 3 && face.all { it in vertices.indices }) {
                    faces.add(face)
                }
            }
        }
        require(vertices.isNotEmpty()) { "فایل PLY فاقد راس معتبر است." }
        return Mesh3d(name = "PlyMesh", vertices = vertices, faces = faces)
    }

    private fun parseOff(raw: String): Mesh3d {
        val lines = raw.replace("\r\n", "\n")
            .lines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
        require(lines.isNotEmpty() && lines[0].startsWith("OFF")) { "فایل OFF معتبر نیست." }

        var cursor = 1
        val headerParts = if (lines[0].length > 3) {
            lines[0].removePrefix("OFF").trim().split(Regex("""\s+"""))
        } else {
            require(lines.size > 1) { "هدر فایل OFF ناقص است." }
            lines[cursor++].split(Regex("""\s+"""))
        }
        val vertexCount = headerParts.getOrNull(0)?.toIntOrNull() ?: 0
        val faceCount = headerParts.getOrNull(1)?.toIntOrNull() ?: 0
        require(vertexCount > 0) { "فایل OFF راس‌های معتبری ندارد." }

        val vertices = mutableListOf<Vec3>()
        repeat(vertexCount) {
            if (cursor >= lines.size) return@repeat
            val parts = lines[cursor++].split(Regex("""\s+"""))
            if (parts.size >= 3) {
                vertices.add(
                    Vec3(
                        parts[0].toFloatOrNull() ?: 0f,
                        parts[1].toFloatOrNull() ?: 0f,
                        parts[2].toFloatOrNull() ?: 0f
                    )
                )
            }
        }
        val faces = mutableListOf<IntArray>()
        repeat(faceCount) {
            if (cursor >= lines.size) return@repeat
            val parts = lines[cursor++].split(Regex("""\s+"""))
            val cnt = parts.firstOrNull()?.toIntOrNull() ?: return@repeat
            if (cnt >= 3 && parts.size >= 1 + cnt) {
                val face = parts.subList(1, 1 + cnt).mapNotNull { it.toIntOrNull() }.toIntArray()
                if (face.size >= 3 && face.all { it in vertices.indices }) {
                    faces.add(face)
                }
            }
        }
        require(vertices.isNotEmpty()) { "فایل OFF فاقد راس‌های معتبر است." }
        return Mesh3d(name = "OffMesh", vertices = vertices, faces = faces)
    }

    private fun toObj(mesh: Mesh3d): String = buildString {
        append("# Exported by Filee Pro\n")
        append("o ").append(mesh.name).append('\n')
        for (v in mesh.vertices) {
            append(String.format(Locale.US, "v %.6f %.6f %.6f\n", v.x, v.y, v.z))
        }
        for (face in mesh.faces) {
            if (face.size >= 3) {
                append('f')
                for (idx in face) {
                    append(' ').append(idx + 1)
                }
                append('\n')
            }
        }
    }

    private fun toAsciiStl(mesh: Mesh3d): String = buildString {
        val safeName = mesh.name.replace(Regex("""\s+"""), "_").ifBlank { "FileeMesh" }
        append("solid ").append(safeName).append('\n')
        for ((v0, v1, v2) in mesh.triangulate()) {
            val ux = v1.x - v0.x
            val uy = v1.y - v0.y
            val uz = v1.z - v0.z
            val vx = v2.x - v0.x
            val vy = v2.y - v0.y
            val vz = v2.z - v0.z
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-8f) {
                nx /= len; ny /= len; nz /= len
            } else {
                nx = 0f; ny = 0f; nz = 1f
            }
            append(String.format(Locale.US, "  facet normal %.6f %.6f %.6f\n", nx, ny, nz))
            append("    outer loop\n")
            append(String.format(Locale.US, "      vertex %.6f %.6f %.6f\n", v0.x, v0.y, v0.z))
            append(String.format(Locale.US, "      vertex %.6f %.6f %.6f\n", v1.x, v1.y, v1.z))
            append(String.format(Locale.US, "      vertex %.6f %.6f %.6f\n", v2.x, v2.y, v2.z))
            append("    endloop\n")
            append("  endfacet\n")
        }
        append("endsolid ").append(safeName).append('\n')
    }

    private fun toAsciiPly(mesh: Mesh3d): String = buildString {
        append("ply\n")
        append("format ascii 1.0\n")
        append("comment Generated by Filee Pro\n")
        append("element vertex ").append(mesh.vertices.size).append('\n')
        append("property float x\n")
        append("property float y\n")
        append("property float z\n")
        append("element face ").append(mesh.faces.size).append('\n')
        append("property list uchar int vertex_indices\n")
        append("end_header\n")
        for (v in mesh.vertices) {
            append(String.format(Locale.US, "%.6f %.6f %.6f\n", v.x, v.y, v.z))
        }
        for (face in mesh.faces) {
            append(face.size)
            for (idx in face) append(' ').append(idx)
            append('\n')
        }
    }

    private fun toOff(mesh: Mesh3d): String = buildString {
        append("OFF\n")
        append(mesh.vertices.size).append(' ').append(mesh.faces.size).append(" 0\n")
        for (v in mesh.vertices) {
            append(String.format(Locale.US, "%.6f %.6f %.6f\n", v.x, v.y, v.z))
        }
        for (face in mesh.faces) {
            append(face.size)
            for (idx in face) append(' ').append(idx)
            append('\n')
        }
    }

    @Suppress("unused")
    fun toBinaryStlBytes(mesh: Mesh3d): ByteArray {
        val tris = mesh.triangulate()
        val bos = ByteArrayOutputStream(84 + tris.size * 50)
        val header = "Filee Pro Binary STL".toByteArray(StandardCharsets.US_ASCII)
        bos.write(header)
        repeat(80 - header.size) { bos.write(0) }
        val countBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(tris.size).array()
        bos.write(countBuf)
        val triBuf = ByteBuffer.allocate(50).order(ByteOrder.LITTLE_ENDIAN)
        for ((v0, v1, v2) in tris) {
            triBuf.clear()
            triBuf.putFloat(0f).putFloat(0f).putFloat(1f)
            triBuf.putFloat(v0.x).putFloat(v0.y).putFloat(v0.z)
            triBuf.putFloat(v1.x).putFloat(v1.y).putFloat(v1.z)
            triBuf.putFloat(v2.x).putFloat(v2.y).putFloat(v2.z)
            triBuf.putShort(0)
            bos.write(triBuf.array())
        }
        return bos.toByteArray()
    }
}

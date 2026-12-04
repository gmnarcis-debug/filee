package com.filee.pro.engine.media

import java.util.Locale

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

object SubtitleConverter {

    private val SRT_RANGE = Regex("""(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})""")
    private val VTT_RANGE = Regex("""((?:\d{1,2}:)?\d{2}:\d{2}\.\d{3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}\.\d{3})""")
    private val LRC_LINE = Regex("""^\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)$""")

    fun parse(formatId: String, rawContent: String): List<SubtitleCue> {
        val text = rawContent.removePrefix("\uFEFF").replace("\r\n", "\n")
        return when (formatId) {
            "SRT" -> parseSrt(text)
            "VTT" -> parseVtt(text)
            "ASS" -> parseAss(text)
            "LRC" -> parseLrc(text)
            "TXT" -> parseTxt(text)
            else -> emptyList()
        }
    }

    fun format(formatId: String, cues: List<SubtitleCue>): String {
        val normalized = cues.filter { it.text.isNotBlank() }
        return when (formatId) {
            "SRT" -> formatSrt(normalized)
            "VTT" -> formatVtt(normalized)
            "ASS" -> formatAss(normalized)
            "LRC" -> formatLrc(normalized)
            "TXT" -> normalized.joinToString("\n") { it.text }
            else -> error("Unsupported subtitle target: $formatId")
        }
    }

    private fun parseSrt(text: String): List<SubtitleCue> {
        val blocks = text.split(Regex("""\n\s*\n"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val timeIdx = lines.indexOfFirst { SRT_RANGE.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val match = SRT_RANGE.find(lines[timeIdx]) ?: continue
            val start = parseTimestampMs(match.groupValues[1])
            val end = parseTimestampMs(match.groupValues[2]).coerceAtLeast(start + 100L)
            val body = lines.drop(timeIdx + 1).joinToString("\n").trim()
            if (body.isNotEmpty()) cues.add(SubtitleCue(start, end, body))
        }
        return cues
    }

    private fun parseVtt(text: String): List<SubtitleCue> {
        val blocks = text.split(Regex("""\n\s*\n"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
            if (lines.isEmpty() || lines.first().startsWith("WEBVTT") || lines.first().startsWith("NOTE")) continue
            val timeIdx = lines.indexOfFirst { VTT_RANGE.containsMatchIn(it) || SRT_RANGE.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val match = VTT_RANGE.find(lines[timeIdx]) ?: SRT_RANGE.find(lines[timeIdx]) ?: continue
            val start = parseTimestampMs(match.groupValues[1])
            val end = parseTimestampMs(match.groupValues[2]).coerceAtLeast(start + 100L)
            val body = lines.drop(timeIdx + 1).joinToString("\n").replace(Regex("""<[^>]+>"""), "").trim()
            if (body.isNotEmpty()) cues.add(SubtitleCue(start, end, body))
        }
        return cues
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        text.lines().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) return@forEach
            val payload = trimmed.substringAfter(":").trimStart()
            val parts = payload.split(",", limit = 10)
            if (parts.size < 10) return@forEach
            val start = parseAssTimeMs(parts[1].trim())
            val end = parseAssTimeMs(parts[2].trim()).coerceAtLeast(start + 100L)
            val rawBody = parts[9]
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace(Regex("""\{[^}]*}"""), "")
                .trim()
            if (rawBody.isNotEmpty()) cues.add(SubtitleCue(start, end, rawBody))
        }
        return cues
    }

    private fun parseLrc(text: String): List<SubtitleCue> {
        val entries = mutableListOf<Pair<Long, String>>()
        text.lines().forEach { raw ->
            val match = LRC_LINE.matchEntire(raw.trim()) ?: return@forEach
            val mins = match.groupValues[1].toLongOrNull() ?: 0L
            val secs = match.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = match.groupValues[3]
            val ms = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val timestamp = (mins * 60_000L) + (secs * 1_000L) + ms
            val body = match.groupValues[4].trim()
            if (body.isNotEmpty()) entries.add(timestamp to body)
        }
        return entries.mapIndexed { idx, (start, body) ->
            val end = if (idx + 1 < entries.size) {
                (entries[idx + 1].first - 50L).coerceAtLeast(start + 500L)
            } else {
                start + 3_000L
            }
            SubtitleCue(start, end, body)
        }
    }

    private fun parseTxt(text: String): List<SubtitleCue> {
        var cursorMs = 0L
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val cue = SubtitleCue(cursorMs, cursorMs + 3_000L, line)
            cursorMs += 3_200L
            cue
        }
    }

    private fun formatSrt(cues: List<SubtitleCue>): String = buildString {
        cues.forEachIndexed { idx, cue ->
            append(idx + 1).append('\n')
            append(formatSrtTime(cue.startMs)).append(" --> ").append(formatSrtTime(cue.endMs)).append('\n')
            append(cue.text).append("\n\n")
        }
    }

    private fun formatVtt(cues: List<SubtitleCue>): String = buildString {
        append("WEBVTT\n\n")
        cues.forEachIndexed { idx, cue ->
            append(idx + 1).append('\n')
            append(formatVttTime(cue.startMs)).append(" --> ").append(formatVttTime(cue.endMs)).append('\n')
            append(cue.text).append("\n\n")
        }
    }

    private fun formatAss(cues: List<SubtitleCue>): String = buildString {
        append(
            """[Script Info]
Title: Filee Subtitle Export
ScriptType: v4.00+
Collisions: Normal

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Vazirmatn,22,&H00FFFFFF,&H0000FFFF,&H00000000,&H64000000,0,0,0,0,100,100,0,0,1,2,1,2,20,20,20,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
        )
        cues.forEach { cue ->
            val line = cue.text.replace("\n", "\\N")
            append("Dialogue: 0,${formatAssTime(cue.startMs)},${formatAssTime(cue.endMs)},Default,,0,0,0,,$line\n")
        }
    }

    private fun formatLrc(cues: List<SubtitleCue>): String = buildString {
        cues.forEach { cue ->
            val singleLine = cue.text.replace("\n", " ")
            append('[').append(formatLrcTime(cue.startMs)).append(']').append(singleLine).append('\n')
        }
    }

    private fun parseTimestampMs(raw: String): Long {
        val normalized = raw.trim().replace(',', '.')
        val parts = normalized.split(':')
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val secParts = parts[2].split('.')
                val s = secParts.getOrNull(0)?.toLongOrNull() ?: 0L
                val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
                ((h * 3600L) + (m * 60L) + s) * 1000L + ms
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val secParts = parts[1].split('.')
                val s = secParts.getOrNull(0)?.toLongOrNull() ?: 0L
                val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
                ((m * 60L) + s) * 1000L + ms
            }
            else -> 0L
        }
    }

    private fun parseAssTimeMs(raw: String): Long {
        val parts = raw.split(':')
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: 0L
        val m = parts[1].toLongOrNull() ?: 0L
        val secParts = parts[2].split('.')
        val s = secParts.getOrNull(0)?.toLongOrNull() ?: 0L
        val cs = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L + (cs * 10L)
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val milli = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, milli)
    }

    private fun formatVttTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val milli = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, milli)
    }

    private fun formatAssTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val cs = (safe % 1_000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
    }

    private fun formatLrcTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val m = safe / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val cs = (safe % 1_000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", m, s, cs)
    }
}

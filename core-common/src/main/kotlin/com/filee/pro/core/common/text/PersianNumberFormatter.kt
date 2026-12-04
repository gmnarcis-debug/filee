package com.filee.pro.core.common.text

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object PersianNumberFormatter {

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private const val PERSIAN_DECIMAL_SEPARATOR = '٫'

    fun toPersianDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '0'..'9' -> sb.append(PERSIAN_DIGITS[ch - '0'])
                in '\u0660'..'\u0669' -> sb.append(PERSIAN_DIGITS[ch - '\u0660'])
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val PERSIAN_THOUSANDS_SEPARATOR = '٬'

    fun formatInteger(value: Long): String {
        val raw = if (value < 0) "-${(-value)}" else value.toString()
        return toPersianDigits(raw)
    }

    fun formatIntegerWithSeparators(value: Long): String {
        val isNegative = value < 0L
        val absStr = if (value == Long.MIN_VALUE) "9223372036854775808" else kotlin.math.abs(value).toString()
        val grouped = buildString {
            var count = 0
            for (i in absStr.length - 1 downTo 0) {
                if (count > 0 && count % 3 == 0) {
                    append(PERSIAN_THOUSANDS_SEPARATOR)
                }
                append(absStr[i])
                count++
            }
        }.reversed()
        val prefix = if (isNegative) "-" else ""
        return toPersianDigits("$prefix$grouped")
    }

    fun formatVersion(versionName: String): String = toPersianDigits(versionName)

    fun formatFileSize(bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("#.#", symbols)
        return when {
            safeBytes < 1024L -> "${toPersianDigits(safeBytes.toString())} بایت"
            safeBytes < 1024L * 1024L -> {
                val kb = df.format(safeBytes / 1024.0).replace('.', PERSIAN_DECIMAL_SEPARATOR)
                "${toPersianDigits(kb)} کیلوبایت"
            }
            safeBytes < 1024L * 1024L * 1024L -> {
                val mb = df.format(safeBytes / (1024.0 * 1024.0)).replace('.', PERSIAN_DECIMAL_SEPARATOR)
                "${toPersianDigits(mb)} مگابایت"
            }
            else -> {
                val gb = DecimalFormat("#.##", symbols)
                    .format(safeBytes / (1024.0 * 1024.0 * 1024.0))
                    .replace('.', PERSIAN_DECIMAL_SEPARATOR)
                "${toPersianDigits(gb)} گیگابایت"
            }
        }
    }
}

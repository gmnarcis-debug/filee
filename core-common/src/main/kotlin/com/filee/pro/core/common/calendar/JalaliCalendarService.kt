package com.filee.pro.core.common.calendar

import com.filee.pro.core.common.text.PersianNumberFormatter
import com.ibm.icu.util.Calendar
import com.ibm.icu.util.TimeZone
import com.ibm.icu.util.ULocale
import java.util.Locale

data class JalaliDateTime(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val hour: Int,  // 0..23
    val minute: Int,
    val second: Int
)

/**
 * سرویس تقویم رسمی جلالی مبتنی بر موتور زمان‌اجرای ICU4J (`fa_IR@calendar=persian`).
 * مرتب‌سازی همواره بر اساس Epoch UTC میلی‌ثانیه (`Long`) انجام می‌شود.
 */
object JalaliCalendarService {

    private val PERSIAN_LOCALE = ULocale("fa_IR@calendar=persian")
    private val MONTH_NAMES_FA = arrayOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    const val TEHRAN_ZONE_ID: String = "Asia/Tehran"

    fun toJalali(
        epochMillis: Long,
        timeZoneId: String = TEHRAN_ZONE_ID
    ): JalaliDateTime {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz, PERSIAN_LOCALE)
        cal.timeInMillis = epochMillis
        return JalaliDateTime(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            second = cal.get(Calendar.SECOND)
        )
    }

    fun toEpochMillis(
        dateTime: JalaliDateTime,
        timeZoneId: String = TEHRAN_ZONE_ID
    ): Long {
        require(dateTime.month in 1..12) { "Jalali month must be in 1..12, got ${dateTime.month}" }
        require(dateTime.hour in 0..23) { "Hour must be in 0..23, got ${dateTime.hour}" }
        require(dateTime.minute in 0..59) { "Minute must be in 0..59, got ${dateTime.minute}" }
        require(dateTime.second in 0..59) { "Second must be in 0..59, got ${dateTime.second}" }

        val tz = TimeZone.getTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz, PERSIAN_LOCALE)
        cal.isLenient = false
        cal.clear()
        cal.set(Calendar.YEAR, dateTime.year)
        cal.set(Calendar.MONTH, dateTime.month - 1)
        cal.set(Calendar.DAY_OF_MONTH, dateTime.day)
        cal.set(Calendar.HOUR_OF_DAY, dateTime.hour)
        cal.set(Calendar.MINUTE, dateTime.minute)
        cal.set(Calendar.SECOND, dateTime.second)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun isLeapYear(jalaliYear: Int): Boolean {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(TEHRAN_ZONE_ID), PERSIAN_LOCALE)
        cal.clear()
        cal.set(Calendar.YEAR, jalaliYear)
        cal.set(Calendar.MONTH, 11) // اسفند
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH) == 30
    }

    fun monthNameFa(month: Int): String {
        require(month in 1..12) { "Jalali month must be in 1..12, got $month" }
        return MONTH_NAMES_FA[month - 1]
    }

    fun formatDateFa(
        epochMillis: Long,
        timeZoneId: String = TEHRAN_ZONE_ID
    ): String {
        val j = toJalali(epochMillis, timeZoneId)
        val raw = String.format(Locale.US, "%04d/%02d/%02d", j.year, j.month, j.day)
        return PersianNumberFormatter.toPersianDigits(raw)
    }

    fun formatDateTime24Fa(
        epochMillis: Long,
        timeZoneId: String = TEHRAN_ZONE_ID
    ): String {
        val j = toJalali(epochMillis, timeZoneId)
        val raw = String.format(
            Locale.US,
            "%d %s %d - %02d:%02d",
            j.day,
            monthNameFa(j.month),
            j.year,
            j.hour,
            j.minute
        )
        return PersianNumberFormatter.toPersianDigits(raw)
    }
}

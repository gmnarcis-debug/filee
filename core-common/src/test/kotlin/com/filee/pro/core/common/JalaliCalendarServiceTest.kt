package com.filee.pro.core.common

import com.filee.pro.core.common.calendar.JalaliCalendarService
import com.filee.pro.core.common.calendar.JalaliDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class JalaliCalendarServiceTest {

    @Test
    fun `detects Iranian Jalali leap years accurately for 1399, 1403, and non-leap 1404`() {
        assertTrue(JalaliCalendarService.isLeapYear(1399))
        assertTrue(JalaliCalendarService.isLeapYear(1403))
        assertFalse(JalaliCalendarService.isLeapYear(1404))
    }

    @Test
    fun `converts leap boundary 1403-12-30 and Nowruz 1404-01-01 accurately in Asia Tehran`() {
        val esfand30 = Instant.parse("2025-03-20T09:00:00Z").toEpochMilli()
        val jEsfand30 = JalaliCalendarService.toJalali(esfand30, JalaliCalendarService.TEHRAN_ZONE_ID)
        assertEquals(1403, jEsfand30.year)
        assertEquals(12, jEsfand30.month)
        assertEquals(30, jEsfand30.day)

        val nowruz1404 = Instant.parse("2025-03-21T09:00:00Z").toEpochMilli()
        val jNowruz1404 = JalaliCalendarService.toJalali(nowruz1404, JalaliCalendarService.TEHRAN_ZONE_ID)
        assertEquals(1404, jNowruz1404.year)
        assertEquals(1, jNowruz1404.month)
        assertEquals(1, jNowruz1404.day)
    }

    @Test
    fun `round-trip Jalali to epoch and back preserves exact date and 24h time`() {
        val sample = JalaliDateTime(year = 1404, month = 8, day = 15, hour = 21, minute = 45, second = 12)
        val epoch = JalaliCalendarService.toEpochMillis(sample, JalaliCalendarService.TEHRAN_ZONE_ID)
        val roundTripped = JalaliCalendarService.toJalali(epoch, JalaliCalendarService.TEHRAN_ZONE_ID)
        assertEquals(sample, roundTripped)
    }

    @Test
    fun `invalid Esfand 30 in non-leap year 1404 throws cleanly`() {
        val invalidNonLeap = JalaliDateTime(year = 1404, month = 12, day = 30, hour = 10, minute = 0, second = 0)
        assertThrows(IllegalArgumentException::class.java) {
            JalaliCalendarService.toEpochMillis(invalidNonLeap, JalaliCalendarService.TEHRAN_ZONE_ID)
        }
    }

    @Test
    fun `formats date and 24-hour time using Persian digits`() {
        val epoch = JalaliCalendarService.toEpochMillis(
            JalaliDateTime(year = 1404, month = 1, day = 2, hour = 18, minute = 5, second = 0)
        )
        assertEquals("۱۴۰۴/۰۱/۰۲", JalaliCalendarService.formatDateFa(epoch))
        assertEquals("۲ فروردین ۱۴۰۴ - ۱۸:۰۵", JalaliCalendarService.formatDateTime24Fa(epoch))
    }
}

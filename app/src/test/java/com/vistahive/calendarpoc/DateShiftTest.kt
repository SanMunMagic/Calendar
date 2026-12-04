package com.vistahive.calendarpoc

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class DateShiftTest {
    private fun instant(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        zoneId: String = "UTC"
    ): Long {
        return Calendar.getInstance(TimeZone.getTimeZone(zoneId), Locale.US).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis
    }

    @Test
    fun timedEventMovesToSameLocalTimeOnNextDay() {
        val start = instant(2026, 12, 10, 10, 30, "Asia/Kolkata")
        val end = instant(2026, 12, 10, 11, 15, "Asia/Kolkata")

        val result = DateShift.nextDay(start, end, false, "Asia/Kolkata", "Asia/Kolkata")

        assertEquals(instant(2026, 12, 11, 10, 30, "Asia/Kolkata"), result.startMillis)
        assertEquals(instant(2026, 12, 11, 11, 15, "Asia/Kolkata"), result.endMillis)
    }

    @Test
    fun allDayEventMovesByOneUtcDate() {
        val start = instant(2026, 12, 10, zoneId = "UTC")
        val end = instant(2026, 12, 11, zoneId = "UTC")

        val result = DateShift.nextDay(start, end, true, "UTC", "UTC")

        assertEquals(instant(2026, 12, 11, zoneId = "UTC"), result.startMillis)
        assertEquals(instant(2026, 12, 12, zoneId = "UTC"), result.endMillis)
    }

    @Test
    fun timedEventPreservesWallClockAcrossDaylightSavingTransition() {
        val start = instant(2024, 3, 9, 10, 0, "America/New_York")
        val end = instant(2024, 3, 9, 11, 0, "America/New_York")

        val result = DateShift.nextDay(start, end, false, "America/New_York", "America/New_York")

        assertEquals(instant(2024, 3, 10, 10, 0, "America/New_York"), result.startMillis)
        assertEquals(instant(2024, 3, 10, 11, 0, "America/New_York"), result.endMillis)
    }
}

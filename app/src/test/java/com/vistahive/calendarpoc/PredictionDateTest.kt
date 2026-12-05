package com.vistahive.calendarpoc

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class PredictionDateTest {
    private fun predict(year: Int, month: Int, day: Int, months: Int = 2, days: Int = 7): LocalDate =
        PredictionDate.calculate(LocalDate.of(year, month, day), months, days)

    // Examples from the requirements table.

    @Test
    fun june14BecomesApril7() = assertEquals(LocalDate.of(2027, 4, 7), predict(2027, 6, 14))

    @Test
    fun june21BecomesApril14() = assertEquals(LocalDate.of(2027, 4, 14), predict(2027, 6, 21))

    @Test
    fun april29LeapYearBecomesFebruary22() = assertEquals(LocalDate.of(2028, 2, 22), predict(2028, 4, 29))

    @Test
    fun april29NonLeapYearClampsToFebruary28ThenFebruary21() =
        assertEquals(LocalDate.of(2027, 2, 21), predict(2027, 4, 29))

    @Test
    fun april30ClampsInLeapAndNonLeapYears() {
        assertEquals(LocalDate.of(2027, 2, 21), predict(2027, 4, 30))
        assertEquals(LocalDate.of(2028, 2, 22), predict(2028, 4, 30))
    }

    @Test
    fun may31BecomesMarch24() = assertEquals(LocalDate.of(2027, 3, 24), predict(2027, 5, 31))

    @Test
    fun day31ClampsToShortMonth() {
        // 31 Aug - 2 months = 30 Jun (clamped), - 7 days = 23 Jun.
        assertEquals(LocalDate.of(2027, 6, 23), predict(2027, 8, 31))
        // 31 Dec - 2 months = 31 Oct, - 7 days = 24 Oct.
        assertEquals(LocalDate.of(2026, 10, 24), predict(2026, 12, 31))
    }

    @Test
    fun march29And30NeedNoClamping() {
        // 30 Mar - 2 months = 30 Jan (exists), - 7 days = 23 Jan.
        assertEquals(LocalDate.of(2027, 1, 23), predict(2027, 3, 30))
        assertEquals(LocalDate.of(2027, 1, 22), predict(2027, 3, 29))
    }

    // Year changes.

    @Test
    fun decemberToOctoberSameYear() = assertEquals(LocalDate.of(2026, 9, 26), predict(2026, 12, 3))

    @Test
    fun januaryGoesBackIntoPreviousYear() {
        // 5 Jan 2027 - 2 months = 5 Nov 2026, - 7 days = 29 Oct 2026.
        assertEquals(LocalDate.of(2026, 10, 29), predict(2027, 1, 5))
    }

    @Test
    fun februaryGoesBackIntoPreviousYear() {
        // 8 Feb 2027 - 2 months = 8 Dec 2026, - 7 days = 1 Dec 2026.
        assertEquals(LocalDate.of(2026, 12, 1), predict(2027, 2, 8))
        // 3 Feb 2027 - 2 months = 3 Dec 2026, - 7 days = 26 Nov 2026.
        assertEquals(LocalDate.of(2026, 11, 26), predict(2027, 2, 3))
    }

    @Test
    fun customOffsetsAreUsed() {
        assertEquals(LocalDate.of(2027, 6, 14), predict(2027, 6, 14, months = 0, days = 0))
        assertEquals(LocalDate.of(2027, 5, 14), predict(2027, 6, 14, months = 1, days = 0))
        assertEquals(LocalDate.of(2027, 6, 4), predict(2027, 6, 14, months = 0, days = 10))
        assertEquals(LocalDate.of(2026, 6, 13), predict(2027, 6, 14, months = 12, days = 1))
    }

    // Reading the source date.

    @Test
    fun allDayEventIsReadAsUtcDate() {
        val utcMidnight = LocalDate.of(2027, 6, 14).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        // Even in a zone west of UTC, the all-day date must not slip to the previous day.
        val date = PredictionDate.sourceDate(utcMidnight, allDay = true, zone = ZoneId.of("America/New_York"))
        assertEquals(LocalDate.of(2027, 6, 14), date)
    }

    @Test
    fun timedEventIsReadInPhoneTimeZone() {
        val zone = ZoneId.of("Asia/Kolkata")
        // 00:30 on 14 June in India is still 13 June in UTC.
        val millis = ZonedDateTime.of(2027, 6, 14, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2027, 6, 14), PredictionDate.sourceDate(millis, allDay = false, zone = zone))
    }

    // Prediction time window.

    @Test
    fun windowIsEightThirtyToNinePmLocalTime() {
        val zone = ZoneId.of("Asia/Kolkata")
        val window = PredictionDate.window(LocalDate.of(2027, 4, 7), LocalTime.of(20, 30), LocalTime.of(21, 0), zone)
        assertEquals(ZonedDateTime.of(2027, 4, 7, 20, 30, 0, 0, zone).toInstant().toEpochMilli(), window.startMillis)
        assertEquals(ZonedDateTime.of(2027, 4, 7, 21, 0, 0, 0, zone).toInstant().toEpochMilli(), window.endMillis)
        assertEquals(30 * 60 * 1000L, window.endMillis - window.startMillis)
    }

    @Test
    fun windowKeepsLocalTimeOnDaylightSavingDay() {
        val zone = ZoneId.of("Europe/London")
        val window = PredictionDate.window(LocalDate.of(2027, 3, 28), LocalTime.of(20, 30), LocalTime.of(21, 0), zone)
        assertEquals(ZonedDateTime.of(2027, 3, 28, 20, 30, 0, 0, zone).toInstant().toEpochMilli(), window.startMillis)
    }
}

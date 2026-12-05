package com.vistahive.calendarpoc

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** The prediction date formula. Independent of the decoder and of the calendar. */
object PredictionDate {
    data class TimeWindow(val startMillis: Long, val endMillis: Long)

    /**
     * Source date minus [monthOffset] calendar months, then minus [dayOffset] days.
     * minusMonths keeps the day of month and clamps to the month's last day when it
     * does not exist (31 Mar - 1 month = 28/29 Feb); year changes are handled.
     */
    fun calculate(sourceDate: LocalDate, monthOffset: Int, dayOffset: Int): LocalDate =
        sourceDate.minusMonths(monthOffset.toLong()).minusDays(dayOffset.toLong())

    /**
     * The calendar date shown for an event. Calendar Provider stores all-day events at
     * UTC midnight; timed events are read in the phone's time zone, as Samsung Calendar shows them.
     */
    fun sourceDate(startMillis: Long, allDay: Boolean, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(startMillis)
            .atZone(if (allDay) ZoneOffset.UTC else zone)
            .toLocalDate()

    fun window(date: LocalDate, start: LocalTime, end: LocalTime, zone: ZoneId): TimeWindow =
        TimeWindow(
            startMillis = date.atTime(start).atZone(zone).toInstant().toEpochMilli(),
            endMillis = date.atTime(end).atZone(zone).toInstant().toEpochMilli()
        )
}

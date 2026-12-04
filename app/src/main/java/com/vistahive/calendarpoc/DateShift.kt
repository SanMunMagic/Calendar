package com.vistahive.calendarpoc

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Moves a calendar event to the next calendar day.
 *
 * All-day events in Calendar Provider use UTC date boundaries, so both boundaries
 * are advanced by exactly 24 hours. Timed events are advanced in their own time
 * zones, preserving the local wall-clock time across daylight-saving changes.
 */
object DateShift {
    data class EventRange(val startMillis: Long, val endMillis: Long)

    fun nextDay(
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean,
        startTimeZone: String?,
        endTimeZone: String?
    ): EventRange {
        require(endMillis > startMillis) { "Event end must be after event start." }

        if (allDay) {
            val oneDayMillis = 24L * 60L * 60L * 1000L
            return EventRange(
                startMillis = startMillis + oneDayMillis,
                endMillis = endMillis + oneDayMillis
            )
        }

        return EventRange(
            startMillis = addOneLocalDay(startMillis, startTimeZone),
            endMillis = addOneLocalDay(endMillis, endTimeZone ?: startTimeZone)
        )
    }

    private fun addOneLocalDay(timestamp: Long, timeZoneId: String?): Long {
        val zone = TimeZone.getTimeZone(timeZoneId?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id)
        return Calendar.getInstance(zone, Locale.US).apply {
            timeInMillis = timestamp
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
    }
}

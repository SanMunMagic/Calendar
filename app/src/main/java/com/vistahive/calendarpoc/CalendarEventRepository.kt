package com.vistahive.calendarpoc

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import java.time.Duration
import java.util.TimeZone

/** Read/write adapter for Android's shared Calendar Provider. */
class CalendarEventRepository(private val context: Context) {
    data class CalendarEvent(
        val id: Long,
        val calendarId: Long,
        val title: String,
        val description: String?,
        val startMillis: Long,
        val endMillis: Long,
        val startTimeZone: String?,
        val endTimeZone: String?,
        val allDay: Boolean,
        val recurring: Boolean,
        val deleted: Boolean
    )

    fun getAllEventIds(): List<Long> {
        val ids = mutableListOf<Long>()
        context.contentResolver.query(
            Events.CONTENT_URI,
            arrayOf(Events._ID),
            null,
            null,
            "${Events._ID} ASC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(Events._ID)
            while (cursor.moveToNext()) ids += cursor.getLong(idColumn)
        }
        return ids
    }

    fun getAllEvents(): List<CalendarEvent> {
        val projection = arrayOf(
            Events._ID,
            Events.CALENDAR_ID,
            Events.TITLE,
            Events.DESCRIPTION,
            Events.DTSTART,
            Events.DTEND,
            Events.DURATION,
            Events.EVENT_TIMEZONE,
            Events.EVENT_END_TIMEZONE,
            Events.ALL_DAY,
            Events.RRULE,
            Events.RDATE,
            Events.DELETED
        )

        val events = mutableListOf<CalendarEvent>()
        context.contentResolver.query(
            Events.CONTENT_URI,
            projection,
            null,
            null,
            "${Events._ID} DESC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(Events._ID)
            val calendarId = cursor.getColumnIndexOrThrow(Events.CALENDAR_ID)
            val title = cursor.getColumnIndexOrThrow(Events.TITLE)
            val description = cursor.getColumnIndexOrThrow(Events.DESCRIPTION)
            val start = cursor.getColumnIndexOrThrow(Events.DTSTART)
            val end = cursor.getColumnIndexOrThrow(Events.DTEND)
            val duration = cursor.getColumnIndexOrThrow(Events.DURATION)
            val startZone = cursor.getColumnIndexOrThrow(Events.EVENT_TIMEZONE)
            val endZone = cursor.getColumnIndexOrThrow(Events.EVENT_END_TIMEZONE)
            val allDay = cursor.getColumnIndexOrThrow(Events.ALL_DAY)
            val rrule = cursor.getColumnIndexOrThrow(Events.RRULE)
            val rdate = cursor.getColumnIndexOrThrow(Events.RDATE)
            val deleted = cursor.getColumnIndexOrThrow(Events.DELETED)

            while (cursor.moveToNext()) {
                val hasStart = !cursor.isNull(start)
                if (!hasStart || cursor.isNull(calendarId)) continue
                val startMillis = cursor.getLong(start)
                val endMillis = if (!cursor.isNull(end)) {
                    cursor.getLong(end)
                } else {
                    val durationText = if (cursor.isNull(duration)) null else cursor.getString(duration)
                    val durationMillis = runCatching {
                        durationText?.let { Duration.parse(it).toMillis() }
                    }.getOrNull()
                    if (durationMillis == null || durationMillis <= 0L) continue
                    startMillis + durationMillis
                }
                if (endMillis <= startMillis) continue

                events += CalendarEvent(
                    id = cursor.getLong(id),
                    calendarId = cursor.getLong(calendarId),
                    title = if (cursor.isNull(title)) "" else cursor.getString(title).orEmpty(),
                    description = if (cursor.isNull(description)) null else cursor.getString(description),
                    startMillis = startMillis,
                    endMillis = endMillis,
                    startTimeZone = if (cursor.isNull(startZone)) null else cursor.getString(startZone),
                    endTimeZone = if (cursor.isNull(endZone)) null else cursor.getString(endZone),
                    allDay = !cursor.isNull(allDay) && cursor.getInt(allDay) == 1,
                    recurring = (!cursor.isNull(rrule) && !cursor.getString(rrule).isNullOrBlank()) ||
                        (!cursor.isNull(rdate) && !cursor.getString(rdate).isNullOrBlank()),
                    deleted = !cursor.isNull(deleted) && cursor.getInt(deleted) == 1
                )
            }
        }
        return events
    }

    fun createNextDayCopy(source: CalendarEvent): Long {
        val shifted = DateShift.nextDay(
            startMillis = source.startMillis,
            endMillis = source.endMillis,
            allDay = source.allDay,
            startTimeZone = source.startTimeZone,
            endTimeZone = source.endTimeZone
        )

        val fallbackZone = TimeZone.getDefault().id
        val startZone = if (source.allDay) {
            "UTC"
        } else {
            source.startTimeZone?.takeIf { it.isNotBlank() } ?: fallbackZone
        }
        val endZone = if (source.allDay) {
            "UTC"
        } else {
            source.endTimeZone?.takeIf { it.isNotBlank() } ?: startZone
        }
        val outputTitle = OUTPUT_TITLE_PREFIX + source.title.take(180)
        val outputDescription = buildString {
            append("Calendar Monitor POC: automatically created one calendar day after the source entry.\n")
            append("Source event ID: ").append(source.id)
            if (!source.description.isNullOrBlank()) {
                append("\n\nOriginal description:\n").append(source.description)
            }
        }

        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, source.calendarId)
            put(Events.TITLE, outputTitle)
            put(Events.DESCRIPTION, outputDescription)
            put(Events.DTSTART, shifted.startMillis)
            put(Events.DTEND, shifted.endMillis)
            put(Events.EVENT_TIMEZONE, startZone)
            put(Events.EVENT_END_TIMEZONE, endZone)
            put(Events.ALL_DAY, if (source.allDay) 1 else 0)
            put(Events.EVENT_STATUS, Events.STATUS_CONFIRMED)
        }

        val insertedUri = context.contentResolver.insert(Events.CONTENT_URI, values)
            ?: throw IllegalStateException("Calendar Provider did not return an inserted event URI.")
        return insertedUri.lastPathSegment?.toLongOrNull()
            ?: throw IllegalStateException("Could not read the ID of the newly created calendar event.")
    }

    companion object {
        const val OUTPUT_TITLE_PREFIX = "POC NEXT DAY: "
    }
}

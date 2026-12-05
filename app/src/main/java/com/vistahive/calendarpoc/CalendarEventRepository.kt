package com.vistahive.calendarpoc

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.provider.CalendarContract.Events
import android.util.Log

/** Read/write adapter for Android's shared Calendar Provider. */
class CalendarEventRepository(private val context: Context) {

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
            Events.ALL_DAY,
            Events.RRULE,
            Events.RDATE,
            Events.ORIGINAL_ID,
            Events.DELETED,
            Events.CUSTOM_APP_PACKAGE
        )

        val events = mutableListOf<CalendarEvent>()
        context.contentResolver.query(
            Events.CONTENT_URI,
            projection,
            null,
            null,
            "${Events._ID} ASC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(Events._ID)
            val calendarId = cursor.getColumnIndexOrThrow(Events.CALENDAR_ID)
            val title = cursor.getColumnIndexOrThrow(Events.TITLE)
            val description = cursor.getColumnIndexOrThrow(Events.DESCRIPTION)
            val start = cursor.getColumnIndexOrThrow(Events.DTSTART)
            val allDay = cursor.getColumnIndexOrThrow(Events.ALL_DAY)
            val rrule = cursor.getColumnIndexOrThrow(Events.RRULE)
            val rdate = cursor.getColumnIndexOrThrow(Events.RDATE)
            val originalId = cursor.getColumnIndexOrThrow(Events.ORIGINAL_ID)
            val deleted = cursor.getColumnIndexOrThrow(Events.DELETED)
            val customApp = cursor.getColumnIndexOrThrow(Events.CUSTOM_APP_PACKAGE)

            while (cursor.moveToNext()) {
                if (cursor.isNull(start) || cursor.isNull(calendarId)) continue
                events += CalendarEvent(
                    id = cursor.getLong(id),
                    calendarId = cursor.getLong(calendarId),
                    title = cursor.stringOrNull(title).orEmpty(),
                    description = cursor.stringOrNull(description),
                    startMillis = cursor.getLong(start),
                    allDay = !cursor.isNull(allDay) && cursor.getInt(allDay) == 1,
                    recurring = !cursor.stringOrNull(rrule).isNullOrBlank() ||
                        !cursor.stringOrNull(rdate).isNullOrBlank() ||
                        !cursor.stringOrNull(originalId).isNullOrBlank(),
                    deleted = !cursor.isNull(deleted) && cursor.getInt(deleted) == 1,
                    customAppPackage = cursor.stringOrNull(customApp)
                )
            }
        }
        return events
    }

    /**
     * Inserts the prediction into the source event's calendar. The event is marked with
     * this app's package in CUSTOM_APP_PACKAGE, a column calendar apps do not display.
     */
    fun insertPrediction(request: PredictionRequest): Long {
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, request.calendarId)
            put(Events.TITLE, request.title)
            put(Events.DESCRIPTION, request.notes)
            put(Events.DTSTART, request.startMillis)
            put(Events.DTEND, request.endMillis)
            put(Events.EVENT_TIMEZONE, request.timeZoneId)
            put(Events.EVENT_END_TIMEZONE, request.timeZoneId)
            put(Events.ALL_DAY, 0)
            put(Events.STATUS, Events.STATUS_CONFIRMED)
            put(Events.CUSTOM_APP_PACKAGE, context.packageName)
        }

        val insertedUri = try {
            context.contentResolver.insert(Events.CONTENT_URI, values)
        } catch (error: IllegalArgumentException) {
            // A provider that rejects the marker column: insert without it. The tracker
            // database still prevents the prediction from being processed as input.
            Log.w(TAG, "Provider rejected CUSTOM_APP_PACKAGE; inserting without marker", error)
            values.remove(Events.CUSTOM_APP_PACKAGE)
            context.contentResolver.insert(Events.CONTENT_URI, values)
        } ?: throw IllegalStateException("Calendar Provider did not return an inserted event URI.")

        return insertedUri.lastPathSegment?.toLongOrNull()
            ?: throw IllegalStateException("Could not read the ID of the newly created calendar event.")
    }

    private fun Cursor.stringOrNull(column: Int): String? =
        if (isNull(column)) null else getString(column)

    private companion object {
        const val TAG = "CalendarEventRepository"
    }
}

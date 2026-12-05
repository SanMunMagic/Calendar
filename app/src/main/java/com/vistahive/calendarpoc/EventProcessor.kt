package com.vistahive.calendarpoc

import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

/** A row read from Calendar Provider (only the fields the trick needs). */
data class CalendarEvent(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val description: String?,
    val startMillis: Long,
    val allDay: Boolean,
    /** Recurring series, or a changed occurrence of one. Never processed. */
    val recurring: Boolean,
    val deleted: Boolean,
    /** Set to this app's package on every prediction the app creates. */
    val customAppPackage: String?
)

data class PredictionRequest(
    val sourceEventId: Long,
    val calendarId: Long,
    val card: Card,
    val date: LocalDate,
    val title: String,
    val notes: String,
    val startMillis: Long,
    val endMillis: Long,
    val timeZoneId: String
)

/** Remembers which event IDs were already handled (baseline, sources, own predictions). */
interface EventTracker {
    fun isTracked(eventId: Long): Boolean
    fun markTracked(eventId: Long)
}

/** Inserts the prediction into the calendar and returns its new event ID. */
fun interface PredictionWriter {
    fun insert(request: PredictionRequest): Long
}

/**
 * Decides what to do with each calendar event. Pure Kotlin so the duplicate and
 * self-processing safeguards can be unit tested without a phone.
 */
class EventProcessor(
    private val tracker: EventTracker,
    private val writer: PredictionWriter,
    private val appPackage: String,
    private val zone: ZoneId,
    private val log: (String) -> Unit
) {
    /** Returns the number of predictions created. */
    fun process(events: List<CalendarEvent>, settings: TrickSettings): Int =
        events.sortedBy { it.id }.count { handle(it, settings) }

    private fun handle(event: CalendarEvent, settings: TrickSettings): Boolean {
        if (tracker.isTracked(event.id)) return false

        if (event.deleted || event.customAppPackage == appPackage) {
            tracker.markTracked(event.id)
            return false
        }

        if (event.recurring) {
            tracker.markTracked(event.id)
            log("Event ${event.id}: skipped (recurring event).")
            return false
        }

        // Nothing typed yet: leave it untracked, the provider may report the saved text later.
        val source = CardDecoder.codeSource(event.title, event.description) ?: return false
        val quoted = "\"${source.text.trim().replace(Regex("\\s+"), " ").take(MAX_QUOTE)}\""

        val decoded = when (val result = CardDecoder.decode(source.text, settings)) {
            is CardDecoder.Result.Invalid -> {
                tracker.markTracked(event.id)
                log("Event ${event.id}: no prediction. ${source.field} $quoted: ${result.reason}.")
                return false
            }
            is CardDecoder.Result.Decoded -> result
        }

        val request = try {
            val sourceDate = PredictionDate.sourceDate(event.startMillis, event.allDay, zone)
            val date = PredictionDate.calculate(sourceDate, settings.monthOffset, settings.dayOffset)
            val window = PredictionDate.window(date, settings.eventStart, settings.eventEnd, zone)
            PredictionRequest(
                sourceEventId = event.id,
                calendarId = event.calendarId,
                card = decoded.card,
                date = date,
                title = settings.predictionTitle,
                notes = settings.formatMessage(decoded.card),
                startMillis = window.startMillis,
                endMillis = window.endMillis,
                timeZoneId = zone.id
            )
        } catch (error: DateTimeException) {
            tracker.markTracked(event.id)
            log("Event ${event.id}: decoded ${decoded.card.displayName} but the date is invalid: ${error.message}.")
            return false
        }

        return try {
            val newId = writer.insert(request)
            tracker.markTracked(newId)
            tracker.markTracked(event.id)
            log(
                "Event ${event.id}: ${source.field} $quoted → ${decoded.suitLetter}/${decoded.rankLetter} = " +
                    "${decoded.card.displayName}. Prediction created on ${request.date} (event $newId)."
            )
            true
        } catch (error: Exception) {
            // Not marked: Scan Now can retry it.
            log(
                "Event ${event.id}: decoded ${decoded.card.displayName} but could not create the prediction: " +
                    "${error.message ?: error.javaClass.simpleName}. Use Scan Now to retry."
            )
            false
        }
    }

    private companion object {
        const val MAX_QUOTE = 80
    }
}

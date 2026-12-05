package com.vistahive.calendarpoc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class EventProcessorTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val settings = TrickSettings()

    private class FakeTracker : EventTracker {
        val ids = mutableSetOf<Long>()
        override fun isTracked(eventId: Long) = eventId in ids
        override fun markTracked(eventId: Long) {
            ids += eventId
        }
    }

    /** Behaves like the calendar: each insert adds a new event the next scan will see. */
    private inner class FakeCalendar(private val failInserts: Int = 0) : PredictionWriter {
        val events = mutableListOf<CalendarEvent>()
        val predictions = mutableListOf<PredictionRequest>()
        private var failuresLeft = failInserts
        private var nextId = 1000L

        override fun insert(request: PredictionRequest): Long {
            if (failuresLeft > 0) {
                failuresLeft--
                throw IllegalStateException("provider refused")
            }
            val id = nextId++
            predictions += request
            events += CalendarEvent(
                id = id,
                calendarId = request.calendarId,
                title = request.title,
                description = request.notes,
                startMillis = request.startMillis,
                allDay = false,
                recurring = false,
                deleted = false,
                customAppPackage = APP
            )
            return id
        }
    }

    private val log = mutableListOf<String>()
    private val tracker = FakeTracker()

    private fun processor(calendar: FakeCalendar) = EventProcessor(tracker, calendar, APP, zone) { log += it }

    private fun timedEvent(
        id: Long,
        title: String = "",
        notes: String? = null,
        date: LocalDate = LocalDate.of(2027, 6, 14),
        recurring: Boolean = false,
        deleted: Boolean = false,
        customAppPackage: String? = null
    ) = CalendarEvent(
        id = id,
        calendarId = 3,
        title = title,
        description = notes,
        startMillis = ZonedDateTime.of(date.atTime(10, 30), zone).toInstant().toEpochMilli(),
        allDay = false,
        recurring = recurring,
        deleted = deleted,
        customAppPackage = customAppPackage
    )

    @Test
    fun createsOnePredictionWithExpectedContents() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, title = "Shopping", notes = "cup hat lorem ipsum")

        assertEquals(1, processor(calendar).process(calendar.events.toList(), settings))

        val p = calendar.predictions.single()
        assertEquals(1L, p.sourceEventId)
        assertEquals(3L, p.calendarId)
        assertEquals(Card(Rank.KING, Suit.SPADES), p.card)
        assertEquals(LocalDate.of(2027, 4, 7), p.date)
        assertEquals("", p.title)
        assertEquals("Today is your special day, and I think you will choose the King of Spades.", p.notes)
        assertEquals(ZonedDateTime.of(2027, 4, 7, 20, 30, 0, 0, zone).toInstant().toEpochMilli(), p.startMillis)
        assertEquals(ZonedDateTime.of(2027, 4, 7, 21, 0, 0, 0, zone).toInstant().toEpochMilli(), p.endMillis)
        assertEquals(zone.id, p.timeZoneId)
    }

    @Test
    fun allDaySourceStillGetsEveningPrediction() {
        val calendar = FakeCalendar()
        val allDayMillis = LocalDate.of(2027, 6, 14).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        calendar.events += timedEvent(1, title = "dog cat").copy(allDay = true, startMillis = allDayMillis)

        processor(calendar).process(calendar.events.toList(), settings)

        val p = calendar.predictions.single()
        assertEquals(LocalDate.of(2027, 4, 7), p.date)
        assertEquals(ZonedDateTime.of(2027, 4, 7, 20, 30, 0, 0, zone).toInstant().toEpochMilli(), p.startMillis)
    }

    @Test
    fun repeatedScansNeverDuplicate() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, notes = "dog hat")
        val processor = processor(calendar)

        repeat(5) { processor.process(calendar.events.toList(), settings) }

        assertEquals(1, calendar.predictions.size)
    }

    @Test
    fun ownPredictionIsNeverProcessedAsInput() {
        val calendar = FakeCalendar()
        // The default message would not decode anyway, so use a title that would decode.
        val decodingSettings = settings.copy(predictionTitle = "apple hat")
        calendar.events += timedEvent(1, notes = "dog hat")
        val processor = processor(calendar)

        processor.process(calendar.events.toList(), decodingSettings)
        processor.process(calendar.events.toList(), decodingSettings)

        assertEquals(1, calendar.predictions.size)
    }

    @Test
    fun markedEventIsSkippedEvenIfTrackerForgotIt() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(7, title = "apple hat", customAppPackage = APP)

        processor(calendar).process(calendar.events.toList(), settings)

        assertTrue(calendar.predictions.isEmpty())
        assertTrue(tracker.isTracked(7))
    }

    @Test
    fun eventsMarkedByOtherAppsAreStillProcessed() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(7, title = "apple hat", customAppPackage = "com.other.app")

        processor(calendar).process(calendar.events.toList(), settings)

        assertEquals(1, calendar.predictions.size)
    }

    @Test
    fun baselineEventsAreIgnored() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, notes = "dog hat")
        tracker.markTracked(1)

        processor(calendar).process(calendar.events.toList(), settings)

        assertTrue(calendar.predictions.isEmpty())
    }

    @Test
    fun invalidCodeCreatesNothingAndIsNotRetried() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, notes = "zebra hat")
        val processor = processor(calendar)

        processor.process(calendar.events.toList(), settings)
        processor.process(calendar.events.toList(), settings)

        assertTrue(calendar.predictions.isEmpty())
        assertTrue(tracker.isTracked(1))
        assertEquals(1, log.count { it.contains("no prediction") })
    }

    @Test
    fun failedInsertIsRetriedExactlyOnce() {
        val calendar = FakeCalendar(failInserts = 1)
        calendar.events += timedEvent(1, notes = "dog hat")
        val processor = processor(calendar)

        assertEquals(0, processor.process(calendar.events.toList(), settings))
        assertFalse(tracker.isTracked(1))

        assertEquals(1, processor.process(calendar.events.toList(), settings))
        assertEquals(0, processor.process(calendar.events.toList(), settings))
        assertEquals(1, calendar.predictions.size)
    }

    @Test
    fun emptyEventWaitsForItsText() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1)
        val processor = processor(calendar)

        processor.process(calendar.events.toList(), settings)
        assertFalse(tracker.isTracked(1))

        // The provider later reports the saved text.
        calendar.events[0] = calendar.events[0].copy(description = "dog hat")
        processor.process(calendar.events.toList(), settings)
        assertEquals(1, calendar.predictions.size)
    }

    @Test
    fun recurringAndDeletedEventsAreSkipped() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, notes = "dog hat", recurring = true)
        calendar.events += timedEvent(2, notes = "dog hat", deleted = true)

        processor(calendar).process(calendar.events.toList(), settings)

        assertTrue(calendar.predictions.isEmpty())
        assertTrue(tracker.isTracked(1) && tracker.isTracked(2))
    }

    @Test
    fun severalNewEventsEachGetOnePrediction() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(2, notes = "ball cat")
        calendar.events += timedEvent(1, notes = "dog hat")

        assertEquals(2, processor(calendar).process(calendar.events.toList(), settings))
        assertEquals(listOf(1L, 2L), calendar.predictions.map { it.sourceEventId })
    }

    @Test
    fun settingsChangesApplyToNextEvent() {
        val calendar = FakeCalendar()
        calendar.events += timedEvent(1, notes = "dog hat")
        processor(calendar).process(calendar.events.toList(), settings.copy(monthOffset = 0, dayOffset = 1))

        assertEquals(LocalDate.of(2027, 6, 13), calendar.predictions.single().date)
    }

    private companion object {
        const val APP = "com.vistahive.calendarpoc"
    }
}

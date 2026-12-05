package com.vistahive.calendarpoc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class TrickSettingsTest {
    private val defaults = TrickSettings()

    @Test
    fun defaultsMatchRequirements() {
        assertTrue(defaults.validate().isEmpty())
        assertEquals(2, defaults.monthOffset)
        assertEquals(7, defaults.dayOffset)
        assertEquals(mapOf(Suit.HEARTS to 'A', Suit.DIAMONDS to 'B', Suit.SPADES to 'C', Suit.CLUBS to 'D'), defaults.suitCodes)
        assertEquals("CBMUNDRAXYFGH", Rank.entries.joinToString("") { defaults.rankCodes.getValue(it).toString() })
        assertEquals("", defaults.predictionTitle)
        assertEquals(LocalTime.of(20, 30), defaults.eventStart)
        assertEquals(LocalTime.of(21, 0), defaults.eventEnd)
    }

    @Test
    fun duplicateSuitCodeIsRejected() {
        val errors = defaults.copy(suitCodes = defaults.suitCodes + (Suit.CLUBS to 'A')).validate()
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("Hearts") && errors[0].contains("Clubs"))
    }

    @Test
    fun duplicateRankCodeIsRejected() {
        val errors = defaults.copy(rankCodes = defaults.rankCodes + (Rank.KING to 'C')).validate()
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("Ace") && errors[0].contains("King"))
    }

    @Test
    fun sameLetterMayBeUsedForASuitAndARank() {
        // A = Hearts (word 1) and A = 8 (word 2) by default.
        assertEquals('A', defaults.suitCodes[Suit.HEARTS])
        assertEquals('A', defaults.rankCodes[Rank.EIGHT])
        assertTrue(defaults.validate().isEmpty())
    }

    @Test
    fun nonLetterOrMissingCodeIsRejected() {
        assertEquals(1, defaults.copy(suitCodes = defaults.suitCodes + (Suit.HEARTS to '1')).validate().size)
        assertEquals(1, defaults.copy(rankCodes = defaults.rankCodes - Rank.KING).validate().size)
    }

    @Test
    fun offsetsOutOfRangeAreRejected() {
        assertEquals(1, defaults.copy(monthOffset = -1).validate().size)
        assertEquals(1, defaults.copy(dayOffset = -1).validate().size)
        assertEquals(1, defaults.copy(monthOffset = 121).validate().size)
        assertTrue(defaults.copy(monthOffset = 0, dayOffset = 0).validate().isEmpty())
    }

    @Test
    fun endTimeMustBeAfterStartTime() {
        assertEquals(1, defaults.copy(eventEnd = LocalTime.of(20, 30)).validate().size)
        assertEquals(1, defaults.copy(eventEnd = LocalTime.of(20, 0)).validate().size)
    }

    @Test
    fun blankMessageIsRejected() {
        assertEquals(1, defaults.copy(messageTemplate = "  ").validate().size)
    }
}

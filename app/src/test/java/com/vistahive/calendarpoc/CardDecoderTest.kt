package com.vistahive.calendarpoc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDecoderTest {
    private val settings = TrickSettings()

    private fun decode(text: String, s: TrickSettings = settings): Card {
        val result = CardDecoder.decode(text, s)
        assertTrue("Expected '$text' to decode, got $result", result is CardDecoder.Result.Decoded)
        return (result as CardDecoder.Result.Decoded).card
    }

    private fun assertInvalid(text: String?, s: TrickSettings = settings) {
        val result = CardDecoder.decode(text, s)
        assertTrue("Expected '$text' to be invalid, got $result", result is CardDecoder.Result.Invalid)
    }

    @Test
    fun allFourSuits() {
        assertEquals(Suit.HEARTS, decode("apple cat").suit)
        assertEquals(Suit.DIAMONDS, decode("ball cat").suit)
        assertEquals(Suit.SPADES, decode("cup cat").suit)
        assertEquals(Suit.CLUBS, decode("dog cat").suit)
    }

    @Test
    fun allThirteenRanksWithDefaultMapping() {
        val expected = mapOf(
            "cat" to Rank.ACE,
            "bus" to Rank.TWO,
            "mat" to Rank.THREE,
            "up" to Rank.FOUR,
            "net" to Rank.FIVE,
            "dot" to Rank.SIX,
            "rug" to Rank.SEVEN,
            "ant" to Rank.EIGHT,
            "xray" to Rank.NINE,
            "yak" to Rank.TEN,
            "fig" to Rank.JACK,
            "gum" to Rank.QUEEN,
            "hat" to Rank.KING
        )
        assertEquals(13, expected.values.toSet().size)
        expected.forEach { (word, rank) ->
            assertEquals("Word '$word'", Card(rank, Suit.SPADES), decode("cup $word"))
        }
    }

    @Test
    fun exampleFromRequirements() {
        assertEquals(Card(Rank.TWO, Suit.HEARTS), decode("aaaa bbb bbbseses mmmmasasa"))
    }

    @Test
    fun caseIsIgnored() {
        assertEquals(decode("apple hat"), decode("APPLE HAT"))
        assertEquals(decode("apple hat"), decode("aPPLE hAT"))
    }

    @Test
    fun punctuationIsIgnoredEvenAtStartOfWord() {
        assertEquals(Card(Rank.KING, Suit.HEARTS), decode("?aaaaa hat"))
        assertEquals(Card(Rank.KING, Suit.HEARTS), decode("...\"apple\" (hat!"))
        assertEquals(Card(Rank.KING, Suit.HEARTS), decode("  apple,   hat. "))
    }

    @Test
    fun tokensWithoutLettersAreNotWords() {
        assertEquals(Card(Rank.KING, Suit.HEARTS), decode("- apple 123 ?? hat"))
    }

    @Test
    fun onlyFirstCharacterIsUsedAndRepeatsMeanNothing() {
        // "aaaa" is Hearts once, not four times; the second word's repeats do not matter.
        assertEquals(Card(Rank.ACE, Suit.HEARTS), decode("aaaa cccccc"))
    }

    @Test
    fun wordsAfterTheSecondAreIgnored() {
        assertEquals(Card(Rank.KING, Suit.CLUBS), decode("dog hat zebra zzz qqq"))
        assertEquals(Card(Rank.KING, Suit.CLUBS), decode("dog hat\nzebra\napple"))
    }

    @Test
    fun invalidSuitLetter() {
        assertInvalid("zebra hat")
        assertInvalid("egg hat")
    }

    @Test
    fun invalidRankLetter() {
        listOf('E', 'I', 'J', 'K', 'L', 'O', 'P', 'Q', 'S', 'T', 'V', 'W', 'Z').forEach { letter ->
            assertInvalid("apple ${letter}ook")
        }
    }

    @Test
    fun bothInvalidReportsBothProblems() {
        val result = CardDecoder.decode("zebra egg", settings) as CardDecoder.Result.Invalid
        assertTrue(result.reason.contains("suit"))
        assertTrue(result.reason.contains("rank"))
    }

    @Test
    fun fewerThanTwoWordsIsInvalid() {
        assertInvalid(null)
        assertInvalid("")
        assertInvalid("   ")
        assertInvalid("apple")
        assertInvalid("apple ??? 123")
    }

    @Test
    fun customMappingIsUsed() {
        val custom = settings.copy(
            suitCodes = settings.suitCodes + (Suit.HEARTS to 'Z'),
            rankCodes = settings.rankCodes + (Rank.KING to 'Q')
        )
        assertEquals(Card(Rank.KING, Suit.HEARTS), decode("zebra queen", custom))
        assertInvalid("apple queen", custom)
        assertInvalid("zebra hat", custom)
    }

    @Test
    fun notesArePreferredOverTitle() {
        assertEquals(CardDecoder.CodeSource("notes", "dog hat"), CardDecoder.codeSource("Birthday cake", "dog hat"))
    }

    @Test
    fun titleIsUsedWhenNotesHaveNoWords() {
        assertEquals("title", CardDecoder.codeSource("dog hat", null)?.field)
        assertEquals("title", CardDecoder.codeSource("dog hat", "")?.field)
        assertEquals("title", CardDecoder.codeSource("dog hat", "  ?? 12 ")?.field)
    }

    @Test
    fun noSourceWhenBothEmpty() {
        assertNull(CardDecoder.codeSource("", null))
        assertNull(CardDecoder.codeSource("  ", "..."))
    }

    @Test
    fun defaultMessageIsFilledIn() {
        assertEquals(
            "Today is your special day, and I think you will choose the King of Spades.",
            settings.formatMessage(Card(Rank.KING, Suit.SPADES))
        )
        assertEquals(
            "Today is your special day, and I think you will choose the Ace of Hearts.",
            settings.formatMessage(Card(Rank.ACE, Suit.HEARTS))
        )
    }

    @Test
    fun customMessagePlaceholders() {
        val custom = settings.copy(messageTemplate = "On your special day, I think you will choose {rank} of {SUIT}. {RANK}!")
        assertEquals(
            "On your special day, I think you will choose 10 of Diamonds. 10!",
            custom.formatMessage(Card(Rank.TEN, Suit.DIAMONDS))
        )
    }
}

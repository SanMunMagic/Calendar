package com.vistahive.calendarpoc

import java.time.LocalTime

/**
 * Everything about the trick that can be changed from the Configuration screen.
 * Pure Kotlin (no Android types) so it can be unit tested.
 */
data class TrickSettings(
    val monthOffset: Int = DEFAULT_MONTH_OFFSET,
    val dayOffset: Int = DEFAULT_DAY_OFFSET,
    val suitCodes: Map<Suit, Char> = DEFAULT_SUIT_CODES,
    val rankCodes: Map<Rank, Char> = DEFAULT_RANK_CODES,
    val predictionTitle: String = "",
    val messageTemplate: String = DEFAULT_MESSAGE,
    val eventStart: LocalTime = DEFAULT_EVENT_START,
    val eventEnd: LocalTime = DEFAULT_EVENT_END
) {
    /** Returns human-readable problems; an empty list means the settings can be saved. */
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (monthOffset !in 0..MAX_MONTH_OFFSET) {
            errors += "Month offset must be between 0 and $MAX_MONTH_OFFSET."
        }
        if (dayOffset !in 0..MAX_DAY_OFFSET) {
            errors += "Day offset must be between 0 and $MAX_DAY_OFFSET."
        }
        errors += validateCodes("suit", Suit.entries.map { it.displayName to suitCodes[it] })
        errors += validateCodes("rank", Rank.entries.map { it.displayName to rankCodes[it] })
        if (messageTemplate.isBlank()) {
            errors += "Prediction message must not be empty."
        }
        if (!eventEnd.isAfter(eventStart)) {
            errors += "Prediction end time must be after its start time."
        }
        return errors
    }

    /** Fills {RANK} and {SUIT} (case-insensitive) in the message template. */
    fun formatMessage(card: Card): String =
        messageTemplate
            .replace("{RANK}", card.rank.displayName, ignoreCase = true)
            .replace("{SUIT}", card.suit.displayName, ignoreCase = true)

    private fun validateCodes(kind: String, codes: List<Pair<String, Char?>>): List<String> {
        val errors = mutableListOf<String>()
        codes.forEach { (name, code) ->
            if (code == null || code !in 'A'..'Z') {
                errors += "$name $kind code must be a single letter A–Z."
            }
        }
        codes.filter { it.second != null }
            .groupBy({ it.second }, { it.first })
            .filterValues { it.size > 1 }
            .forEach { (code, names) ->
                errors += "Letter $code is used for more than one $kind: ${names.joinToString(", ")}."
            }
        return errors
    }

    companion object {
        const val DEFAULT_MONTH_OFFSET = 2
        const val DEFAULT_DAY_OFFSET = 7
        const val MAX_MONTH_OFFSET = 120
        const val MAX_DAY_OFFSET = 3650
        const val DEFAULT_MESSAGE =
            "Today is your special day, and I think you will choose the {RANK} of {SUIT}."
        val DEFAULT_EVENT_START: LocalTime = LocalTime.of(20, 30)
        val DEFAULT_EVENT_END: LocalTime = LocalTime.of(21, 0)

        val DEFAULT_SUIT_CODES: Map<Suit, Char> = linkedMapOf(
            Suit.HEARTS to 'A',
            Suit.DIAMONDS to 'B',
            Suit.SPADES to 'C',
            Suit.CLUBS to 'D'
        )

        val DEFAULT_RANK_CODES: Map<Rank, Char> = linkedMapOf(
            Rank.ACE to 'C',
            Rank.TWO to 'B',
            Rank.THREE to 'M',
            Rank.FOUR to 'U',
            Rank.FIVE to 'N',
            Rank.SIX to 'D',
            Rank.SEVEN to 'R',
            Rank.EIGHT to 'A',
            Rank.NINE to 'X',
            Rank.TEN to 'Y',
            Rank.JACK to 'F',
            Rank.QUEEN to 'G',
            Rank.KING to 'H'
        )
    }
}

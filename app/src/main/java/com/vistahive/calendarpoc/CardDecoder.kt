package com.vistahive.calendarpoc

/**
 * Decodes a card from free text. Independent of the calendar and of the date formula.
 *
 * Rules:
 * - Words are separated by whitespace. Every non-letter character (punctuation, digits,
 *   symbols) is ignored, so "?apple" reads as "apple". A token with no letters is not a word.
 * - Only the first letter of word 1 (suit) and word 2 (rank) is used; case is ignored.
 * - Everything after the second word is ignored.
 */
object CardDecoder {
    sealed interface Result {
        data class Decoded(val card: Card, val suitLetter: Char, val rankLetter: Char) : Result
        data class Invalid(val reason: String) : Result
    }

    /** Which event field the code was read from. */
    data class CodeSource(val field: String, val text: String)

    fun words(text: String?): List<String> =
        text.orEmpty()
            .split(Regex("\\s+"))
            .map { token -> token.filter { it.isLetter() } }
            .filter { it.isNotEmpty() }

    /**
     * The code is read from the event notes when they contain at least one word,
     * otherwise from the title. Returns null when neither has any words yet.
     */
    fun codeSource(title: String?, notes: String?): CodeSource? = when {
        words(notes).isNotEmpty() -> CodeSource("notes", notes.orEmpty())
        words(title).isNotEmpty() -> CodeSource("title", title.orEmpty())
        else -> null
    }

    fun decode(text: String?, settings: TrickSettings): Result {
        val words = words(text)
        if (words.size < 2) {
            return Result.Invalid("needs at least two words, found ${words.size}")
        }
        val suitLetter = words[0].first().uppercaseChar()
        val rankLetter = words[1].first().uppercaseChar()
        val suit = settings.suitCodes.entries.firstOrNull { it.value == suitLetter }?.key
        val rank = settings.rankCodes.entries.firstOrNull { it.value == rankLetter }?.key

        val problems = buildList {
            if (suit == null) add("first word starts with '$suitLetter', which is not a suit code")
            if (rank == null) add("second word starts with '$rankLetter', which is not a rank code")
        }
        if (suit == null || rank == null) {
            return Result.Invalid(problems.joinToString("; "))
        }
        return Result.Decoded(Card(rank, suit), suitLetter, rankLetter)
    }
}

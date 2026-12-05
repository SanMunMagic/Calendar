package com.vistahive.calendarpoc

enum class Suit(val displayName: String) {
    HEARTS("Hearts"),
    DIAMONDS("Diamonds"),
    SPADES("Spades"),
    CLUBS("Clubs")
}

enum class Rank(val displayName: String) {
    ACE("Ace"),
    TWO("2"),
    THREE("3"),
    FOUR("4"),
    FIVE("5"),
    SIX("6"),
    SEVEN("7"),
    EIGHT("8"),
    NINE("9"),
    TEN("10"),
    JACK("Jack"),
    QUEEN("Queen"),
    KING("King")
}

data class Card(val rank: Rank, val suit: Suit) {
    val displayName: String get() = "${rank.displayName} of ${suit.displayName}"
}

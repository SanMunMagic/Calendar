package com.vistahive.calendarpoc

import android.content.Context
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Saves [TrickSettings] on the phone (SharedPreferences) so they survive restarts. */
object TrickSettingsStore {
    private const val PREFS = "trick_settings"
    private const val KEY_MONTHS = "month_offset"
    private const val KEY_DAYS = "day_offset"
    private const val KEY_TITLE = "prediction_title"
    private const val KEY_MESSAGE = "message_template"
    private const val KEY_START = "event_start"
    private const val KEY_END = "event_end"
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): TrickSettings {
        val p = prefs(context)
        val defaults = TrickSettings()
        fun code(key: String, default: Char): Char =
            p.getString(key, null)?.trim()?.firstOrNull()?.uppercaseChar() ?: default
        fun time(key: String, default: LocalTime): LocalTime =
            p.getString(key, null)?.let { runCatching { LocalTime.parse(it, TIME_FORMAT) }.getOrNull() } ?: default

        return TrickSettings(
            monthOffset = p.getInt(KEY_MONTHS, defaults.monthOffset),
            dayOffset = p.getInt(KEY_DAYS, defaults.dayOffset),
            suitCodes = Suit.entries.associateWith { code(suitKey(it), defaults.suitCodes.getValue(it)) },
            rankCodes = Rank.entries.associateWith { code(rankKey(it), defaults.rankCodes.getValue(it)) },
            predictionTitle = p.getString(KEY_TITLE, defaults.predictionTitle).orEmpty(),
            messageTemplate = p.getString(KEY_MESSAGE, null) ?: defaults.messageTemplate,
            eventStart = time(KEY_START, defaults.eventStart),
            eventEnd = time(KEY_END, defaults.eventEnd)
        )
    }

    /** Saves only valid settings; throws IllegalArgumentException otherwise. */
    fun save(context: Context, settings: TrickSettings) {
        val errors = settings.validate()
        require(errors.isEmpty()) { errors.joinToString(" ") }
        prefs(context).edit().apply {
            putInt(KEY_MONTHS, settings.monthOffset)
            putInt(KEY_DAYS, settings.dayOffset)
            settings.suitCodes.forEach { (suit, code) -> putString(suitKey(suit), code.toString()) }
            settings.rankCodes.forEach { (rank, code) -> putString(rankKey(rank), code.toString()) }
            putString(KEY_TITLE, settings.predictionTitle)
            putString(KEY_MESSAGE, settings.messageTemplate)
            putString(KEY_START, settings.eventStart.format(TIME_FORMAT))
            putString(KEY_END, settings.eventEnd.format(TIME_FORMAT))
        }.apply()
    }

    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun suitKey(suit: Suit) = "suit_${suit.name}"
    private fun rankKey(rank: Rank) = "rank_${rank.name}"
}

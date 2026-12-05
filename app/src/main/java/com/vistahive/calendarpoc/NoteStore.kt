package com.vistahive.calendarpoc

import android.content.Context

/** The single note shown on the Reminder screen and in the notification. */
object NoteStore {
    private const val PREFS = "reminder_note"
    private const val KEY_TEXT = "text"
    const val DEFAULT_TEXT = "Call Girish"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(context: Context): String =
        prefs(context).getString(KEY_TEXT, DEFAULT_TEXT) ?: DEFAULT_TEXT

    fun set(context: Context, text: String) {
        prefs(context).edit().putString(KEY_TEXT, text).apply()
    }
}

package com.vistahive.calendarpoc

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppStateStore {
    private const val PREFS = "calendar_monitor_state"
    private const val KEY_BASELINE_DONE = "baseline_done"
    private const val KEY_ACTIVE = "monitoring_active"
    private const val KEY_LOG = "activity_log"
    private const val MAX_LOG_LINES = 35

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isBaselineDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BASELINE_DONE, false)

    fun setBaselineDone(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_BASELINE_DONE, value).apply()
    }

    fun setActive(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ACTIVE, value).apply()
    }

    fun isActive(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ACTIVE, false)

    fun appendLog(context: Context, message: String) {
        val p = prefs(context)
        val oldLines = p.getString(KEY_LOG, "").orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toList()
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val newLines = (oldLines + "$time  $message").takeLast(MAX_LOG_LINES)
        p.edit().putString(KEY_LOG, newLines.joinToString("\n")).apply()
    }

    fun getLog(context: Context): String =
        prefs(context).getString(KEY_LOG, "").orEmpty()

    fun clearLog(context: Context) {
        prefs(context).edit().remove(KEY_LOG).apply()
    }
}

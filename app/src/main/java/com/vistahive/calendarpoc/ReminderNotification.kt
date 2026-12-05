package com.vistahive.calendarpoc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * The foreground-service notification, worded as a pinned reminder showing the note text.
 * It stays visible as Android requires; only its wording matches the Reminder app.
 */
object ReminderNotification {
    const val NOTIFICATION_ID = 4201
    private const val CHANNEL_ID = "reminder_channel"
    private const val LEGACY_CHANNEL_ID = "calendar_monitor_channel"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Pinned reminder"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context): Notification {
        val openApp = PendingIntent.getActivity(
            context,
            100,
            Intent(context, ReminderActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val note = NoteStore.get(context).trim()
        val firstLine = note.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "No reminders"

        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Reminder")
            .setContentText(firstLine)
            .setStyle(Notification.BigTextStyle().bigText(note.ifBlank { firstLine }))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    /** Updates the notification text after the note changes, if monitoring is running. */
    fun refreshIfRunning(context: Context) {
        if (!CalendarMonitorService.isRunning) return
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(context))
    }
}

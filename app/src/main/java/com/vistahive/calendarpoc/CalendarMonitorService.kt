package com.vistahive.calendarpoc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.CalendarContract.Events
import android.util.Log

/**
 * User-started foreground service. It watches the shared Calendar Provider,
 * not Samsung Calendar's UI. The notification is intentionally visible.
 */
class CalendarMonitorService : Service() {
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    private lateinit var tracker: ProcessedEventStore
    private lateinit var repository: CalendarEventRepository
    private var observer: ContentObserver? = null

    private val scanRunnable = Runnable { scanForNewEvents() }

    override fun onCreate() {
        super.onCreate()
        workerThread = HandlerThread("CalendarPocObserver").apply { start() }
        worker = Handler(workerThread.looper)
        tracker = ProcessedEventStore(this)
        repository = CalendarEventRepository(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        try {
            startAsForegroundService()
            if (observer == null) startMonitoring()

            if (intent?.action == ACTION_SCAN) {
                scheduleScan(0L)
            }
        } catch (securityException: SecurityException) {
            AppStateStore.appendLog(this, "Permission error: ${securityException.message}")
            AppStateStore.setActive(this, false)
            stopSelf()
        } catch (error: Exception) {
            AppStateStore.appendLog(this, "Could not start monitor: ${error.message}")
            AppStateStore.setActive(this, false)
            stopSelf()
        }

        return START_STICKY
    }

    private fun startAsForegroundService() {
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoring() {
        val contentObserver = object : ContentObserver(worker) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                scheduleScan(SCAN_DEBOUNCE_MS)
            }
        }
        observer = contentObserver
        contentResolver.registerContentObserver(Events.CONTENT_URI, true, contentObserver)
        AppStateStore.setActive(this, true)
        AppStateStore.appendLog(this, "Monitor started. Preparing initial calendar baseline…")

        worker.post {
            try {
                if (!AppStateStore.isBaselineDone(this)) {
                    val existingIds = repository.getAllEventIds()
                    tracker.markManyTracked(existingIds)
                    AppStateStore.setBaselineDone(this, true)
                    AppStateStore.appendLog(
                        this,
                        "Baseline ready. Ignored ${existingIds.size} existing event(s). Create a NEW event now."
                    )
                } else {
                    AppStateStore.appendLog(this, "Monitoring resumed. Checking for events added while stopped…")
                    scanForNewEvents()
                }
            } catch (securityException: SecurityException) {
                AppStateStore.appendLog(this, "Calendar permission was denied or revoked: ${securityException.message}")
            } catch (error: Exception) {
                AppStateStore.appendLog(this, "Baseline/scan error: ${error.message}")
            }
        }
    }

    private fun scheduleScan(delayMillis: Long) {
        if (!::worker.isInitialized) return
        worker.removeCallbacks(scanRunnable)
        worker.postDelayed(scanRunnable, delayMillis)
    }

    private fun scanForNewEvents() {
        if (!AppStateStore.isBaselineDone(this)) return

        try {
            val events = repository.getAllEvents()
            var detected = 0

            // Process oldest-first so that the activity log follows the user's actions.
            events.asReversed().forEach { event ->
                if (tracker.isTracked(event.id)) return@forEach

                if (event.deleted) {
                    tracker.markTracked(event.id)
                    return@forEach
                }

                if (event.title.isBlank()) {
                    // Leave untracked. A later provider notification may arrive after the title is saved.
                    return@forEach
                }

                if (event.title.startsWith(CalendarEventRepository.OUTPUT_TITLE_PREFIX)) {
                    tracker.markTracked(event.id)
                    return@forEach
                }

                if (event.recurring) {
                    tracker.markTracked(event.id)
                    AppStateStore.appendLog(this, "Skipped recurring event: ${event.title}")
                    return@forEach
                }

                if (event.endMillis <= event.startMillis) {
                    tracker.markTracked(event.id)
                    AppStateStore.appendLog(this, "Skipped event with invalid time range: ${event.title}")
                    return@forEach
                }

                try {
                    val newId = repository.createNextDayCopy(event)
                    tracker.markTracked(event.id)
                    tracker.markTracked(newId)
                    detected++
                    AppStateStore.appendLog(
                        this,
                        "Created next-day copy: ${event.title} (source ID ${event.id}, new ID $newId)"
                    )
                } catch (error: Exception) {
                    // Do not mark the source as handled: a later Scan Now can retry it.
                    AppStateStore.appendLog(
                        this,
                        "Could not copy '${event.title}': ${error.message ?: error.javaClass.simpleName}"
                    )
                    Log.e(TAG, "Unable to create next-day event for ${event.id}", error)
                }
            }

            if (detected > 0) {
                AppStateStore.appendLog(this, "Scan complete: created $detected next-day event(s).")
            }
        } catch (securityException: SecurityException) {
            AppStateStore.appendLog(this, "Calendar access error: ${securityException.message}")
        } catch (error: Exception) {
            AppStateStore.appendLog(this, "Calendar scan failed: ${error.message}")
            Log.e(TAG, "Calendar scan failed", error)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Calendar monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible status notification while Calendar Monitor POC watches calendar changes."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, CalendarMonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(R.drawable.ic_stat_calendar)
            .setContentTitle("Calendar Monitor is active")
            .setContentText("Watching for new calendar entries")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun stopMonitoring() {
        val wasActive = observer != null || AppStateStore.isActive(this)
        observer?.let {
            runCatching { contentResolver.unregisterContentObserver(it) }
        }
        observer = null
        if (::worker.isInitialized) worker.removeCallbacksAndMessages(null)
        AppStateStore.setActive(this, false)
        if (wasActive) AppStateStore.appendLog(this, "Monitoring stopped.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        stopMonitoring()
        if (::tracker.isInitialized) tracker.close()
        if (::workerThread.isInitialized) workerThread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.vistahive.calendarpoc.action.START"
        const val ACTION_STOP = "com.vistahive.calendarpoc.action.STOP"
        const val ACTION_SCAN = "com.vistahive.calendarpoc.action.SCAN"
        private const val CHANNEL_ID = "calendar_monitor_channel"
        private const val NOTIFICATION_ID = 4201
        private const val SCAN_DEBOUNCE_MS = 900L
        private const val TAG = "CalendarMonitorPOC"
    }
}

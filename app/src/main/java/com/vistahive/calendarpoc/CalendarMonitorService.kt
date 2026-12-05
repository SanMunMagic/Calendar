package com.vistahive.calendarpoc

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
import java.time.ZoneId

/**
 * User-started foreground service. It watches the shared Calendar Provider,
 * not Samsung Calendar's UI. Its notification stays visible (worded as a reminder).
 * Screens never stop it; only Stop Monitoring in Configuration does.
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
        isRunning = true
        workerThread = HandlerThread("CalendarPocObserver").apply { start() }
        worker = Handler(workerThread.looper)
        tracker = ProcessedEventStore(this)
        repository = CalendarEventRepository(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            stopSelf()
            return START_NOT_STICKY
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
        ReminderNotification.ensureChannel(this)
        val notification = ReminderNotification.build(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                ReminderNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(ReminderNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoring() {
        val contentObserver = object : ContentObserver(worker) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                scheduleScan(SCAN_DEBOUNCE_MS)
            }
        }
        observer = contentObserver
        monitoringSessionId++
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
            val processor = EventProcessor(
                tracker = tracker,
                writer = PredictionWriter { repository.insertPrediction(it) },
                appPackage = packageName,
                zone = ZoneId.systemDefault(),
                log = { AppStateStore.appendLog(this, it) }
            )
            // Settings are read on every scan, so changes apply without restarting monitoring.
            val created = processor.process(repository.getAllEvents(), TrickSettingsStore.load(this))
            if (created > 0) {
                AppStateStore.appendLog(this, "Scan complete: created $created prediction(s).")
            }
        } catch (securityException: SecurityException) {
            AppStateStore.appendLog(this, "Calendar access error: ${securityException.message}")
        } catch (error: Exception) {
            AppStateStore.appendLog(this, "Calendar scan failed: ${error.message}")
            Log.e(TAG, "Calendar scan failed", error)
        }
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
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopMonitoring()
        if (::tracker.isInitialized) tracker.close()
        if (::workerThread.isInitialized) workerThread.quitSafely()
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.vistahive.calendarpoc.action.START"
        const val ACTION_STOP = "com.vistahive.calendarpoc.action.STOP"
        const val ACTION_SCAN = "com.vistahive.calendarpoc.action.SCAN"
        private const val SCAN_DEBOUNCE_MS = 900L
        private const val TAG = "CalendarMonitorPOC"

        /** True while the service exists in this process. */
        @Volatile
        var isRunning = false
            private set

        /** Increases each time monitoring (re)starts; lets tests prove it was not restarted. */
        @Volatile
        var monitoringSessionId = 0
            private set
    }
}

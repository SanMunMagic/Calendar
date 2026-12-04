package com.vistahive.calendarpoc

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var permissionText: TextView
    private val uiHandler = Handler(Looper.getMainLooper())

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshScreen()
            uiHandler.postDelayed(this, 1200L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        refreshScreen()
    }

    override fun onResume() {
        super.onResume()
        uiHandler.post(refreshRunnable)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun buildScreen() {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(0xFFF5F6F8.toInt())
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }

        root.addView(TextView(this).apply {
            text = "Calendar Monitor POC"
            textSize = 25f
            setTextColor(0xFF172033.toInt())
            typeface = Typeface.DEFAULT_BOLD
        })

        root.addView(TextView(this).apply {
            text = "A small companion app that watches Android Calendar Provider changes and creates a copy one calendar day later."
            textSize = 14f
            setTextColor(0xFF586174.toInt())
            setPadding(0, dp(8), 0, dp(20))
        })

        statusText = TextView(this).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF172033.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFE5EAF3.toInt())
        }
        root.addView(statusText, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        permissionText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF586174.toInt())
            setPadding(0, 0, 0, dp(16))
        }
        root.addView(permissionText)

        addButton(root, "1. Start Monitoring") {
            if (hasCalendarPermissions()) {
                startMonitor()
            } else {
                requestNeededPermissions()
            }
        }
        addButton(root, "2. Scan Now") {
            if (!hasCalendarPermissions()) {
                requestNeededPermissions()
            } else if (!AppStateStore.isActive(this)) {
                Toast.makeText(this, "Start monitoring first.", Toast.LENGTH_SHORT).show()
            } else {
                startService(Intent(this, CalendarMonitorService::class.java).setAction(CalendarMonitorService.ACTION_SCAN))
                Toast.makeText(this, "Scan requested.", Toast.LENGTH_SHORT).show()
            }
        }
        addButton(root, "3. Stop Monitoring") {
            stopService(Intent(this, CalendarMonitorService::class.java))
            refreshScreen()
        }
        addButton(root, "Open Samsung Calendar") {
            openCalendarApp()
        }
        addButton(root, "Clear Activity Log") {
            AppStateStore.clearLog(this)
            refreshScreen()
        }

        root.addView(TextView(this).apply {
            text = "Activity log"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF172033.toInt())
            setPadding(0, dp(18), 0, dp(8))
        })

        logText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF263247.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFFFFFFF.toInt())
            typeface = Typeface.MONOSPACE
            text = "No activity yet."
        }
        root.addView(logText, LinearLayout.LayoutParams(-1, -2))

        root.addView(TextView(this).apply {
            text = "Test: Start monitoring, wait for the baseline-ready log, then create a NEW one-time event in Samsung Calendar. The app should add a POC NEXT DAY event to the same calendar."
            textSize = 13f
            setTextColor(0xFF586174.toInt())
            setPadding(0, dp(16), 0, dp(10))
        })

        setContentView(scroll)
    }

    private fun addButton(parent: LinearLayout, label: String, action: () -> Unit) {
        val density = resources.displayMetrics.density
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            setOnClickListener { action() }
        }
        parent.addView(button, LinearLayout.LayoutParams(-1, (50 * density).toInt()).apply {
            bottomMargin = (7 * density).toInt()
        })
    }

    private fun hasCalendarPermissions(): Boolean {
        val readGranted = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val writeGranted = checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return readGranted && writeGranted
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toMutableList()

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }

        if (needed.isEmpty()) {
            startMonitor()
        } else {
            requestPermissions(needed.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    @Deprecated("Uses the platform permission callback for a dependency-free POC.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            if (hasCalendarPermissions()) {
                startMonitor()
            } else {
                Toast.makeText(this, "Calendar read and write permissions are required.", Toast.LENGTH_LONG).show()
            }
            refreshScreen()
        }
    }

    private fun startMonitor() {
        val intent = Intent(this, CalendarMonitorService::class.java)
            .setAction(CalendarMonitorService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        Toast.makeText(this, "Monitoring start requested. Wait for baseline-ready in the log.", Toast.LENGTH_LONG).show()
        refreshScreen()
    }

    private fun openCalendarApp() {
        val knownPackages = listOf("com.sec.android.app.calendar", "com.samsung.android.calendar")
        val samsungIntent = knownPackages.firstNotNullOfOrNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)
        }
        val intent = samsungIntent ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Could not find a calendar app on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshScreen() {
        if (!::statusText.isInitialized) return
        val active = AppStateStore.isActive(this)
        statusText.text = if (active) "STATUS: Monitoring is active" else "STATUS: Monitoring is stopped"
        permissionText.text = buildString {
            append("Calendar permission: ")
            append(if (hasCalendarPermissions()) "granted" else "not granted")
            if (Build.VERSION.SDK_INT >= 33) {
                append("\nNotification permission: ")
                append(if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) "granted" else "not granted (service can still run, but its notification may be hidden)")
            }
            append("\nInitial baseline: ")
            append(if (AppStateStore.isBaselineDone(this@MainActivity)) "ready" else "not ready")
        }
        val log = AppStateStore.getLog(this)
        logText.text = log.ifBlank { "No activity yet." }
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 7001
    }
}

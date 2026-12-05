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
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * The protected control screen (the original POC screen plus trick settings).
 * Opened only from ReminderActivity after fingerprint/PIN. Leaving it never stops
 * monitoring; it closes itself when it leaves the screen so the next visit re-locks.
 */
class ConfigurationActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var permissionText: TextView

    private lateinit var monthField: EditText
    private lateinit var dayField: EditText
    private lateinit var suitFields: Map<Suit, EditText>
    private lateinit var rankFields: Map<Rank, EditText>
    private lateinit var titleField: EditText
    private lateinit var messageField: EditText
    private lateinit var startField: EditText
    private lateinit var endField: EditText
    private lateinit var settingsErrorText: TextView
    private lateinit var previewText: TextView

    private val uiHandler = Handler(Looper.getMainLooper())

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshScreen()
            uiHandler.postDelayed(this, 1200L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep this screen out of screenshots, screen recordings and the Recents thumbnail.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        buildScreen()
        fillSettingsForm(TrickSettingsStore.load(this))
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

    override fun onStop() {
        super.onStop()
        // Re-lock: once this screen leaves the foreground, the next visit needs fingerprint/PIN again.
        if (!isChangingConfigurations) finish()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(0xFFF5F6F8.toInt())
            addView(root)
        }
        scroll.padForSystemBars(scroll.dp(20), scroll.dp(12), scroll.dp(20), scroll.dp(24))
        fun dp(value: Int) = scroll.dp(value)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(Button(this).apply {
            text = BACK_LABEL
            isAllCaps = false
            setOnClickListener { finish() }
        })
        header.addView(TextView(this).apply {
            text = "Configuration"
            textSize = 24f
            setTextColor(0xFF172033.toInt())
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), 0, 0, 0)
        })
        root.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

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

        addButton(root, START_LABEL) {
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

        addSectionTitle(root, "Activity log")
        logText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF263247.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFFFFFFF.toInt())
            typeface = Typeface.MONOSPACE
            text = "No activity yet."
        }
        root.addView(logText, LinearLayout.LayoutParams(-1, -2))

        buildSettingsForm(root)

        root.addView(TextView(this).apply {
            text = "Test: Start monitoring and wait for \"Baseline ready\". In Samsung Calendar, create a NEW " +
                "one-time event with the code in its notes (or in its title if the notes are empty). " +
                "The log shows the decoded card and the date of the prediction event."
            textSize = 13f
            setTextColor(0xFF586174.toInt())
            setPadding(0, dp(16), 0, dp(10))
        })

        setContentView(scroll)
    }

    private fun buildSettingsForm(root: LinearLayout) {
        addSectionTitle(root, "Prediction date")
        root.addView(hint("Prediction date = event date − months, then − days."))
        monthField = addFieldRow(root, "Months back", numberInput())
        dayField = addFieldRow(root, "Days back", numberInput())

        addSectionTitle(root, "Suit codes (first letter of word 1)")
        suitFields = Suit.entries.associateWith { addFieldRow(root, it.displayName, letterInput()) }

        addSectionTitle(root, "Rank codes (first letter of word 2)")
        rankFields = Rank.entries.associateWith { addFieldRow(root, it.displayName, letterInput()) }

        addSectionTitle(root, "Prediction event")
        startField = addFieldRow(root, "Start time (24h)", timeInput())
        endField = addFieldRow(root, "End time (24h)", timeInput())

        root.addView(label("Title (empty shows as \"(No title)\")"))
        titleField = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        root.addView(titleField, LinearLayout.LayoutParams(-1, -2))

        root.addView(label("Message in the event notes. {RANK} and {SUIT} are filled in."))
        messageField = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
        }
        root.addView(messageField, LinearLayout.LayoutParams(-1, -2))

        settingsErrorText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFC62828.toInt())
        }
        root.addView(settingsErrorText)

        previewText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF586174.toInt())
            setPadding(0, root.dp(4), 0, root.dp(8))
        }
        root.addView(previewText)

        addButton(root, SAVE_LABEL) { saveSettings() }
        addButton(root, "Reset Settings to Defaults") {
            TrickSettingsStore.reset(this)
            fillSettingsForm(TrickSettingsStore.load(this))
            settingsErrorText.text = ""
            AppStateStore.appendLog(this, "Settings reset to defaults.")
            Toast.makeText(this, "Defaults restored.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fillSettingsForm(settings: TrickSettings) {
        monthField.setText(settings.monthOffset.toString())
        dayField.setText(settings.dayOffset.toString())
        suitFields.forEach { (suit, field) -> field.setText(settings.suitCodes[suit]?.toString().orEmpty()) }
        rankFields.forEach { (rank, field) -> field.setText(settings.rankCodes[rank]?.toString().orEmpty()) }
        startField.setText(settings.eventStart.format(TIME_FORMAT))
        endField.setText(settings.eventEnd.format(TIME_FORMAT))
        titleField.setText(settings.predictionTitle)
        messageField.setText(settings.messageTemplate)
        updatePreview(settings)
    }

    private fun saveSettings() {
        val errors = mutableListOf<String>()

        fun number(field: EditText, name: String): Int =
            field.text.toString().trim().toIntOrNull() ?: run {
                errors += "$name must be a whole number."
                0
            }

        fun code(field: EditText, name: String): Char {
            val text = field.text.toString().trim().uppercase()
            if (text.length != 1) {
                errors += "$name code must be exactly one letter."
                return '?'
            }
            return text[0]
        }

        fun time(field: EditText, name: String): LocalTime =
            try {
                LocalTime.parse(field.text.toString().trim(), TIME_INPUT_FORMAT)
            } catch (_: DateTimeParseException) {
                errors += "$name must look like 20:30."
                LocalTime.MIDNIGHT
            }

        val settings = TrickSettings(
            monthOffset = number(monthField, "Months back"),
            dayOffset = number(dayField, "Days back"),
            suitCodes = Suit.entries.associateWith { code(suitFields.getValue(it), it.displayName) },
            rankCodes = Rank.entries.associateWith { code(rankFields.getValue(it), it.displayName) },
            predictionTitle = titleField.text.toString().trim(),
            messageTemplate = messageField.text.toString().trim(),
            eventStart = time(startField, "Start time"),
            eventEnd = time(endField, "End time")
        )
        if (errors.isEmpty()) errors += settings.validate()

        if (errors.isNotEmpty()) {
            settingsErrorText.text = errors.joinToString("\n") { "• $it" }
            Toast.makeText(this, "Not saved. See the errors above the Save button.", Toast.LENGTH_LONG).show()
            return
        }

        TrickSettingsStore.save(this, settings)
        settingsErrorText.text = ""
        updatePreview(settings)
        AppStateStore.appendLog(
            this,
            "Settings saved: −${settings.monthOffset} months −${settings.dayOffset} days, " +
                "${settings.eventStart.format(TIME_FORMAT)}–${settings.eventEnd.format(TIME_FORMAT)}."
        )
        Toast.makeText(this, "Settings saved.", Toast.LENGTH_SHORT).show()
    }

    private fun updatePreview(settings: TrickSettings) {
        val today = LocalDate.now()
        val predicted = PredictionDate.calculate(today, settings.monthOffset, settings.dayOffset)
        previewText.text = "Example: an event on ${today.format(DATE_FORMAT)} gets its prediction on " +
            "${predicted.format(DATE_FORMAT)}, ${settings.eventStart.format(TIME_FORMAT)}–" +
            "${settings.eventEnd.format(TIME_FORMAT)}."
    }

    private fun numberInput() = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(4))
    }

    private fun letterInput() = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        filters = arrayOf(InputFilter.LengthFilter(1), InputFilter.AllCaps())
        gravity = Gravity.CENTER
    }

    private fun timeInput() = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        filters = arrayOf(InputFilter.LengthFilter(5))
        gravity = Gravity.CENTER
    }

    private fun addFieldRow(parent: LinearLayout, labelText: String, field: EditText): EditText {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = labelText
            textSize = 15f
            setTextColor(0xFF263247.toInt())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(field, LinearLayout.LayoutParams(parent.dp(110), -2))
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return field
    }

    private fun addSectionTitle(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF172033.toInt())
            setPadding(0, parent.dp(18), 0, parent.dp(8))
        })
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(0xFF263247.toInt())
        setPadding(0, dp(10), 0, 0)
    }

    private fun hint(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(0xFF586174.toInt())
    }

    private fun addButton(parent: LinearLayout, label: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            setOnClickListener { action() }
        }
        parent.addView(button, LinearLayout.LayoutParams(-1, parent.dp(50)).apply {
            bottomMargin = parent.dp(7)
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

    @Deprecated("Uses the platform permission callback for a dependency-free app.")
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
        startForegroundService(intent)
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
        statusText.text = if (active) ACTIVE_STATUS else "STATUS: Monitoring is stopped"
        permissionText.text = buildString {
            append("Calendar permission: ")
            append(if (hasCalendarPermissions()) "granted" else "not granted")
            if (Build.VERSION.SDK_INT >= 33) {
                append("\nNotification permission: ")
                append(if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) "granted" else "not granted (service can still run, but its notification may be hidden)")
            }
            append("\nInitial baseline: ")
            append(if (AppStateStore.isBaselineDone(this@ConfigurationActivity)) "ready" else "not ready")
        }
        val log = AppStateStore.getLog(this)
        logText.text = log.ifBlank { "No activity yet." }
    }

    companion object {
        const val BACK_LABEL = "← Back"
        const val START_LABEL = "1. Start Monitoring"
        const val SAVE_LABEL = "Save Settings"
        const val ACTIVE_STATUS = "STATUS: Monitoring is active"
        private const val REQUEST_PERMISSIONS = 7001
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val TIME_INPUT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
    }
}

package com.vistahive.calendarpoc

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The launcher screen: an ordinary one-note reminder. Nothing about monitoring is shown.
 * The settings button opens Configuration only after fingerprint (or phone PIN).
 */
class ReminderActivity : Activity() {
    private lateinit var noteInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F6F8.toInt())
        }
        root.padForSystemBars(root.dp(20), root.dp(16), root.dp(12), root.dp(20))

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "NotesCal"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF172033.toInt())
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        header.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_settings)
            contentDescription = SETTINGS_DESCRIPTION
            val ripple = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
            setBackgroundResource(ripple.resourceId)
            setOnClickListener { openConfiguration() }
        }, LinearLayout.LayoutParams(root.dp(48), root.dp(48)))
        root.addView(header)

        noteInput = EditText(this).apply {
            setText(NoteStore.get(this@ReminderActivity))
            hint = "Write a reminder"
            textSize = 18f
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setTextColor(0xFF172033.toInt())
            setBackgroundColor(0xFFFFFFFF.toInt())
            setPadding(root.dp(16), root.dp(16), root.dp(16), root.dp(16))
        }
        root.addView(noteInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = root.dp(12); rightMargin = root.dp(8) })

        setContentView(root)
    }

    override fun onPause() {
        saveNote()
        super.onPause()
    }

    private fun saveNote() {
        val text = noteInput.text.toString()
        if (text != NoteStore.get(this)) {
            NoteStore.set(this, text)
            ReminderNotification.refreshIfRunning(this)
        }
    }

    private fun openConfiguration() {
        saveNote()
        AuthGate.authenticator.authenticate(
            this,
            onSuccess = { startActivity(Intent(this, ConfigurationActivity::class.java)) },
            onFailure = { message ->
                if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        )
    }

    companion object {
        const val SETTINGS_DESCRIPTION = "Settings"
    }
}

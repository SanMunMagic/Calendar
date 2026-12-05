package com.vistahive.calendarpoc

import android.view.View
import android.view.WindowInsets

/**
 * Android 15 draws apps edge-to-edge. This keeps content clear of the status bar,
 * navigation bar and keyboard by adding their size to the view's own padding.
 */
fun View.padForSystemBars(left: Int, top: Int, right: Int, bottom: Int) {
    setOnApplyWindowInsetsListener { view, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
        insets
    }
}

fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

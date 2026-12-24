package com.example.rule34video

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Lets the screen draw behind the status bar. onHeight receives the bar's height so
 * headers can start below it, while scrolling content passes underneath.
 */
@Suppress("DEPRECATION")
fun Activity.drawBehindStatusBar(target: View, onHeight: (Int) -> Unit) {
    window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    // Slight shade so the clock and icons stay readable over thumbnails
    window.statusBarColor = 0x66000000
    ViewCompat.setOnApplyWindowInsetsListener(target) { _, insets ->
        onHeight(insets.getInsets(WindowInsetsCompat.Type.statusBars()).top)
        insets
    }
}

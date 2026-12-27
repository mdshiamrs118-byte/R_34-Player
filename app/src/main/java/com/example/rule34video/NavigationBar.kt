package com.example.rule34video

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Lets the screen draw behind the navigation bar. Views tagged "bottomInset" get extra
 * scrolling room, and the floating buttons move up above the system's own.
 */
@Suppress("DEPRECATION")
fun Activity.drawBehindNavigationBar() {
    window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    window.navigationBarColor = 0
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

    // Sizes from the layout files, so the bar's height is never added twice
    val original = mutableMapOf<View, Int>()

    fun apply(view: View, height: Int) {
        if (view.id == R.id.bottomNav && view.layoutParams.height != -1) {
            val params = view.layoutParams as ViewGroup.MarginLayoutParams
            params.bottomMargin = original.getOrPut(view) { params.bottomMargin } + height
            view.layoutParams = params
            return
        }
        if (view.tag == "bottomInset") {
            view.updatePadding(bottom = original.getOrPut(view) { view.paddingBottom } + height)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) apply(view.getChildAt(i), height)
        }
    }

    val content = findViewById<View>(android.R.id.content)
    ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
        val bar = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
        // In landscape the bar can sit at the side, where nothing should go under it
        view.updatePadding(left = bar.left, right = bar.right)
        apply(view, bar.bottom)
        insets
    }
}

package com.example.rule34video

import android.content.res.ColorStateList
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat

/** The floating Home / Search / Settings buttons, shared by both screens. */
class BottomBar(private val view: View, onClick: (Int) -> Unit) {
    private val ids = listOf(R.id.navHome, R.id.navSearch, R.id.navSettings)
    private var shown = true

    init {
        for (id in ids) view.findViewById<View>(id).setOnClickListener { onClick(id) }
        highlight(0)
    }

    fun highlight(selected: Int) {
        for (id in ids) {
            val button = view.findViewById<TextView>(id)
            button.isSelected = id == selected
            val color = ContextCompat.getColor(view.context, R.color.white)
            button.setTextColor(color)
            TextViewCompat.setCompoundDrawableTintList(button, ColorStateList.valueOf(color))
        }
    }

    fun show(visible: Boolean) {
        // The left rail stays put; only the bottom buttons hide
        if ((view as LinearLayout).orientation == LinearLayout.VERTICAL) return
        if (visible == shown) return
        shown = visible
        val distance = view.height + 48 * view.resources.displayMetrics.density
        view.animate().translationY(if (visible) 0f else distance).setDuration(200).start()
    }
}

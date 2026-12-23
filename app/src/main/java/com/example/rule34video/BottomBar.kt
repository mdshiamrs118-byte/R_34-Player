package com.example.rule34video

import android.content.Intent
import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat

/** The floating Home / Search / Settings buttons, shared by both screens. */
class BottomBar(private val view: View, onClick: (Int) -> Unit) {
    private val ids = listOf(R.id.navHome, R.id.navSearch, R.id.navTags, R.id.navSettings)
    private var shown = true

    init {
        for (id in ids) view.findViewById<View>(id).setOnClickListener {
            // Tags is its own screen, reached the same way from everywhere
            if (id == R.id.navTags) {
                view.context.startActivity(
                    Intent(view.context, TagsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            } else {
                onClick(id)
            }
        }
        highlight(0)
    }

    fun highlight(selected: Int) {
        for (id in ids) {
            val button = view.findViewById<TextView>(id)
            val color = ContextCompat.getColor(view.context, if (id == selected) R.color.accent else R.color.white)
            button.setTextColor(color)
            TextViewCompat.setCompoundDrawableTintList(button, ColorStateList.valueOf(color))
        }
    }

    fun show(visible: Boolean) {
        if (visible == shown) return
        shown = visible
        val distance = view.height + 48 * view.resources.displayMetrics.density
        view.animate().translationY(if (visible) 0f else distance).setDuration(200).start()
    }
}

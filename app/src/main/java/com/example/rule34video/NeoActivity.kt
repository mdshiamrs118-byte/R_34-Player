package com.example.rule34video

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import java.util.Collections
import java.util.WeakHashMap

private val styled: MutableSet<View> = Collections.newSetFromMap(WeakHashMap<View, Boolean>())

/** Gives plain buttons, fields, switches and boxes the same bordered, shadowed look as the other pages. */
fun neoStyle(view: View) {
    val context = view.context
    if (view !in styled) when {
        view is SwitchCompat -> {
            styled.add(view)
            val checked = intArrayOf(android.R.attr.state_checked)
            view.thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(Color.BLACK, Color.WHITE))
            view.trackTintList = ColorStateList(arrayOf(checked, intArrayOf()),
                intArrayOf(Color.parseColor("#00F0B5"), Color.parseColor("#777777")))
            view.background = context.hardShadow(Color.WHITE, 10f, 3f, 4f)
            view.setPadding(context.dp(12), context.dp(8), context.dp(14), context.dp(12))
            view.setTextColor(Color.BLACK)
            spaced(view)
        }
        view is CompoundButton -> {
            styled.add(view)
            view.buttonTintList = ColorStateList.valueOf(Color.BLACK)
            view.setTextColor(Color.BLACK)
        }
        view is Button -> {
            styled.add(view)
            if (view is MaterialButton) {
                view.backgroundTintList = null
                view.insetTop = 0
                view.insetBottom = 0
            }
            view.background = context.hardShadow(Color.parseColor("#5CE1E6"), 7f, 2.5f, 2.5f)
            view.setTextColor(Color.BLACK)
            view.isAllCaps = true
            view.stateListAnimator = null
            view.sink()
            spaced(view)
        }
        view is EditText -> {
            styled.add(view)
            view.background = context.hardShadow(Color.WHITE, 8f, 2.5f, 0f)
            view.setTextColor(Color.BLACK)
            view.setPadding(context.dp(12), context.dp(10), context.dp(14), context.dp(13))
            spaced(view)
        }
        view is Spinner -> {
            styled.add(view)
            view.background = context.hardShadow(Color.WHITE, 9f, 3f, 3f)
            view.setPadding(context.dp(6), context.dp(6), context.dp(9), context.dp(9))
            spaced(view)
        }
        view is LinearLayout && view.background is GradientDrawable -> {
            styled.add(view)
            view.background = context.hardShadow(Color.WHITE, 12f, 3f, 4f)
            view.setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(14))
            spaced(view)
        }
    }
    if (view is ViewGroup && view !is Spinner) for (i in 0 until view.childCount) neoStyle(view.getChildAt(i))
}

private fun spaced(view: View) {
    val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
    params.topMargin = maxOf(params.topMargin, view.context.dp(8))
    view.layoutParams = params
}

/** A settings screen: adds the shared banner and styles everything, including what loads later. */
open class NeoActivity : ScaledActivity() {
    /** Off for screens that draw their own controls. */
    protected open val autoStyle: Boolean get() = true

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val scroll = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? ScrollView ?: return
        val content = scroll.getChildAt(0) ?: return
        scroll.removeView(content)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageBanner(page) { finish() }
        content.setPadding(dp(12), dp(8), dp(12), dp(32))
        page.addView(content, -1, -2)
        scroll.addView(page)
        scroll.viewTreeObserver.addOnGlobalLayoutListener { if (autoStyle) neoStyle(content) }
    }
}

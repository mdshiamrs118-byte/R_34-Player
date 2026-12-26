package com.example.rule34video

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

val BG = Color.parseColor("#222A32")
val CARD = Color.parseColor("#2E363E")
val CHIP = Color.parseColor("#424B54")
val ON = Color.parseColor("#EB7970")
val RED = Color.parseColor("#D05F5F")
val FIELD = Color.parseColor("#1A1F26")
val MUTED = Color.parseColor("#8A99A8")

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.round(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(6).toFloat() }

fun ViewGroup.box(color: Int = 0, row: Boolean = false, top: Int = 8): LinearLayout = LinearLayout(context).also {
    it.orientation = if (row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
    it.gravity = Gravity.CENTER_VERTICAL
    if (color != 0) { it.background = context.round(color); val p = context.dp(8); it.setPadding(p, p, p, p) }
    addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })
}

fun ViewGroup.label(value: String, size: Float = 14f, color: Int = Color.WHITE, bold: Boolean = false): TextView =
    TextView(context).also {
        it.text = value; it.textSize = size; it.setTextColor(color)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        it.setPadding(0, context.dp(3), 0, context.dp(3))
        addView(it)
    }

fun ViewGroup.pill(value: String, color: Int = CHIP, weight: Float = 0f, click: () -> Unit): TextView =
    label(value, 14f, Color.WHITE, true).also {
        it.gravity = Gravity.CENTER
        it.background = context.round(color)
        it.setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
        it.layoutParams = LinearLayout.LayoutParams(if (weight > 0) 0 else -2, -2, weight)
            .apply { setMargins(context.dp(2), context.dp(4), context.dp(2), context.dp(4)) }
        it.setOnClickListener { click() }
    }

fun ViewGroup.field(hintText: String): EditText = EditText(context).also {
    it.hint = hintText; it.textSize = 14f
    it.setTextColor(Color.WHITE); it.setHintTextColor(MUTED)
    it.background = context.round(FIELD)
    val p = context.dp(12); it.setPadding(p, p, p, p)
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

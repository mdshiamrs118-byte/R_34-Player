package com.example.rule34video

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

val BG = Color.parseColor("#FFE966")
val CARD = Color.parseColor("#FFFFFF")
val CHIP = Color.parseColor("#FFFFFF")
val ON = Color.parseColor("#00F0B5")
val RED = Color.parseColor("#FF5CA8")
val FIELD = Color.parseColor("#FFFFFF")
val MUTED = Color.parseColor("#333333")

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.round(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(7).toFloat(); setStroke(dp(2), Color.BLACK) }

fun android.view.View.sink() {
    stateListAnimator = android.animation.AnimatorInflater.loadStateListAnimator(context, R.animator.sink)
}

/** A bordered box with a solid offset shadow that shrinks while pressed. */
fun Context.hardShadow(color: Int, radius: Float, border: Float, shadow: Float): android.graphics.drawable.Drawable {
    val unit = resources.displayMetrics.density
    fun shape(fill: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = radius * unit; setStroke((border * unit).toInt(), Color.BLACK)
    }
    fun layers(move: Float) = android.graphics.drawable.LayerDrawable(arrayOf(shape(Color.BLACK), shape(color))).apply {
        val o = (shadow * unit).toInt()
        val p = (move * unit).toInt()
        setLayerInset(0, o - p, o - p, p, p)
        setLayerInset(1, 0, 0, o, o)
    }
    return android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), layers(minOf(1.5f, shadow)))
        addState(intArrayOf(), layers(0f))
    }
}

fun Context.neo(color: Int, radius: Int = 7) = hardShadow(color, radius.toFloat(), 2f, 3f)

fun ViewGroup.box(color: Int = 0, row: Boolean = false, top: Int = 8): LinearLayout = LinearLayout(context).also {
    it.orientation = if (row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
    it.gravity = Gravity.CENTER_VERTICAL
    if (color != 0) { it.background = context.round(color); val p = context.dp(8); it.setPadding(p, p, p, p) }
    addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })
}

fun ViewGroup.label(value: String, size: Float = 14f, color: Int = Color.BLACK, bold: Boolean = false): TextView =
    TextView(context).also {
        it.text = value; it.textSize = size; it.setTextColor(color)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        it.setPadding(0, context.dp(3), 0, context.dp(3))
        addView(it)
    }

fun ViewGroup.pill(value: String, color: Int = CHIP, weight: Float = 0f, click: () -> Unit): TextView =
    label(value, 14f, Color.BLACK, true).also {
        it.gravity = Gravity.CENTER
        it.background = context.neo(color)
        it.setPadding(context.dp(12), context.dp(10), context.dp(15), context.dp(13))
        it.layoutParams = LinearLayout.LayoutParams(if (weight > 0) 0 else -2, -2, weight)
            .apply { setMargins(context.dp(2), context.dp(4), context.dp(2), context.dp(4)) }
        it.setOnClickListener { click() }
        it.sink()
    }

fun ViewGroup.field(hintText: String): EditText = EditText(context).also {
    it.hint = hintText; it.textSize = 14f
    it.setTextColor(Color.BLACK); it.setHintTextColor(MUTED)
    it.background = context.round(FIELD)
    val p = context.dp(12); it.setPadding(p, p, p, p)
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

fun ViewGroup.backButton(click: () -> Unit): android.view.View = android.view.View(context).also {
    it.setBackgroundResource(R.drawable.back_box)
    it.sink()
    it.contentDescription = "Back"
    it.setOnClickListener { click() }
    addView(it, android.view.ViewGroup.MarginLayoutParams(context.dp(32), context.dp(32)))
}

/** Back button with a title beside it. */
fun ViewGroup.backRow(title: String, click: () -> Unit): LinearLayout = box(row = true).also {
    it.backButton(click)
    it.label("   $title", 18f, Color.BLACK, true)
}

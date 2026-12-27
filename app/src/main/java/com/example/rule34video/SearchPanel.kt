package com.example.rule34video

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.rule34video.data.Suggestion
import com.example.rule34video.data.Suggestions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Matching tags, your tags and search history, shown over the results while searching. */
class SearchPanel(
    private val scroll: ScrollView,
    private val scope: CoroutineScope,
    private val onPick: (String) -> Unit,
    private val myTags: () -> List<String>,
    private val openTags: () -> Unit
) {
    private val context = scroll.context
    private val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
    }
    private var job: Job? = null

    init {
        scroll.addView(body)
    }

    fun show(text: String) {
        scroll.visibility = View.VISIBLE
        job?.cancel()
        render(text, null)
        if (text.length < 2) return
        job = scope.launch {
            delay(250) // Wait for a pause in typing
            render(text, Suggestions.fetch(text))
        }
    }

    fun hide() {
        job?.cancel()
        scroll.visibility = View.GONE
    }

    fun setTopInset(height: Int) {
        scroll.setPadding(0, height, 0, scroll.paddingBottom)
    }

    private fun render(text: String, found: List<Suggestion>?) {
        body.removeAllViews()
        matching(text, found)

        val tags = myTags()
        if (tags.isNotEmpty()) {
            body.label("YOUR TAGS", 12f, Color.BLACK, true)
            var row = body.box(row = true, top = 4)
            var used = 0
            tags.take(12).forEachIndexed { index, name ->
                // Wrap by length, about 32 characters to a line
                if (used + name.length > 32 && used > 0) { row = body.box(row = true, top = 4); used = 0 }
                used += name.length + 4
                val color = listOf("#FF5CA8", "#00F0B5", "#FFFFFF")[index % 3]
                row.addView(chip(name, color, 6).apply { setOnClickListener { onPick(name) } }, wrap(6))
            }
        }

        val past = SearchHistory.all(context).filter { it.contains(text, ignoreCase = true) }.take(8)
        val head = body.box(row = true, top = 14)
        head.addView(title("HISTORY"), LinearLayout.LayoutParams(0, -2, 1f))
        if (past.isNotEmpty()) head.addView(chip("Clear", "#FFFFFF", 5).apply {
            setOnClickListener {
                SearchHistory.all(context).forEach { SearchHistory.remove(context, it) }
                render(text, found)
            }
        }, wrap(0))
        if (past.isEmpty()) body.label("No search history", 12f, Color.BLACK, true)
        past.forEach { query ->
            val card = card(body, "#FFFFFF", 8, 8)
            card.addView(title("🕘 $query"), LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(chip("✕", "#FFE966", 4).apply {
                setOnClickListener { SearchHistory.remove(context, query); render(text, found) }
            }, wrap(0))
            card.setOnClickListener { onPick(query) }
        }

        val hint = body.label("Press ENTER or tap a tag card to see results.", 11f, Color.BLACK, true)
        hint.gravity = Gravity.CENTER
        hint.setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        hint.background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = context.dp(10).toFloat()
            setStroke(context.dp(2), Color.BLACK, context.dp(6).toFloat(), context.dp(4).toFloat())
        }
        (hint.layoutParams as LinearLayout.LayoutParams).apply { width = -1; topMargin = context.dp(12) }
    }

    private fun matching(text: String, found: List<Suggestion>?) {
        val panel = card(body, "#FFFFFF", 12, 0)
        panel.orientation = LinearLayout.VERTICAL
        val head = panel.box(row = true, top = 0)
        head.addView(title("MATCHING TAGS"), LinearLayout.LayoutParams(0, -2, 1f))
        if (found != null) head.addView(title(found.size.toString()))

        found?.take(8)?.chunked(2)?.forEachIndexed { line, pair ->
            val row = panel.box(row = true, top = 8)
            pair.forEachIndexed { column, item ->
                val cell = card(row, if (column == 0) "#FFE966" else "#00F0B5", 8, 0)
                (cell.layoutParams as LinearLayout.LayoutParams).apply {
                    width = 0; weight = 1f
                    if (column == 0) rightMargin = context.dp(7)
                }
                val name = if (item.badge == "T") "#" + item.title else item.title
                cell.addView(title(name).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                    LinearLayout.LayoutParams(0, -2, 1f))
                val count = item.detail.substringAfter("• ", "").substringBefore(" videos")
                if (count.isNotEmpty()) cell.addView(title(count).apply { textSize = 9f })
                cell.setOnClickListener { onPick(item.title) }
            }
            if (pair.size == 1) row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        }
        if (text.isEmpty()) panel.label("Type to see matching tags", 11f, Color.BLACK, true)
        else if (found != null && found.isEmpty()) panel.label("No matching tags. Press GO to search.", 11f, Color.BLACK, true)

        val button = panel.label("TAGS  →", 11f, Color.parseColor("#FFE966"), true)
        button.gravity = Gravity.CENTER
        button.setPadding(0, context.dp(10), 0, context.dp(10))
        button.background = shape("#000000", 8)
        (button.layoutParams as LinearLayout.LayoutParams).apply { width = -1; topMargin = context.dp(10) }
        button.setOnClickListener { openTags() }
    }

    private fun shape(color: String, radius: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(color))
        cornerRadius = context.dp(radius).toFloat()
        setStroke(context.dp(2), Color.BLACK)
    }

    /** A bordered box with a hard black shadow down and to the right. */
    private fun shadow(color: String, radius: Int): LayerDrawable {
        val offset = context.dp(3)
        return LayerDrawable(arrayOf(shape("#000000", radius), shape(color, radius))).apply {
            setLayerInset(0, offset, offset, 0, 0)
            setLayerInset(1, 0, 0, offset, offset)
        }
    }

    private fun card(parent: LinearLayout, color: String, radius: Int, top: Int): LinearLayout {
        val card = parent.box(row = true, top = top)
        card.background = shadow(color, radius)
        card.setPadding(context.dp(9), context.dp(9), context.dp(12), context.dp(12))
        return card
    }

    private fun title(value: String) = TextView(context).apply {
        text = value; textSize = 12f; setTextColor(Color.BLACK)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun chip(value: String, color: String, radius: Int) = title(value).apply {
        background = shadow(color, radius)
        setPadding(context.dp(9), context.dp(5), context.dp(12), context.dp(8))
    }

    private fun wrap(end: Int) = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(end) }
}

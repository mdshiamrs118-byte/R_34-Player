package com.example.rule34video

import android.content.Intent
import androidx.recyclerview.widget.GridLayoutManager
import android.widget.ScrollView
import android.widget.PopupWindow
import android.widget.LinearLayout
import android.view.Gravity
import android.util.TypedValue
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.os.Bundle
import androidx.core.view.updatePadding
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Tag
import com.example.rule34video.data.TagWiki
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

class TagsActivity : ScaledActivity() {

    private val tags = mutableListOf<Tag>()
    private var group = ""
    private var query = ""
    private var az = false
    private var letter = ""
    private var offset = 0
    private var job: Job? = null
    private var loading = false
    private var ended = false

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val card = LinearLayout(parent.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(7), dp(11), dp(10))
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
                sink()
            }
            card.addView(text("", 10.5f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(text("", 9f).apply {
                background = GradientDrawable().apply {
                    setColor(Color.WHITE); cornerRadius = dp(4).toFloat(); setStroke(dp(2), Color.BLACK)
                }
                setPadding(dp(4), dp(1), dp(4), dp(1))
            })
            return object : RecyclerView.ViewHolder(card) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tag = tags[position]
            val card = holder.itemView as LinearLayout
            val color = when {
                (position + 1) % 3 == 0 -> "#FF5CA8"
                (position + 1) % 2 == 0 -> "#00F0B5"
                else -> "#FFE966"
            }
            card.background = hardShadow(Color.parseColor(color), 8f, 2.5f, 3f)
            (card.getChildAt(0) as TextView).text = "#${tag.name}"
            val count = card.getChildAt(1) as TextView
            count.visibility = if (tag.videos < 0) View.GONE else View.VISIBLE
            count.text = when {
                tag.videos >= 1000 -> "%.1fK".format(tag.videos / 1000f)
                else -> tag.videos.toString()
            }
            card.setOnClickListener {
                SearchHistory.add(this@TagsActivity, tag.name)
                startActivity(
                    Intent(this@TagsActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_QUERY, tag.name)
                )
            }
            card.setOnLongClickListener {
                explain(card, tag)
                true
            }
        }

        override fun getItemCount() = tags.size
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tags)
        drawBehindNavigationBar()

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        val tagsHeader = findViewById<View>(R.id.tagsHeader)
        drawBehindStatusBar(tagsHeader) { tagsHeader.updatePadding(top = it) }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        val manager = GridLayoutManager(this, 2)
        list.layoutManager = manager
        list.adapter = adapter
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0 && manager.findLastVisibleItemPosition() >= tags.size - 10) load(false)
            }
        })
        findViewById<View>(R.id.tvStatus).setOnClickListener {
            ended = false
            load(tags.isEmpty())
        }

        findViewById<EditText>(R.id.searchInput).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val text = s.toString().trim()
                if (text == query) return
                query = text
                load(true, 300)
            }
        })

        drawFilters()

        load(true)
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
        setTextColor(Color.BLACK)
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
        includeFontPadding = false
    }

    /** A filter button; the chosen one changes colour and sits pressed into its shadow. */
    private fun choice(label: String, on: Boolean, active: String, idle: String, size: Float, radius: Float,
                       shadow: Float, click: () -> Unit) = text(label, size).apply {
        gravity = Gravity.CENTER
        val depth = if (on) shadow / 2 else shadow
        background = hardShadow(Color.parseColor(if (on) active else idle), radius, 2f, depth)
        setPadding(dp(10), 0, dp(12), dp(2))
        sink()
        setOnClickListener { click() }
    }

    private fun drawFilters() {
        val groups = findViewById<LinearLayout>(R.id.groupRow)
        groups.removeAllViews()
        for ((slug, label) in GROUPS) {
            val name = label.substringBefore("  ") + " (" + label.substringAfter("  ") + ")"
            groups.addView(choice(name, group == slug, "#FF5CA8", "#FFE966", 10f, 14f, 2f) {
                group = slug; drawFilters(); load(true)
            }, LinearLayout.LayoutParams(-2, dp(26)).apply { marginEnd = dp(6) })
        }
        val modes = findViewById<LinearLayout>(R.id.modeRow)
        modes.removeAllViews()
        for ((label, byName) in listOf("MOST USED" to false, "A-Z" to true)) {
            modes.addView(choice(label, az == byName, "#FFE966", "#FFFFFF", 10.5f, 8f, 3f) {
                az = byName; if (!byName) letter = ""; drawFilters(); load(true)
            }, LinearLayout.LayoutParams(0, dp(33), 1f).apply { marginEnd = if (byName) 0 else dp(5) })
        }
        findViewById<View>(R.id.letterStrip).visibility = if (az) View.VISIBLE else View.GONE
        val letters = findViewById<LinearLayout>(R.id.letterRow)
        letters.removeAllViews()
        for (value in listOf("ALL") + ('A'..'Z').map { it.toString() }) {
            val chosen = letter == if (value == "ALL") "" else value
            letters.addView(choice(value, chosen, "#FF5CA8", "#FFFFFF", 10f, 5f, 1.5f) {
                letter = if (value == "ALL") "" else value; drawFilters(); load(true)
            }.apply { minWidth = dp(26); setPadding(dp(4), 0, dp(5), dp(1)) },
                LinearLayout.LayoutParams(-2, dp(26)).apply { marginEnd = dp(4) })
        }
    }

    /** The explanation card shown under a tag on long press. */
    private fun explain(anchor: View, tag: Tag) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = hardShadow(Color.WHITE, 10f, 3f, 4f)
            setPadding(dp(11), dp(11), dp(15), dp(15))
        }
        card.addView(text("#${tag.name}", 12f))
        card.addView(text(tag.detail.ifBlank { "No explanation for this tag yet." }, 11f).apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, 0)
        })
        if (tag.videos >= 0) card.addView(text("${NumberFormat.getIntegerInstance().format(tag.videos)} videos", 9.5f)
            .apply { setPadding(0, dp(7), 0, 0) })
        // A very long explanation scrolls inside the card
        val scroll = ScrollView(this).apply { addView(card) }
        PopupWindow(scroll, dp(230), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            showAsDropDown(anchor, 0, dp(4))
        }
    }

    private fun load(reset: Boolean, wait: Long = 0) {
        if (!reset && (loading || ended)) return
        job?.cancel()
        loading = true
        if (reset) {
            ended = false
            offset = 0
            tags.clear()
            adapter.notifyDataSetChanged()
        }
        status("Loading…")
        job = lifecycleScope.launch {
            delay(wait)
            try {
                val page = TagWiki.load(group, query, az, letter, offset)
                offset += page.received
                findViewById<TextView>(R.id.tvTotal).text = page.total.toString()
                val known = tags.map { it.key }.toSet()
                val fresh = page.tags.filterNot { it.key in known }
                ended = page.received == 0 || offset >= page.total
                val start = tags.size
                tags.addAll(fresh)
                adapter.notifyItemRangeInserted(start, fresh.size)
                status(if (tags.isEmpty()) "No tags found" else "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ended = true
                status("Load failed: ${e.message}. Tap to retry.")
            }
            loading = false
        }
    }

    private fun status(text: String) {
        val view = findViewById<TextView>(R.id.tvStatus)
        view.text = text
        view.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    private companion object {
        val GROUPS = listOf(
            "" to "All  10,961", "body" to "Body  1,682", "positions" to "Positions  796",
            "moments" to "Moments  149", "camera" to "Camera  68", "motion" to "Motion  53",
            "sizes" to "Sizes  129", "style" to "Style  661", "characters" to "Characters  4,818",
            "categories" to "Categories  2,423", "other" to "Other  182"
        )
    }
}

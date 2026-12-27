package com.example.rule34video

import android.content.Intent
import android.util.TypedValue
import android.graphics.drawable.LayerDrawable
import android.graphics.Typeface
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.load.model.GlideUrl
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

open class UploadsActivity : ScaledActivity() {
    private lateinit var list: LinearLayout
    private var path = "my/videos/"
    private var job: Job? = null
    private val checks = Semaphore(3)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(BG) }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(32)) }
        scroll.addView(column)
        setContentView(scroll)
        banner(column)
        val body = column.box(top = 0)
        body.setPadding(dp(12), dp(8), dp(12), 0)
        body.setPadding(dp(12), dp(12), dp(12), 0)
        build(body)
    }

    protected open fun build(body: LinearLayout) {
        val cta = button("+ UPLOAD VIDEO", ON, 12.5f, 10f, 3f, 4f) { startActivity(Intent(this, UploadActivity::class.java)) }
        body.addView(cta, LinearLayout.LayoutParams(-1, dp(47)))
        val tabs = LinearLayout(this)
        body.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val names = listOf("Videos" to "my/videos/", "Comments" to "my/videos/comments/",
            "Removed" to "my/videos/comments/removed/")
        fun drawTabs() {
            tabs.removeAllViews()
            for ((title, target) in names) {
                val text = totals[target]?.let { "$title ($it)" } ?: title
                val tab = button(text, if (path == target) RED else CARD, 9.5f, 8f, 2.5f, 2.5f) {
                    path = target; drawTabs(); load()
                }
                tabs.addView(tab, LinearLayout.LayoutParams(0, dp(33), 1f).apply {
                    if (target != names.last().second) marginEnd = dp(4)
                })
            }
        }
        redraw = ::drawTabs
        drawTabs()
        countOthers()
        val search = body.field("🔍  Search by title")
        search.background = hard(CARD, 9f, 3f, 3f)
        search.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f)
        search.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        search.includeFontPadding = false
        search.setSingleLine()
        search.setPadding(dp(12), 0, dp(12), dp(3))
        search.layoutParams = LinearLayout.LayoutParams(-1, dp(39)).apply { topMargin = dp(10) }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) {
                for (i in 1 until list.childCount) list.getChildAt(i).let {
                    it.visibility = if (it.tag.toString().contains(s, true)) View.VISIBLE else View.GONE
                }
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        list = body.box(top = 0)
    }

    private val totals = mutableMapOf<String, Int>()
    private var redraw: () -> Unit = {}

    private fun countOthers() {
        for (other in listOf("my/videos/comments/", "my/videos/comments/removed/")) lifecycleScope.launch {
            try {
                val doc = Jsoup.parse(VideoRepository().html(Http.SITE + other), Http.SITE)
                totals[other] = doc.select("[data-rdm-items] > *, [id$=_items] > .item").size
                redraw()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The tab just shows without a number
            }
        }
    }

    private fun banner(column: LinearLayout) {
        fun source(url: String) = GlideUrl(url, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
        val name = intent.getStringExtra("name").orEmpty()
        val frame = FrameLayout(this)
        frame.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(android.graphics.Color.parseColor("#FF5CA8"), android.graphics.Color.parseColor("#5CE1E6")))
        column.addView(frame, LinearLayout.LayoutParams(-1, dp(78)))
        val cover = intent.getStringExtra("cover").orEmpty()
        if (cover.isNotEmpty()) ImageView(this).let {
            it.scaleType = ImageView.ScaleType.CENTER_CROP
            frame.addView(it, -1, -1)
            Glide.with(this).load(source(cover)).into(it)
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0) }
        frame.addView(row, -1, -1)
        row.backButton { finish() }
        val face = ImageView(this)
        row.addView(face, LinearLayout.LayoutParams(dp(55), dp(55)).apply { marginStart = dp(12) })
        face.background = LayerDrawable(arrayOf(
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.BLACK) },
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.BLACK) }
        )).apply { setLayerInset(0, dp(3), dp(3), 0, 0); setLayerInset(1, 0, 0, dp(3), dp(3)) }
        face.setPadding(dp(3), dp(3), dp(6), dp(6))
        val avatar = intent.getStringExtra("avatar").orEmpty()
        Glide.with(this).load(if (avatar.isEmpty()) null else source(avatar))
            .placeholder(R.drawable.logo).error(R.drawable.logo).circleCrop().into(face)
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        for ((value, size) in listOf(name to 16f, "Creator" to 11f)) info.label(value, size, bold = true)
            .setShadowLayer(6f, 0f, 0f, android.graphics.Color.WHITE)
        val grid = View(this).apply { setBackgroundResource(R.drawable.grid_button); contentDescription = "Menu" }
        grid.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java).putExtra("menu", true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        row.addView(grid, LinearLayout.LayoutParams(dp(32), dp(32)))
        column.addView(View(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }, -1, dp(3))
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    protected open fun load() {
        job?.cancel()
        list.removeAllViews()
        val message = list.label("Loading…", 12f, MUTED)
        val wanted = path
        job = lifecycleScope.launch {
            try {
                var page = 1
                var pages = 1
                var count = 0
                do {
                    val more = if (page > 1) "?from_my_videos=$page" else ""
                    val doc = Jsoup.parse(VideoRepository().html(Http.SITE + wanted + more), Http.SITE)
                    pages = doc.selectFirst("[data-rdm-of]")?.attr("data-rdm-of")?.toIntOrNull() ?: 1
                    val rows = if (wanted == "my/videos/") doc.select("[data-rdm-item]")
                    else doc.select("[data-rdm-items] > *, [id$=_items] > .item")
                    rows.forEach { if (wanted == "my/videos/") video(it) else list.box(CARD).apply { tag = it.text(); label(it.text()) } }
                    count += rows.size
                    page++
                } while (page <= pages && wanted == "my/videos/")
                totals[wanted] = count
                redraw()
                message.text = if (count == 0) "Nothing here" else ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.text = "Load failed: ${e.message}"
            }
        }
    }

    private fun video(row: Element) {
        val id = row.attr("data-id")
        val title = row.attr("data-title")
        val seconds = row.attr("data-dur").toIntOrNull() ?: 0
        val length = "${seconds / 60}:${"%02d".format(seconds % 60)}"
        val badge = row.select(".ma-badge").text().uppercase()
        val info = row.select(".ma-row__m > span:not(.ma-badge)").eachText().joinToString(" · ")
        val card = list.box(CARD, top = 12)
        card.background = hard(CARD, 10f, 3f, 4f)
        card.setPadding(dp(10), dp(10), dp(14), dp(14))
        card.tag = title
        val top = card.box(row = true, top = 0)
        val frame = FrameLayout(this).apply {
            background = outline(CHIP, 8f, 2.5f)
            foreground = outline(0, 8f, 2.5f)
            clipToOutline = true
        }
        top.addView(frame, LinearLayout.LayoutParams(dp(126), dp(71)).apply { rightMargin = dp(10) })
        row.selectFirst(".ma-thumb img")?.let { img ->
            val source = img.absUrl("data-rd-src").ifEmpty { img.absUrl("data-original") }.ifEmpty { img.absUrl("src") }
            val view = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            frame.addView(view, -1, -1)
            Glide.with(this).load(source).into(view)
        }
        val time = plain(length, 10f, android.graphics.Color.WHITE)
        time.background = GradientDrawable().apply { setColor(android.graphics.Color.BLACK); cornerRadius = px(4f) }
        time.setPadding(dp(6), dp(2), dp(6), dp(2))
        frame.addView(time, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, px(8.5f).toInt(), px(8.5f).toInt()) })
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top.addView(text, LinearLayout.LayoutParams(0, -2, 1f))
        text.gravity = Gravity.CENTER_VERTICAL
        text.minimumHeight = dp(71)
        text.addView(plain(title.uppercase(), 12f))
        (text.getChildAt(0).layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(4)
        val owner = intent.getStringExtra("name").orEmpty()
        val state = if (badge == "LIVE") "" else badge
        text.addView(plain(listOf(owner, state, info).filter { it.isNotEmpty() }.joinToString(" • "), 10f, MUTED))
        row.select(".ma-row__note").forEach { text.label(it.text(), 12f, MUTED) }
        // Dashed line above the actions
        card.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.LINE
                setStroke(dp(2), android.graphics.Color.BLACK, dp(5).toFloat(), dp(3).toFloat())
            }
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }, LinearLayout.LayoutParams(-1, dp(2)).apply { topMargin = dp(8); bottomMargin = dp(7) })
        val actions = card.box(row = true, top = 0)
        fun action(label: String, color: Int, click: () -> Unit) = button(label, color, 10f, 6f, 2f, 2f, click).also {
            actions.addView(it, LinearLayout.LayoutParams(0, dp(29), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
        val stats = action("📊 STATS", CARD) {
            startActivity(Intent(this, StatsActivity::class.java).putExtra("id", id))
        }
        if (badge != "LIVE") {
            // Preview or moderation videos only sometimes have stats, so ask the website
            stats.visibility = View.GONE
            lifecycleScope.launch {
                if (hasStats(id)) stats.visibility = View.VISIBLE
            }
        }
        if (badge != "PROCESSING") {
            action("✎ EDIT", CARD) {
                startActivity(Intent(this, UploadActivity::class.java).putExtra("edit", id))
            }
        }
        action("🗑 DELETE", RED) {
            dialog("Delete $title?").setMessage("This removes it from the site.")
                .setPositiveButton("Delete") { _, _ -> delete(id) }
                .setNegativeButton("Cancel", null).show()
        }
    }

    protected fun px(value: Float) = value * resources.displayMetrics.density

    protected fun outline(color: Int, radius: Float, border: Float) = GradientDrawable().apply {
        setColor(color); cornerRadius = px(radius); setStroke(px(border).toInt(), android.graphics.Color.BLACK)
    }

    /** The HTML's solid offset shadow, at its exact size. */
    protected fun hard(color: Int, radius: Float, border: Float, shadow: Float) = LayerDrawable(
        arrayOf(outline(android.graphics.Color.BLACK, radius, border), outline(color, radius, border))
    ).apply {
        val o = px(shadow).toInt()
        setLayerInset(0, o, o, 0, 0)
        setLayerInset(1, 0, 0, o, o)
    }

    // Sized in dp like the HTML, so the phone's font size setting can't stretch the layout
    protected fun plain(value: String, size: Float, color: Int = android.graphics.Color.BLACK) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
        setTextColor(color)
        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    protected fun button(label: String, color: Int, size: Float, radius: Float, border: Float, shadow: Float,
                       click: () -> Unit) = plain(label, size).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        background = hard(color, radius, border, shadow)
        setPadding(0, 0, px(shadow).toInt(), px(shadow).toInt())
        setOnClickListener { click() }
    }

    private suspend fun hasStats(id: String): Boolean = checks.withPermit {
        try {
            val html = VideoRepository().html("${Http.SITE}my/stats/$id/?period=all")
            Jsoup.parse(html).selectFirst(".vs-tiles") != null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun delete(id: String) {
        lifecycleScope.launch {
            val error = Account.send(
                "${Http.SITE}my/videos/", "function" to "get_block",
                "block_id" to "list_videos_my_uploaded_videos",
                "action" to "delete_from_uploaded", "delete[]" to id
            )
            Toast.makeText(this@UploadsActivity, error ?: "Delete sent", Toast.LENGTH_LONG).show()
            load()
        }
    }

    private fun dialog(title: String) = AlertDialog.Builder(this).setTitle(title)
}

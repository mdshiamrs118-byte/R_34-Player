package com.example.rule34video

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

private val GREEN = Color.parseColor("#39BF91")

class StatsActivity : AppCompatActivity() {
    private lateinit var column: LinearLayout
    private var period = "28"
    private var job: Job? = null
    private var sort = ""
    private var query = ""
    private val id: String? get() = intent.getStringExtra("id")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(8), dp(6), dp(32)) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(BG); addView(column) })
        load()
    }

    private fun load() {
        job?.cancel()
        column.removeAllViews()
        column.label("←   Stats", 18f, bold = true).setOnClickListener { finish() }
        val message = column.label("Loading…", 12f, MUTED)
        job = lifecycleScope.launch {
            try {
                val url = "${Http.SITE}my/stats/" + (id?.let { "$it/" } ?: "") + "?period=$period" +
                    (if (sort.isEmpty()) "" else "&sort=$sort") +
                    (if (query.isEmpty()) "" else "&q=" + android.net.Uri.encode(query))
                val doc = Jsoup.parse(VideoRepository().html(url), Http.SITE)
                if (doc.selectFirst(".vs-tiles") == null) message.text = "No stats found. Are you logged in?"
                else { column.removeView(message); show(doc) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.text = "Load failed: ${e.message}"
            }
        }
    }

    private fun header(doc: Document) {
        val head = column.box(row = true)
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        head.addView(image, LinearLayout.LayoutParams(dp(104), dp(72)).apply { rightMargin = dp(8) })
        doc.selectFirst(".vs-vhead img")?.let { Glide.with(this).load(it.absUrl("src")).into(image) }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        head.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        info.label(doc.select(".vs-vhead h2").text(), 16f, bold = true)
        info.label(doc.select(".vs-v__m > *").eachText().joinToString(" · "), 12f, MUTED)
        info.label("Length ${doc.select(".vs-vhead .ma-dur").text()}", 12f, MUTED)
        val buttons = info.box(row = true, top = 0)
        doc.select(".vs-vhead__a a").forEach { link ->
            val address = link.absUrl("href")
            buttons.pill(link.text()) {
                if (link.text() == "Watch") startActivity(
                    Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, address))
                else startActivity(Intent(this, UploadActivity::class.java)
                    .putExtra("edit", Regex("""\d+""").find(link.attr("href"))?.value))
            }
        }
    }

    private fun show(doc: Document) {
        if (id != null) header(doc) else column.label("How your videos are doing. Only you can see this page.", 12f, MUTED)

        val periods = column.box(row = true)
        for ((name, value) in listOf("7 days" to "7", "28 days" to "28", "90 days" to "90", "All time" to "all")) {
            periods.pill(name, if (value == period) ON else CHIP, 1f) { period = value; load() }
        }
        column.label("◷  ${doc.select(".vs-upd").text()}", 12f, MUTED)

        doc.select(".vs-stat").chunked(2).forEach { pair ->
            val row = column.box(row = true)
            pair.forEach { stat ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; background = round(CARD); setPadding(dp(8), dp(8), dp(8), dp(8))
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
                tile.label(stat.select(".vs-k").text().uppercase(), 11f, MUTED, true)
                tile.label(stat.select("b").text(), 20f, bold = true)
                val note = stat.selectFirst(".vs-d")
                tile.label(note?.text().orEmpty(), 12f, if (note?.hasClass("up") == true) GREEN else MUTED)
            }
        }

        doc.selectFirst(".vs-chart")?.let { chart ->
            val card = column.box(CARD)
            card.label("Views per day", 15f, bold = true)
            val legend = chart.select(".vs-leg > span").eachText()
            card.label("— " + (legend.getOrNull(0) ?: "Views on the site"), 11f, ON)
            card.label("— " + (legend.getOrNull(1) ?: "Embed views"), 11f, if (id == null) MUTED else GREEN)
            fun points(name: String) = chart.select("polyline.$name").attr("points").trim().split(" ")
                .mapNotNull { p -> p.split(",").takeIf { it.size == 2 }?.let { it[0].toFloat() to it[1].toFloat() } }
            val labels = chart.select("svg text").map {
                Triple(it.text(), it.attr("x").toFloat(), it.attr("y").toFloat() to it.attr("text-anchor"))
            }
            card.addView(Chart(this, points("vs-line"), points(if (id == null) "vs-prev" else "vs-emb"), labels, if (id == null) MUTED else GREEN),
                LinearLayout.LayoutParams(-1, (resources.displayMetrics.widthPixels - dp(28)) * 230 / 860))
        }

        doc.select(".vs-main .vs-card:not(.vs-chart), .vs-side .vs-card:not(.vs-howto-card)").forEach { section ->
            val card = column.box(CARD)
            card.label(section.select("h2").text(), 15f, bold = true)
            val weeks = section.select(".vs-weeks > div")
            if (weeks.isNotEmpty()) {
                val bars = HorizontalScrollView(this)
                val row = LinearLayout(this).apply { gravity = android.view.Gravity.BOTTOM }
                bars.isFillViewport = true
                row.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                bars.addView(row); card.addView(bars)
                weeks.forEach { week ->
                    val one = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL
                    }
                    row.addView(one, dp(48), -2)
                    val height = Regex("""height:\s*([\d.]+)""").find(week.select("b").attr("style"))
                        ?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
                    val color = if (week.selectFirst("b.vs-b2") != null) ON else GREEN
                    one.addView(View(this).apply { background = round(color) }, dp(32), dp(height.toInt()))
                    one.label(week.select("span").text(), 12f, bold = true)
                    one.label(week.select("small").text(), 11f, MUTED)
                }
            }
            val ranks = section.select(".vs-rank")
            val characters = section.select(".yc-r")
            ranks.forEach { rank ->
                card.label("${rank.select("b").text()}  ${rank.select("span").text()}\n${rank.select("small").text()}", 13f)
                    .setOnClickListener { openStats(rank.attr("href")) }
            }
            characters.forEach { row ->
                card.label("${row.select(".yc-nm").text()}  ·  ${row.select("em").text()} views", 14f, bold = true)
                card.label("${row.select("small").text()}  ·  ${row.select(".yc-rk").text()}", 12f, MUTED)
            }
            if (characters.isNotEmpty()) {
                card.label(section.select(".yc-want h3").text(), 14f, bold = true)
                section.select(".yc-want li").forEach {
                    card.label("${it.select(".yc-nm").text()}  ·  ${it.select("small").text()}", 12f, MUTED)
                }
            }
            val words = section.select(".vs-howto").text()
            if (characters.isEmpty()) card.label(
                if (ranks.isNotEmpty() || words.isNotEmpty()) words else section.text().removePrefix(section.select("h2").text()), 12f, MUTED)
        }
        if (id == null) videos(doc)
    }

    private fun openStats(href: String) {
        val video = Regex("""stats/(\d+)""").find(href)?.groupValues?.get(1) ?: return
        startActivity(Intent(this, StatsActivity::class.java).putExtra("id", video))
    }

    private fun videos(doc: Document) {
        column.label(doc.select(".vs-videos__h h2").text(), 17f, bold = true)
        val search = column.field("🔍  Search your videos by title or ID")
        search.setText(query)
        search.isSingleLine = true
        search.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        search.setOnEditorActionListener { _, _, _ -> query = search.text.toString().trim(); load(); true }
        val sorts = doc.select(".vs-sort__menu a")
        column.box(row = true).pill("Sort: ${doc.select(".vs-sort__v").text()}") {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setItems(sorts.map { it.text() }.toTypedArray()) { _, which ->
                    sort = sorts[which].attr("href").substringAfter("sort=", "")
                    load()
                }.show()
        }
        val list = doc.select("a.vs-v")
        if (list.isEmpty()) column.label("No videos found", 12f, MUTED)
        list.forEach { video ->
            val card = column.box(CARD)
            val top = card.box(row = true, top = 0)
            val thumb = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            top.addView(thumb, LinearLayout.LayoutParams(dp(104), dp(64)).apply { rightMargin = dp(8) })
            video.selectFirst("img")?.let { Glide.with(this).load(it.absUrl("src")).into(thumb) }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            top.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            info.label(video.select(".vs-v__t").text(), 14f, bold = true)
            info.label(video.select(".vs-v__m > *").eachText().joinToString(" · "), 12f, MUTED)
            info.label("${video.select(".vs-n--views b").text()} views · ${video.select(".ma-dur").text()}", 12f)
            card.label(video.select(".vs-stats-m .vs-n").joinToString("   ·   ") {
                "${it.select("em").text()} ${it.text().removePrefix(it.select("em").text()).trim()}"
            }, 12f, MUTED)
            card.setOnClickListener { openStats(video.attr("href")) }
        }
        val how = doc.select(".vs-howto-card")
        val card = column.box(CARD)
        card.label(how.select("h2").text(), 15f, bold = true)
        how.select("p").forEach { card.label(it.text(), 12f, MUTED) }
    }
}

/** Draws the site's own chart coordinates, which are laid out on an 860 x 230 area. */
private class Chart(
    context: Context,
    private val views: List<Pair<Float, Float>>,
    private val embeds: List<Pair<Float, Float>>,
    private val labels: List<Triple<String, Float, Pair<Float, String>>>,
    private val second: Int
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        canvas.scale(width / 860f, width / 860f)
        paint.style = Paint.Style.FILL
        paint.color = MUTED
        paint.textSize = 18f
        for ((text, x, rest) in labels) {
            paint.textAlign = when (rest.second) { "end" -> Paint.Align.RIGHT; "middle" -> Paint.Align.CENTER; else -> Paint.Align.LEFT }
            canvas.drawText(text, x, rest.first, paint)
            if (rest.second == "end" && x < 44f) canvas.drawRect(44f, rest.first - 4f, 852f, rest.first - 3f, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        for ((points, color) in listOf(embeds to second, views to ON)) {
            paint.color = color
            val path = Path()
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.first, p.second) else path.lineTo(p.first, p.second) }
            canvas.drawPath(path, paint)
        }
    }
}

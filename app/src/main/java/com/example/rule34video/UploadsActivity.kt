package com.example.rule34video

import android.content.Intent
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

class UploadsActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private var path = "my/videos/"
    private var job: Job? = null
    private val checks = Semaphore(3)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(BG) }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(32)) }
        scroll.addView(column)
        setContentView(scroll)
        val head = column.box(row = true)
        head.label("Uploads", 20f, bold = true).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        head.pill("⬆  Upload video", RED) { startActivity(Intent(this, UploadActivity::class.java)) }
        val tabs = column.box(row = true)
        val names = listOf("Videos" to "my/videos/", "Comments" to "my/videos/comments/",
            "Removed" to "my/videos/comments/removed/")
        fun drawTabs() {
            tabs.removeAllViews()
            for ((title, target) in names) tabs.pill(title, if (path == target) ON else CHIP, 1f) {
                path = target; drawTabs(); load()
            }
        }
        drawTabs()
        val search = column.field("🔍  Search by title")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) {
                for (i in 1 until list.childCount) list.getChildAt(i).let {
                    it.visibility = if (it.tag.toString().contains(s, true)) View.VISIBLE else View.GONE
                }
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        list = column.box(top = 0)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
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
                message.text = if (count == 0) "Nothing here" else "$count item(s)"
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
        val card = list.box(CARD)
        card.tag = title
        val top = card.box(row = true, top = 0)
        val frame = FrameLayout(this).apply { background = round(CHIP) }
        top.addView(frame, LinearLayout.LayoutParams(dp(73), dp(50)).apply { rightMargin = dp(8) })
        row.selectFirst(".ma-thumb img")?.let { img ->
            val source = img.absUrl("data-rd-src").ifEmpty { img.absUrl("data-original") }.ifEmpty { img.absUrl("src") }
            val view = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            frame.addView(view, -1, -1)
            Glide.with(this).load(source).into(view)
        }
        frame.label(length, 11f, bold = true).layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM)
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top.addView(text, LinearLayout.LayoutParams(0, -2, 1f))
        text.label(title, 15f, bold = true)
        text.label("$badge   $info", 12f, MUTED)
        row.select(".ma-row__note").forEach { text.label(it.text(), 12f, MUTED) }
        val actions = card.box(row = true)
        actions.gravity = Gravity.END
        val stats = actions.pill("Stats", CHIP, 1f) {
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
            actions.pill("Edit", CHIP, 1f) {
                startActivity(Intent(this, UploadActivity::class.java).putExtra("edit", id))
            }
        }
        actions.pill("🗑") {
            dialog("Delete $title?").setMessage("This removes it from the site.")
                .setPositiveButton("Delete") { _, _ -> delete(id) }
                .setNegativeButton("Cancel", null).show()
        }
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

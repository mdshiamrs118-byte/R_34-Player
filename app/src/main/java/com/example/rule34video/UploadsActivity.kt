package com.example.rule34video

import android.content.Intent
import android.os.Bundle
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
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

class UploadsActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private var path = "my/videos/"
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = column().apply { setPadding(32, 32, 32, 96) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(column) })
        text(column, "Uploads").textSize = 24f
        button(column, "⬆ Upload video") { startActivity(Intent(this, UploadActivity::class.java)) }
        val tabs = LinearLayout(this)
        column.addView(tabs)
        for ((title, target) in listOf("Videos" to "my/videos/", "Comments" to "my/videos/comments/",
            "Removed" to "my/videos/comments/removed/")) {
            button(tabs, title) { path = target; load() }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        list = column()
        column.addView(list)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        job?.cancel()
        list.removeAllViews()
        val message = text(list, "Loading…")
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
                    rows.forEach { if (wanted == "my/videos/") video(it) else text(list, it.text()) }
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
        val status = row.select(".ma-badge, .ma-row__note").eachText().joinToString(" · ")
        row.selectFirst(".ma-thumb img")?.let { img ->
            val source = img.absUrl("data-rd-src").ifEmpty { img.absUrl("data-original") }.ifEmpty { img.absUrl("src") }
            val view = ImageView(this)
            list.addView(view, LinearLayout.LayoutParams(-1, 480))
            Glide.with(this).load(source).into(view)
        }
        text(list, "$title\n$status")
        val actions = LinearLayout(this)
        list.addView(actions)
        button(actions, "Stats") {
            val seconds = row.attr("data-dur").toIntOrNull() ?: 0
            dialog(title).setMessage(
                "Views: ${row.attr("data-views")}\nRating: ${row.attr("data-rating")}\n" +
                    "Length: ${seconds / 60}:${"%02d".format(seconds % 60)}\n$status"
            ).setPositiveButton("OK", null).show()
        }
        button(actions, "Delete") {
            dialog("Delete $title?").setMessage("This removes it from the site.")
                .setPositiveButton("Delete") { _, _ -> delete(id) }
                .setNegativeButton("Cancel", null).show()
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
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun text(parent: LinearLayout, value: String) =
        TextView(this).apply { text = value; setPadding(0, 24, 0, 8); parent.addView(this) }
    private fun button(parent: LinearLayout, value: String, click: () -> Unit) =
        Button(this).apply { text = value; setOnClickListener { click() }; parent.addView(this) }
}

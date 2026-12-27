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

/** The playlist list, or one playlist's videos when started with an "id". */
class PlaylistsActivity : UploadsActivity() {
    private lateinit var column: LinearLayout
    private var id: String? = null
    private var filter = "All"
    private var query = ""
    private var selecting = false
    private val picked = mutableSetOf<String>()
    private var rows = listOf<Element>()
    private var head: Element? = null
    private var job: Job? = null

    private lateinit var column: LinearLayout

    override val showBanner: Boolean get() = !intent.hasExtra("id")

    override fun build(body: LinearLayout) {
        id = intent.getStringExtra("id")
        column = body
    }

    override fun load() {
        job?.cancel()
        picked.clear()
        column.removeAllViews()
        column.label("Loading…", 12f, MUTED)
        job = lifecycleScope.launch {
            try {
                val base = Http.SITE + "my/playlists/" + (id?.let { "$it/" } ?: "")
                val doc = Jsoup.parse(VideoRepository().html(base), Http.SITE)
                head = doc.selectFirst(".ma-plhead")
                val all = doc.select(if (id == null) ".item.ma-pl" else "[data-rdm-item]").toMutableList()
                val pages = doc.selectFirst("[data-rdm-of]")?.attr("data-rdm-of")?.toIntOrNull() ?: 1
                if (id != null) for (page in 2..pages) {
                    all += Jsoup.parse(VideoRepository().html("$base?from_my_fav_videos=$page"), Http.SITE).select("[data-rdm-item]")
                }
                rows = all.distinctBy { key(it) }
                draw()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                column.label("Load failed: ${e.message}", 12f, MUTED)
            }
        }
    }

    private fun key(row: Element) =
        if (id != null) row.attr("data-id")
        else Regex("""playlists/(\d+)""").find(row.attr("data-url"))?.groupValues?.get(1).orEmpty()

    private fun isHidden(row: Element) = row.selectFirst(".ma-badge--private") != null

    private fun draw() {
        column.removeAllViews()
        val info = head
        if (id == null) {
            val add = button("+ NEW PLAYLIST", ON, 12.5f, 10f, 3f, 4f) { edit(null) }
            column.addView(add, LinearLayout.LayoutParams(-1, dp(47)))
        } else {
            column.backRow("Playlists") { finish() }
            val name = info?.selectFirst("h1")?.text().orEmpty()
            rows.firstOrNull()?.let { image(column, it, -1, 200) }
            column.label(name, 20f, bold = true)
            column.label(info?.select(".ma-plhead__m > *")?.eachText()?.joinToString("  ·  ").orEmpty(), 12f, MUTED)
            val actions = column.box(row = true)
            actions.pill("▶ Play all", RED, 1f) { rows.firstOrNull()?.let { go(it) } }
            actions.pill("Share", CHIP, 1f) {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "${Http.SITE}playlists/$id/"), "Share"))
            }
            actions.pill("Edit", CHIP, 1f) { edit(id) }
            actions.pill("🗑") { delete(listOf(id!!)) }
        }
                if (id == null) {
            val tabs = column.box(row = true)
            for (name in listOf("All", "Public", "Private")) {
                val count = rows.count { name == "All" || isHidden(it) == (name == "Private") }
                val label = if (name == "All") "All Playlists" else name
                val on = filter == name
                val tab = button("$label ($count)", if (on) RED else CARD, 9.5f, 8f, 2.5f, if (on) 1.5f else 2.5f) {
                    filter = name; picked.clear(); draw()
                }
                tabs.addView(tab, LinearLayout.LayoutParams(0, dp(33), 1f).apply { marginEnd = dp(4) })
            }
        }
        val line = column.box(row = true)
        val search = line.field(if (id == null) "🔍  Search playlists..." else "🔍  Search by title")
        search.setText(query)
        search.background = hard(CARD, 9f, 3f, 3f)
        search.setSingleLine()
        search.setPadding(dp(12), 0, dp(12), dp(3))
        search.layoutParams = LinearLayout.LayoutParams(0, dp(39), 1f)
        val pick = button("☑", if (selecting) ON else CARD, 13f, 8f, 2.5f, 2.5f) {
            selecting = !selecting; picked.clear(); draw()
        }
        line.addView(pick, LinearLayout.LayoutParams(dp(39), dp(39)).apply { marginStart = dp(6) })
        val bar = column.box(row = true)
        if (selecting) {
            bar.pill(if (id == null) "Delete" else "Remove", RED) {
                if (picked.isNotEmpty()) { if (id == null) delete(picked.toList()) else remove(picked.toList()) }
            }
            if (id != null) bar.pill("Move") { if (picked.isNotEmpty()) move(picked.toList()) }
        }

        val list = column.box(top = 0)
        fun cards() {
            list.removeAllViews()
            rows.filter { it.attr("data-title").contains(query, true) &&
                (id != null || filter == "All" || isHidden(it) == (filter == "Private")) }.forEach { card(list, it) }
            if (list.childCount == 0) list.label("Nothing here", 12f, MUTED)
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) { query = s.toString(); cards() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        cards()
    }

    private fun image(parent: LinearLayout, row: Element, width: Int, height: Int) {
        val img = row.selectFirst("img") ?: return
        val source = listOf("data-rd-jpg", "data-original", "src").map { img.absUrl(it) }
            .firstOrNull { it.startsWith("http") } ?: return
        val view = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        parent.addView(view, LinearLayout.LayoutParams(if (width < 0) -1 else dp(width), dp(height)))
        Glide.with(this).load(source).into(view)
    }

    private fun card(list: LinearLayout, row: Element) {
        val key = key(row)
        val card = list.box(row = true, top = 10)
        card.background = hard(if (key in picked) android.graphics.Color.parseColor("#D8FFF4") else CARD, 12f, 3f, 4f)
        card.setPadding(dp(13), dp(13), dp(17), dp(17))
        card.sink()
        val frame = android.widget.FrameLayout(this).apply {
            background = outline(CHIP, 7f, 2.5f)
            foreground = outline(0, 7f, 2.5f)
            clipToOutline = true
        }
        card.addView(frame, LinearLayout.LayoutParams(dp(96), dp(54)))
        row.selectFirst("img")?.let { img ->
            listOf("data-rd-jpg", "data-original", "src").map { img.absUrl(it) }.firstOrNull { it.startsWith("http") }
                ?.let { source ->
                    val view = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                    frame.addView(view, -1, -1)
                    Glide.with(this).load(source).into(view)
                }
        }
        val count = row.attr("data-count")
        if (count.isNotEmpty()) {
            val badge = plain(count, 9f, android.graphics.Color.parseColor("#FFE966"))
            badge.setBackgroundColor(android.graphics.Color.BLACK)
            badge.setPadding(dp(5), dp(1), dp(5), dp(1))
            frame.addView(badge, android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM or android.view.Gravity.END)
                .apply { setMargins(0, 0, dp(6), dp(6)) })
        }
        val text = card.box(top = 0).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) }
        }
        text.label(row.attr("data-title"), 12.5f, bold = true)
        text.label(if (id == null) "${if (isHidden(row)) "PRIVATE" else "PUBLIC"} · ${row.attr("data-count")} videos"
            else "${row.attr("data-views")} views", 10f, MUTED, true)
        card.pill("⋮") {
            val names = if (id == null) arrayOf("Edit", "Delete") else arrayOf("Move to playlist", "Remove")
            AlertDialog.Builder(this).setItems(names) { _, which ->
                if (id == null) { if (which == 0) edit(key) else delete(listOf(key)) }
                else { if (which == 0) move(listOf(key)) else remove(listOf(key)) }
            }.show()
        }
        card.setOnClickListener {
            if (selecting) { if (!picked.remove(key)) picked.add(key); draw() } else go(row)
        }
    }

    private fun go(row: Element) {
        startActivity(
            if (id == null) Intent(this, PlaylistsActivity::class.java).putExtra("id", key(row))
            else Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, row.absUrl("data-url"))
        )
    }

    private fun confirm(title: String, action: () -> Unit) = AlertDialog.Builder(this).setTitle(title)
        .setPositiveButton("Yes") { _, _ -> action() }.setNegativeButton("Cancel", null).show()

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun delete(keys: List<String>) {
        confirm("Delete ${keys.size} playlist(s)?") {
            lifecycleScope.launch {
                var error: String? = null
                for (k in keys) error = Account.send("${Http.SITE}my/playlists/", "function" to "get_block",
                    "block_id" to "list_playlists_my_created_playlists", "action" to "delete_playlists", "delete[]" to k) ?: error
                toast(error ?: "Delete sent")
                if (id != null && error == null) finish() else load()
            }
        }
    }

    private suspend fun removeOne(video: String) = Account.send("${Http.SITE}my/playlists/$id/", "function" to "get_block",
        "block_id" to "list_videos_my_favourite_videos", "action" to "delete_from_favourites",
        "fav_type" to "10", "playlist_id" to id!!, "delete[]" to video)

    private fun remove(videos: List<String>) {
        confirm("Remove ${videos.size} video(s)?") {
            lifecycleScope.launch {
                var error: String? = null
                for (v in videos) error = removeOne(v) ?: error
                toast(error ?: "Removed"); load()
            }
        }
    }

    private fun move(videos: List<String>) {
        lifecycleScope.launch {
            try {
                val doc = Jsoup.parse(VideoRepository().html("${Http.SITE}my/playlists/"), Http.SITE)
                val others = doc.select(".item.ma-pl").toList().filter { !it.attr("data-url").contains("playlists/$id/") }
                if (others.isEmpty()) return@launch toast("Create another playlist first")
                AlertDialog.Builder(this@PlaylistsActivity).setTitle("Move to")
                    .setItems(others.map { it.attr("data-title") }.toTypedArray()) { _, which ->
                        val target = Regex("""playlists/(\d+)""").find(others[which].attr("data-url"))?.groupValues?.get(1)
                            ?: return@setItems
                        lifecycleScope.launch {
                            var error: String? = null
                            for (v in videos) {
                                val url = rows.first { it.attr("data-id") == v }.absUrl("data-url")
                                val failed = Account.send(url, "action" to "add_to_favourites", "video_id" to v,
                                    "fav_type" to "10", "playlist_id" to target) ?: removeOne(v)
                                error = failed ?: error
                            }
                            toast(error ?: "Moved"); load()
                        }
                    }.show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Failed: ${e.message}")
            }
        }
    }

    /** Creates a playlist when key is null, otherwise edits that one. */
    private fun edit(key: String?) {
        lifecycleScope.launch {
            val form = try {
                key?.let { Jsoup.parse(VideoRepository().html("${Http.SITE}edit-playlist/$it/"), Http.SITE) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch toast("Failed: ${e.message}")
            }
            val box = LinearLayout(this@PlaylistsActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), 0) }
            val title = EditText(this@PlaylistsActivity).apply { hint = "Title"; setText(form?.selectFirst("[name=title]")?.`val`().orEmpty()) }
            val about = EditText(this@PlaylistsActivity).apply { hint = "Description"; setText(form?.selectFirst("[name=description]")?.`val`().orEmpty()) }
            val hidden = CheckBox(this@PlaylistsActivity).apply {
                text = "Private"
                isChecked = form?.select("[name=is_private]")?.any { it.hasAttr("checked") && it.`val`() == "1" } ?: true
            }
            box.addView(title); box.addView(about); box.addView(hidden)
            AlertDialog.Builder(this@PlaylistsActivity).setTitle(if (key == null) "New playlist" else "Edit playlist")
                .setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Save") { _, _ ->
                    lifecycleScope.launch {
                        val error = Account.send(
                            Http.SITE + if (key == null) "create-playlist/" else "edit-playlist/$key/",
                            "action" to if (key == null) "add_new_complete" else "change_complete",
                            "title" to title.text.toString(), "description" to about.text.toString(),
                            "is_private" to if (hidden.isChecked) "1" else "0")
                        toast(error ?: "Saved"); load()
                    }
                }.show()
        }
    }
}

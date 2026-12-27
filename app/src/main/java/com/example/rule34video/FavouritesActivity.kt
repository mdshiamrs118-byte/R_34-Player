package com.example.rule34video

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoItem
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.util.MemberParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Favourites, Watch later and History, laid out like the HTML's Favourites page. */
open class FavouritesActivity : UploadsActivity() {
    protected open val paths: List<Pair<String, String>> get() = listOf("Favourites" to "my/favourites/videos/",
        "Watch later" to "my/favourites/videos-watch-later/", "History" to "my/history/")
    private var path = ""
    /** True while a subclass tab, not one of the video lists, is showing. */
    protected var other = false
    private val found = mutableMapOf<String, List<VideoItem>>()
    private val failed = mutableMapOf<String, String>()
    private val loading = mutableSetOf<String>()
    private lateinit var tabs: LinearLayout
    private lateinit var tools: LinearLayout
    private lateinit var cards: LinearLayout
    private var query = ""

    override fun build(body: LinearLayout) {
        path = paths.first().second
        val scroll = body.parent.parent as android.widget.ScrollView
        scroll.viewTreeObserver.addOnScrollChangedListener {
            val left = scroll.getChildAt(0).height - scroll.height - scroll.scrollY
            if (!other && left < dp(600) && paged(path) && found[path] != null) fetch(path)
        }
        tabs = LinearLayout(this)
        body.addView(tabs, LinearLayout.LayoutParams(-1, -2))
        val search = EditText(this).apply {
            hint = "🔍  Search"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f)
            setTextColor(Color.BLACK)
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
            includeFontPadding = false
            setSingleLine()
            background = hard(Color.WHITE, 9f, 3f, 3f)
            setPadding(dp(12), 0, dp(12), dp(3))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) { query = s.toString(); draw() }
            })
        }
        body.addView(search, LinearLayout.LayoutParams(-1, dp(39)).apply { topMargin = dp(10) })
        tools = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        body.addView(tools, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(cards, LinearLayout.LayoutParams(-1, -2))
        draw()
    }

    /** Long lists load a page at a time as you scroll, instead of all at once. */
    protected open fun paged(target: String) = target == "my/history/"

    override fun load() {
        // Keeps what is already shown, and your place in it, when you come back from a video
        paths.filter { it.second !in found }.forEach { fetch(it.second) }
    }

    private val nextPage = mutableMapOf<String, Int>()
    private val pageNames = mutableMapOf<String, String?>()
    private val ended = mutableSetOf<String>()

    private fun fetch(target: String) {
        if (target in ended || !loading.add(target)) return
        lifecycleScope.launch {
            try {
                val all = LinkedHashMap<String, VideoItem>()
                found[target]?.forEach { all[it.url] = it }
                do {
                    val page = nextPage[target] ?: 1
                    val more = if (page > 1) "?${pageNames[target]}=$page" else ""
                    val html = VideoRepository().html(Http.SITE + target + more)
                    if (page == 1) pageNames[target] =
                        Regex("""(from[a-z_]*)[:=]0?2\b""").find(html)?.groupValues?.get(1)
                    val fresh = MemberParser.accountVideos(html).filter { it.url !in all }
                    fresh.forEach { all[it.url] = it }
                    found[target] = all.values.toList()
                    nextPage[target] = page + 1
                    if (fresh.isEmpty() || pageNames[target] == null || page >= 50) ended.add(target)
                    // Later pages only add their own cards, so the list doesn't rebuild and stutter
                    if (page == 1) draw()
                    else if (target == path && !other) fresh.filter { it.title.contains(query, true) }.forEach { card(it) }
                } while (!paged(target) && target !in ended)
                if (!paged(target)) draw()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed[target] = e.message.orEmpty()
                draw()
            }
            loading.remove(target)
        }
    }

    protected fun draw() {
        if (!::cards.isInitialized) return
        tabs.removeAllViews()
        paths.forEach { (title, target) ->
            val count = found[target]?.size
            val on = target == path && !other
            val text = if (count == null || paged(target)) title else "$title ($count)"
            val tab = button(text, if (on) RED else Color.WHITE, 9.5f, 8f, 2.5f, if (on) 1.5f else 2.5f) {
                path = target; other = false; draw()
            }
            tabs.addView(tab, LinearLayout.LayoutParams(0, dp(33), 1f).apply { marginEnd = dp(4) })
        }

        extraTabs(tabs)

        tools.removeAllViews()
        tools.visibility = if (path == "my/history/") android.view.View.VISIBLE else android.view.View.GONE
        if (path == "my/history/") {
            // These change the history on the site, so they open the site's own page
            val site = { WebActivity.open(this, Http.SITE + "my/history/") }
            tools.addView(button("❚❚ Pause History", Color.WHITE, 10.5f, 8f, 2.5f, 2.5f, site),
                LinearLayout.LayoutParams(0, dp(37), 1f))
            for (icon in listOf("🗑", "☑")) tools.addView(button(icon, Color.WHITE, 13f, 8f, 2.5f, 2.5f, site),
                LinearLayout.LayoutParams(dp(39), dp(39)).apply { marginStart = dp(6) })
        }

        cards.removeAllViews()
        if (other) {
            drawOther(cards, query)
            return
        }
        val items = found[path].orEmpty().filter { it.title.contains(query, true) }
        items.forEach { card(it) }
        if (items.isEmpty()) {
            val name = paths.first { it.second == path }.first.uppercase()
            val message = failed[path]?.let { "LOAD FAILED: $it" }
                ?: if (found[path] == null) "LOADING..." else "NO ${name.removeSuffix(" VIDEOS")} VIDEOS"
            val empty = plain(message, 12f).apply {
                gravity = Gravity.CENTER
                background = hard(Color.WHITE, 10f, 3f, 4f)
                setPadding(dp(16), dp(16), dp(20), dp(20))
            }
            cards.addView(empty, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
    }

    protected open fun extraTabs(row: LinearLayout) {}

    protected open fun drawOther(list: LinearLayout, query: String) {}

    private fun card(video: VideoItem) {
        val card = LinearLayout(this).apply {
            background = hard(Color.WHITE, 10f, 3f, 4f)
            setPadding(dp(10), dp(10), dp(14), dp(14))
            setOnClickListener {
                startActivity(Intent(context, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, video.url))
            }
        }
        card.sink()
        cards.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        val frame = FrameLayout(this).apply {
            background = outline(Color.LTGRAY, 8f, 2.5f)
            foreground = outline(0, 8f, 2.5f)
            clipToOutline = true
        }
        card.addView(frame, LinearLayout.LayoutParams(dp(126), dp(71)).apply { marginEnd = dp(10) })
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        frame.addView(image, -1, -1)
        if (video.thumbnail.isNotEmpty()) Glide.with(this).load(GlideUrl(video.thumbnail,
            LazyHeaders.Builder().addHeader("Referer", Http.SITE).addHeader("User-Agent", Http.USER_AGENT).build()
        )).into(image)
        val time = plain(video.duration, 10f, Color.WHITE)
        time.background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = px(4f) }
        time.setPadding(dp(6), dp(2), dp(6), dp(2))
        frame.addView(time, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END)
            .apply { setMargins(0, 0, px(8.5f).toInt(), px(8.5f).toInt()) })
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        card.addView(info, LinearLayout.LayoutParams(0, dp(71), 1f))
        info.addView(plain(video.title.uppercase(), 12f).apply { maxLines = 3 })
        if (video.views.isNotEmpty()) info.addView(plain(video.views, 10f, MUTED))
    }
}

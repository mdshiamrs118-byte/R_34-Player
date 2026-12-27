package com.example.rule34video

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import com.example.rule34video.util.MemberParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AccountActivity : ScaledActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(PlayerActivity.EXTRA_URL) ?: return finish()
        setContentView(R.layout.activity_member)
        drawBehindNavigationBar()

        BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        val name = intent.getStringExtra(PlaylistActivity.EXTRA_TITLE).orEmpty()
        val heading = TextView(this).apply {
            textSize = 20f
            setTextColor(android.graphics.Color.BLACK)
            setPadding(24, 24, 24, 24)
            text = name
        }
        val videos = VideoAdapter { video ->
            val screen = if ("/playlists/" in video.url) PlaylistActivity::class.java else PlayerActivity::class.java
            startActivity(
                Intent(this, screen)
                    .putExtra(PlayerActivity.EXTRA_URL, video.url)
                    .putExtra(PlaylistActivity.EXTRA_TITLE, video.title)
            )
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RecyclerView.LayoutParams(-1, -2)
            addView(heading)
        }
        if (path == "my/subscriptions/") subscriptionTabs(top, false)
        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(top) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        val columns = Settings.columns(this)
        val grid = GridLayoutManager(this, columns)
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0) columns else 1
        }
        list.layoutManager = grid
        list.adapter = ConcatAdapter(headerAdapter, videos)
        val side = list.paddingLeft
        drawBehindStatusBar(list) { list.updatePadding(top = it + side) }

        // Loads the next page each time the end of the list comes near
        var page = 1
        var pageName: String? = null
        var busy = false
        var ended = false
        val seen = mutableSetOf<String>()

        fun load() {
            if (busy || ended) return
            busy = true
            lifecycleScope.launch {
                try {
                    val more = if (page > 1) "?$pageName=$page" else ""
                    val html = VideoRepository().html(Http.SITE + path + more)
                    // The page's own links say what its page number is called
                    if (page == 1) pageName = Regex("""(from[a-z_]*)[:=]0?2\b""").find(html)?.groupValues?.get(1)
                    val found = if (path == "my/playlists/") MemberParser.playlists(html)
                    else MemberParser.accountVideos(html)
                    val fresh = found.filter { seen.add(it.url) }
                    if (page == 1) videos.submitList(fresh) else videos.appendList(fresh)
                    ended = fresh.isEmpty() || pageName == null
                    page++
                    if (seen.isEmpty()) heading.text = "$name\nNothing here. Are you logged in?"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ended = true
                    heading.text = "$name\nLoad failed: ${e.message}"
                }
                busy = false
            }
        }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0 && grid.findLastVisibleItemPosition() >= videos.itemCount - 6) {
                    recyclerView.post { load() }
                }
            }
        })
        load()
    }

    companion object {
        val LISTS = setOf(
            "my/favourites/videos/", "my/favourites/videos-watch-later/",
            "my/playlists/", "my/subscriptions/", "my/history/"
        )

        fun open(context: Context, title: String, path: String) {
            context.startActivity(
                Intent(context, AccountActivity::class.java)
                    .putExtra(PlayerActivity.EXTRA_URL, path)
                    .putExtra(PlaylistActivity.EXTRA_TITLE, title)
            )
        }
    }
}

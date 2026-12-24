package com.example.rule34video

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.view.updatePadding
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import com.example.rule34video.util.MemberParser
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MemberActivity : AppCompatActivity() {

    private val repository = VideoRepository()
    private lateinit var header: View
    private lateinit var videos: VideoAdapter
    private lateinit var memberUrl: String
    private var job: Job? = null
    private lateinit var footer: View
    private var tab = Tab.VIDEOS
    private var page = 1
    private var pages: Int? = null
    private var loading = false
    private var ended = false
    private val seen = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = Regex("""/members/(\d+)""").find(intent.getStringExtra(EXTRA_URL).orEmpty())
            ?.groupValues?.get(1)?.toLongOrNull() ?: return finish()
        memberUrl = "${Http.SITE}members/$id/"
        setContentView(R.layout.activity_member)
        drawBehindNavigationBar()

        val nav = BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        val columns = Settings.columns(this)
        val grid = GridLayoutManager(this, columns)
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0 || position > videos.itemCount) columns else 1
        }
        list.layoutManager = grid
        val side = list.paddingLeft
        drawBehindStatusBar(list) { height ->
            list.updatePadding(top = height + side)
            list.scrollToPosition(0)
        }
        header = LayoutInflater.from(this).inflate(R.layout.header_member, list, false)
        videos = VideoAdapter { video ->
            val screen = if ("/playlists/" in video.url) PlaylistActivity::class.java else PlayerActivity::class.java
            startActivity(
                Intent(this, screen)
                    .putExtra(PlayerActivity.EXTRA_URL, video.url)
                    .putExtra(PlaylistActivity.EXTRA_TITLE, video.title)
            )
        }
        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(header) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }
        footer = LayoutInflater.from(this).inflate(R.layout.view_footer, list, false)
        val footerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(footer) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 2
        }
        list.adapter = ConcatAdapter(headerAdapter, videos, footerAdapter)
        footer.findViewById<View>(R.id.btnPrev).setOnClickListener { fetch(page - 1) }
        footer.findViewById<View>(R.id.btnNext).setOnClickListener { fetch(page + 1) }
        footer.findViewById<View>(R.id.tvPage).setOnClickListener {
            ended = false
            fetch(if (videos.itemCount == 0) 1 else page + 1, append = videos.itemCount > 0)
        }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) nav.show(false) else if (dy < -8) nav.show(true)
                val nearEnd = grid.findLastVisibleItemPosition() >= videos.itemCount - 6
                if (dy > 0 && nearEnd && Settings.endless(this@MemberActivity) && !loading && !ended) {
                    // Posted because the list cannot change in the middle of a scroll
                    recyclerView.post { if (!loading && !ended) fetch(page + 1, append = true) }
                }
            }
        })

        header.findViewById<View>(R.id.btnVideos).setOnClickListener { loadVideos(Tab.VIDEOS) }
        header.findViewById<View>(R.id.btnFavourites).setOnClickListener { loadVideos(Tab.FAVOURITES) }
        header.findViewById<View>(R.id.btnPlaylists).setOnClickListener { loadVideos(Tab.PLAYLISTS) }

        loadProfile(id)
        loadVideos(Tab.VIDEOS)
    }

    private fun loadProfile(id: Long) {
        lifecycleScope.launch {
            try {
                val html = repository.html(memberUrl)
                val member = MemberParser.profile(html, id)
                showCounts(MemberParser.counts(html))
                text(R.id.tvName, member.name)
                text(R.id.tvTagline, member.tagline)
                text(R.id.tvStats, member.stats)
                text(R.id.tvAbout, member.about)
                image(member.cover, R.id.ivCover, false)
                image(member.avatar, R.id.ivAvatar, true)
                setupFollow(member.name)
                val group = header.findViewById<ChipGroup>(R.id.cgLinks)
                group.removeAllViews()
                for ((label, url) in member.links) {
                    val chip = Chip(this@MemberActivity)
                    chip.text = label
                    chip.setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    group.addView(chip)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                text(R.id.tvName, "Could not load profile: ${e.message}")
            }
        }
    }

    private fun showCounts(counts: Map<String, String>) {
        for ((button, name) in listOf(
            R.id.btnVideos to "Videos", R.id.btnFavourites to "Favourites", R.id.btnPlaylists to "Playlists"
        )) {
            val count = counts[name].orEmpty()
            header.findViewById<TextView>(button).text = if (count.isEmpty()) name else "$name\n($count)"
        }
    }

    private fun loadVideos(chosen: Tab) {
        job?.cancel()
        tab = chosen
        page = 1
        pages = null
        ended = false
        seen.clear()
        videos.submitList(emptyList())
        fetch(1)
    }

    /** Loads one numbered page, adding it to the list or replacing what is shown. */
    private fun fetch(target: Int, append: Boolean = false) {
        if (target < 1) return
        job?.cancel()
        loading = true
        text(R.id.tvStatus, "")
        footerText("Loading…")
        job = lifecycleScope.launch {
            try {
                val html = repository.html("$memberUrl${tab.path}?${tab.pageParam}=$target")
                if (!append) seen.clear()
                val all = if (tab == Tab.PLAYLISTS) MemberParser.playlists(html)
                else MemberParser.videos(html, tab.listId)
                val found = all.filter { seen.add(it.url) }
                if (found.isNotEmpty()) {
                    page = target
                    pages = MemberParser.pageCount(html) ?: pages
                    if (append) videos.appendList(found) else videos.submitList(found)
                }
                ended = found.isEmpty() || page >= (pages ?: Int.MAX_VALUE)
                if (videos.itemCount == 0) text(R.id.tvStatus, "Nothing found")
                showFooter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ended = true
                footerText("Load failed: ${e.message}. Tap to retry.")
            }
            loading = false
        }
    }

    private fun footerText(value: String) {
        footer.findViewById<TextView>(R.id.tvPage).text = value
    }

    private fun showFooter() {
        val paged = !Settings.endless(this) && videos.itemCount > 0
        footer.findViewById<View>(R.id.btnPrev).apply {
            visibility = if (paged) View.VISIBLE else View.GONE
            isEnabled = page > 1
        }
        footer.findViewById<View>(R.id.btnNext).apply {
            visibility = if (paged) View.VISIBLE else View.GONE
            isEnabled = page < (pages ?: Int.MAX_VALUE)
        }
        footerText(
            when {
                paged -> "Page $page" + (pages?.let { " of $it" } ?: "")
                ended && videos.itemCount > 0 -> "No more videos"
                else -> ""
            }
        )
    }

    private fun setupFollow(name: String) {
        val follow = header.findViewById<TextView>(R.id.btnFollow)
        fun refresh() {
            follow.text = if (Settings.isFollowing(this, name)) "Following" else "Follow"
        }
        refresh()
        follow.visibility = if (name.isBlank()) View.GONE else View.VISIBLE
        follow.setOnClickListener {
            Settings.toggleFollow(this, name, memberUrl)
            refresh()
        }
    }

    private fun text(id: Int, value: String) {
        val view = header.findViewById<TextView>(id)
        view.text = value
        view.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }

    private fun image(url: String, id: Int, round: Boolean) {
        val source = GlideUrl(url, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
        val request = Glide.with(this).load(source).error(R.color.card)
        (if (round) request.circleCrop() else request.centerCrop())
            .into(header.findViewById<ImageView>(id))
    }

    private enum class Tab(val path: String, val pageParam: String, val listId: String) {
        VIDEOS("videos/", "from_videos", "list_videos_uploaded_videos_items"),
        FAVOURITES("favourites/videos/", "from_fav_videos", "list_videos_favourite_videos_items"),
        PLAYLISTS("playlists/", "from", "list_playlists_created_playlists_items")
    }

    companion object {
        const val EXTRA_URL = "member_url"

        fun open(context: Context, url: String) {
            context.startActivity(Intent(context, MemberActivity::class.java).putExtra(EXTRA_URL, url))
        }
    }
}

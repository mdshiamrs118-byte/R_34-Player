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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = Regex("""/members/(\d+)""").find(intent.getStringExtra(EXTRA_URL).orEmpty())
            ?.groupValues?.get(1)?.toLongOrNull() ?: return finish()
        memberUrl = "${Http.SITE}members/$id/"
        setContentView(R.layout.activity_member)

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
            override fun getSpanSize(position: Int) = if (position == 0) columns else 1
        }
        list.layoutManager = grid
        val side = list.paddingLeft
        drawBehindStatusBar(list) { height ->
            list.updatePadding(top = height + side)
            list.scrollToPosition(0)
        }
        header = LayoutInflater.from(this).inflate(R.layout.header_member, list, false)
        videos = VideoAdapter { video ->
            startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, video.url))
        }
        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(header) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }
        list.adapter = ConcatAdapter(headerAdapter, videos)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) nav.show(false) else if (dy < -8) nav.show(true)
            }
        })

        header.findViewById<View>(R.id.btnVideos).setOnClickListener { loadVideos("videos/") }
        header.findViewById<View>(R.id.btnFavourites).setOnClickListener { loadVideos("favourites/videos/") }

        loadProfile(id)
        loadVideos("videos/")
    }

    private fun loadProfile(id: Long) {
        lifecycleScope.launch {
            try {
                val member = MemberParser.profile(repository.html(memberUrl), id)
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

    private fun loadVideos(path: String) {
        job?.cancel()
        videos.submitList(emptyList())
        text(R.id.tvStatus, "Loading…")
        job = lifecycleScope.launch {
            try {
                val found = MemberParser.videos(repository.html(memberUrl + path))
                videos.submitList(found)
                text(R.id.tvStatus, if (found.isEmpty()) "No videos found" else "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                text(R.id.tvStatus, "Load failed: ${e.message}. Tap a tab to retry.")
            }
        }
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

    companion object {
        const val EXTRA_URL = "member_url"

        fun open(context: Context, url: String) {
            context.startActivity(Intent(context, MemberActivity::class.java).putExtra(EXTRA_URL, url))
        }
    }
}

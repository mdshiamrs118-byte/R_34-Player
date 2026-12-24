package com.example.rule34video

import android.app.DownloadManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import android.view.WindowManager
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Http
import com.example.rule34video.data.Stream
import com.example.rule34video.data.VideoPage
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private var streams = emptyList<Stream>()
    private var current = 0
    private var fullscreen = false
    private var videoTitle = ""
    private lateinit var pageUrl: String
    private lateinit var playerView: PlayerView
    private lateinit var progress: ProgressBar
    private lateinit var message: TextView
    private lateinit var header: View
    private var expanded = false
    private lateinit var related: VideoAdapter
    private lateinit var nav: BottomBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        drawBehindNavigationBar()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pageUrl = intent.getStringExtra(EXTRA_URL) ?: return finish()

        progress = findViewById(R.id.progress)
        message = findViewById(R.id.tvMessage)
        playerView = findViewById(R.id.playerView)
        setupPlayer()
        setupList()
        resizePlayer()
        nav = BottomBar(findViewById(R.id.bottomNav)) { id ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, id)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Clicking the player's own button keeps its icon in step
                if (fullscreen) playerView.findViewById<View>(androidx.media3.ui.R.id.exo_fullscreen).performClick()
                else finish()
            }
        })

        load()
    }

    private fun setupPlayer() {
        val source = OkHttpDataSource.Factory(Http.client)
            .setUserAgent(Http.USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to pageUrl))
        val exo = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(15_000)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(source))
            .build()
        player = exo
        playerView.player = exo
        // Back and search follow the player controls
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener {
            findViewById<View>(R.id.topIcons).visibility = it
        })
        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<View>(R.id.btnSearch).setOnClickListener {
            player?.pause()
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, R.id.navSearch)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        playerView.setFullscreenButtonClickListener { setFullscreen(it) }

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                progress.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
            }

            override fun onPlayerError(error: PlaybackException) {
                if (current + 1 < streams.size) play(current + 1)
                else showError("Playback failed: ${error.errorCodeName}")
            }
        })
    }

    private fun setupList() {
        header = findViewById(R.id.details)
        header.visibility = View.INVISIBLE
        related = VideoAdapter { video ->
            startActivity(Intent(this, PlayerActivity::class.java).putExtra(EXTRA_URL, video.url))
        }
        showRelated()
        header.findViewById<View>(R.id.btnViewAll).setOnClickListener {
            expanded = !expanded
            showRelated()
        }
        header.findViewById<View>(R.id.btnMoreAbout).setOnClickListener {
            val about = header.findViewById<TextView>(R.id.tvAbout)
            val open = about.maxLines == 3
            about.maxLines = if (open) Int.MAX_VALUE else 3
            (it as TextView).text = if (open) "Show less ⌃" else "Show more ⌄"
        }
        findViewById<NestedScrollView>(R.id.scroll).setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, y, _, oldY ->
                if (y - oldY > 8) nav.show(false) else if (oldY - y > 8) nav.show(true)
            }
        )

        header.findViewById<View>(R.id.btnQuality).setOnClickListener { chooseQuality() }
        header.findViewById<View>(R.id.btnDownload).setOnClickListener { download() }
        header.findViewById<View>(R.id.btnShare).setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pageUrl)
            startActivity(Intent.createChooser(send, "Share"))
        }
        header.findViewById<View>(R.id.btnBrowser).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl)))
            } catch (e: android.content.ActivityNotFoundException) {
                toast("No browser found")
            }
        }
    }

    /** A sideways row of cards, or the full grid after "View All". */
    private fun showRelated() {
        val list = header.findViewById<RecyclerView>(R.id.rvRelated)
        related.cardWidth = if (expanded) 0 else (220 * resources.displayMetrics.density).toInt()
        list.layoutManager = if (expanded) GridLayoutManager(this, Settings.columns(this))
        else LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        list.adapter = null
        list.recycledViewPool.clear()
        list.adapter = related
        header.findViewById<TextView>(R.id.btnViewAll).text = if (expanded) "Show less" else "View All ›"
    }

    private fun load() {
        progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val page = VideoRepository().fetchPage(pageUrl)
                show(page)
                streams = page.streams
                if (streams.isEmpty()) showError("No video link found on this page")
                else play(streams.indexOfFirst { it.quality <= 720 }.coerceAtLeast(0))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError("Could not load video: ${e.message}")
            }
        }
    }

    private fun show(page: VideoPage) {
        videoTitle = page.title
        findViewById<TextView>(R.id.tvVideoTitle).text = page.title
        val best = page.streams.firstOrNull { it.quality > 0 }?.label
        text(R.id.tvStats, listOf(best.orEmpty(), page.duration, page.stats).filter { it.isNotBlank() }.joinToString(" • "))
        section(R.id.aboutSection, R.id.tvAbout, page.about)
        section(R.id.uploaderSection, R.id.tvUploader, page.uploader)
        setupUploader(page)
        chips(R.id.characterSection, R.id.cgCharacters, page.characters)
        chips(R.id.artistSection, R.id.cgArtists, page.artists)
        chips(R.id.categorySection, R.id.cgCategories, page.categories)
        chips(R.id.tagSection, R.id.cgTags, page.tags)
        header.findViewById<View>(R.id.tvRelated).visibility =
            if (page.related.isEmpty()) View.GONE else View.VISIBLE
        header.visibility = View.VISIBLE
        related.submitList(page.related)
    }

    private fun setupUploader(page: VideoPage) {
        val avatar = header.findViewById<ImageView>(R.id.ivAvatar)
        if (page.avatar.isNotEmpty()) {
            val url = GlideUrl(page.avatar, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
            Glide.with(this).load(url).circleCrop().into(avatar)
        }
        val follow = header.findViewById<TextView>(R.id.btnFollow)
        fun refresh() {
            follow.text = if (Settings.isFollowing(this, page.uploader)) "Following" else "Follow"
        }
        refresh()
        follow.setOnClickListener {
            Settings.toggleFollow(this, page.uploader, page.uploaderUrl)
            refresh()
        }
        header.findViewById<View>(R.id.uploaderSection).setOnClickListener {
            if (page.uploaderUrl.isNotEmpty()) {
                player?.pause()
                MemberActivity.open(this, page.uploaderUrl)
            }
        }
    }

    private fun text(id: Int, value: String) {
        header.findViewById<TextView>(id).text = value
    }

    private fun section(sectionId: Int, textId: Int, value: String) {
        header.findViewById<View>(sectionId).visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        text(textId, value)
    }

    private fun chips(sectionId: Int, groupId: Int, names: List<String>) {
        header.findViewById<View>(sectionId).visibility = if (names.isEmpty()) View.GONE else View.VISIBLE
        val group = header.findViewById<ChipGroup>(groupId)
        group.removeAllViews()
        for (name in names) {
            val chip = Chip(this)
            chip.text = name
            chip.setTextColor(ContextCompat.getColor(this, R.color.white))
            chip.chipBackgroundColor = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.card))
            chip.chipStrokeColor = ColorStateList.valueOf(0x33FFFFFF)
            chip.chipStrokeWidth = resources.displayMetrics.density
            chip.setOnClickListener {
                player?.pause()
                startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_QUERY, name))
            }
            group.addView(chip)
        }
    }

    private fun play(index: Int) {
        val exo = player ?: return
        val position = exo.currentPosition
        current = index
        message.visibility = View.GONE
        text(R.id.btnQuality, "⚙ ${streams[index].label} ⌄")
        exo.setMediaItem(MediaItem.fromUri(streams[index].url), position)
        exo.prepare()
        exo.play()
    }

    private fun chooseQuality() {
        if (streams.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Quality")
            .setItems(streams.map { it.label }.toTypedArray()) { _, index -> play(index) }
            .show()
    }

    private fun download() {
        val stream = streams.getOrNull(current) ?: return
        try {
            val name = videoTitle.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(60).ifEmpty { "video" }
            val file = "${name}_${stream.label}.mp4"
            val cookies = Http.client.cookieJar.loadForRequest(stream.url.toHttpUrl())
                .joinToString("; ") { "${it.name}=${it.value}" }
            val request = DownloadManager.Request(Uri.parse(stream.url))
                .setTitle(file)
                .addRequestHeader("Referer", pageUrl)
                .addRequestHeader("User-Agent", Http.USER_AGENT)
                .addRequestHeader("Cookie", cookies)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            // Older Android needs a storage permission for the public folder, so use the app's own
            if (Build.VERSION.SDK_INT >= 29) {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, file)
            } else {
                request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, file)
            }
            (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            toast("Download started")
        } catch (e: Exception) {
            toast("Download failed: ${e.message}")
        }
    }

    private fun setFullscreen(on: Boolean) {
        fullscreen = on
        // Fullscreen video may also use the area beside a notch or camera hole
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (on) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        }
        requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) bars.hide(WindowInsetsCompat.Type.systemBars())
        else bars.show(WindowInsetsCompat.Type.systemBars())
        val visibility = if (on) View.GONE else View.VISIBLE
        findViewById<View>(R.id.scroll).visibility = visibility
        findViewById<View>(R.id.bottomNav).visibility = visibility
        resizePlayer()
    }

    private fun resizePlayer() {
        val frame = findViewById<View>(R.id.playerFrame)
        val metrics = resources.displayMetrics
        val params = frame.layoutParams
        params.height = if (fullscreen) ViewGroup.LayoutParams.MATCH_PARENT
        else minOf(metrics.widthPixels * 9 / 16, metrics.heightPixels / 2)
        frame.layoutParams = params
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        resizePlayer()
    }

    private fun showError(text: String) {
        progress.visibility = View.GONE
        message.text = text
        message.visibility = View.VISIBLE
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "video_url"
    }
}

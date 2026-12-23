package com.example.rule34video

import android.app.DownloadManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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
import androidx.recyclerview.widget.ConcatAdapter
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
    private lateinit var related: VideoAdapter
    private lateinit var nav: BottomBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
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
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(source))
            .build()
        player = exo
        playerView.player = exo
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
        val list = findViewById<RecyclerView>(R.id.recyclerView)
        // The list needs its layout manager before a child can be inflated for it
        val columns = Settings.columns(this)
        val grid = GridLayoutManager(this, columns)
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0) columns else 1
        }
        list.layoutManager = grid
        header = LayoutInflater.from(this).inflate(R.layout.header_video, list, false)
        header.visibility = View.INVISIBLE
        related = VideoAdapter { video ->
            startActivity(Intent(this, PlayerActivity::class.java).putExtra(EXTRA_URL, video.url))
        }

        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(header) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }

        list.adapter = ConcatAdapter(headerAdapter, related)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) nav.show(false) else if (dy < -8) nav.show(true)
            }
        })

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
        text(R.id.tvStats, page.stats)
        section(R.id.aboutSection, R.id.tvAbout, page.about)
        section(R.id.uploaderSection, R.id.tvUploader, page.uploader)
        chips(R.id.artistSection, R.id.cgArtists, page.artists)
        chips(R.id.categorySection, R.id.cgCategories, page.categories)
        chips(R.id.tagSection, R.id.cgTags, page.tags)
        header.findViewById<View>(R.id.tvRelated).visibility =
            if (page.related.isEmpty()) View.GONE else View.VISIBLE
        header.visibility = View.VISIBLE
        related.submitList(page.related)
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
        text(R.id.btnQuality, "⚙\n${streams[index].label}")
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
        requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) bars.hide(WindowInsetsCompat.Type.systemBars())
        else bars.show(WindowInsetsCompat.Type.systemBars())
        val visibility = if (on) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tvVideoTitle).visibility = visibility
        findViewById<View>(R.id.recyclerView).visibility = visibility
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

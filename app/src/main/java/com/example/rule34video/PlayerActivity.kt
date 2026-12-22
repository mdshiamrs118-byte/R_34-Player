package com.example.rule34video

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ProgressBar
import android.widget.TextView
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
import com.example.rule34video.data.Http
import com.example.rule34video.data.Stream
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private var streams = emptyList<Stream>()
    private var current = 0
    private lateinit var progress: ProgressBar
    private lateinit var message: TextView
    private lateinit var qualityButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        progress = findViewById(R.id.progress)
        message = findViewById(R.id.tvMessage)
        qualityButton = findViewById(R.id.tvQuality)

        val pageUrl = intent.getStringExtra(EXTRA_URL) ?: return finish()

        val source = OkHttpDataSource.Factory(Http.client)
            .setUserAgent(Http.USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to pageUrl))
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(source))
            .build()
        player = exo
        findViewById<PlayerView>(R.id.playerView).player = exo

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                progress.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
            }

            // If one quality fails, try the next one down
            override fun onPlayerError(error: PlaybackException) {
                if (current + 1 < streams.size) play(current + 1)
                else showError("Playback failed: ${error.errorCodeName}")
            }
        })

        qualityButton.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Quality")
                .setItems(streams.map { it.label }.toTypedArray()) { _, index -> play(index) }
                .show()
        }

        lifecycleScope.launch {
            try {
                streams = VideoRepository().fetchStreams(pageUrl)
                if (streams.isEmpty()) showError("No video link found on this page")
                // Start at 720p or below to limit buffering
                else play(streams.indexOfFirst { it.quality <= 720 }.coerceAtLeast(0))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError("Could not load video: ${e.message}")
            }
        }
    }

    private fun play(index: Int) {
        val exo = player ?: return
        val position = exo.currentPosition
        current = index
        message.visibility = View.GONE
        qualityButton.text = streams[index].label
        qualityButton.visibility = View.VISIBLE
        exo.setMediaItem(MediaItem.fromUri(streams[index].url), position)
        exo.prepare()
        exo.play()
    }

    private fun showError(text: String) {
        progress.visibility = View.GONE
        message.text = text
        message.visibility = View.VISIBLE
    }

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

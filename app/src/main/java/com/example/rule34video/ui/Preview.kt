package com.example.rule34video.ui

import android.view.TextureView
import android.view.ViewGroup
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.rule34video.data.Http

/** Plays one silent, looping preview at a time on top of a thumbnail. */
object Preview {
    private var player: ExoPlayer? = null
    private var host: ViewGroup? = null
    private var texture: TextureView? = null

    fun start(frame: ViewGroup, url: String) {
        stop()
        val context = frame.context.applicationContext
        val source = OkHttpDataSource.Factory(Http.client)
            .setUserAgent(Http.USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to Http.SITE))
        // Transparent until the first frame, so the thumbnail shows while loading
        val view = TextureView(frame.context)
        view.isOpaque = false
        frame.addView(view, 1, ViewGroup.LayoutParams(-1, -1))

        val exo = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(source))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = stop()
        })
        exo.setVideoTextureView(view)
        exo.volume = 0f
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.play()

        player = exo
        host = frame
        lift(frame, true)
        texture = view
    }

    fun stop() {
        val exo = player ?: return
        player = null
        exo.release()
        texture?.let { host?.removeView(it) }
        host?.let { lift(it, false) }
        texture = null
        host = null
    }

    /** Pops the whole card up while its preview plays. */
    private fun lift(frame: ViewGroup, up: Boolean) {
        val card = frame.parent as? ViewGroup ?: return
        val scale = if (up) 1.04f else 1f
        val height = if (up) 6 * card.resources.displayMetrics.density else 0f
        card.animate().scaleX(scale).scaleY(scale).translationZ(height).setDuration(160).start()
    }

    /** Stops only if the preview is playing in this frame. */
    fun stopIn(frame: ViewGroup) {
        if (host === frame) stop()
    }
}

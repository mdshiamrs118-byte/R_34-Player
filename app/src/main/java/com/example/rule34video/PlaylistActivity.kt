package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import com.example.rule34video.util.MemberParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class PlaylistActivity : ScaledActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(PlayerActivity.EXTRA_URL) ?: return finish()
        setContentView(R.layout.activity_member)
        drawBehindNavigationBar()

        BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        val name = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val heading = TextView(this).apply {
            textSize = 20f
            setTextColor(android.graphics.Color.BLACK)
            setPadding(24, 24, 24, 24)
            text = name
        }
        val videos = VideoAdapter { video ->
            startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, video.url))
        }
        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                heading.layoutParams = RecyclerView.LayoutParams(-1, -2)
                return object : RecyclerView.ViewHolder(heading) {}
            }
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

        lifecycleScope.launch {
            try {
                val found = MemberParser.playlistVideos(VideoRepository().html(url))
                videos.submitList(found)
                if (found.isEmpty()) heading.text = "$name\nNo videos found"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                heading.text = "$name\nLoad failed: ${e.message}"
            }
        }
    }

    companion object {
        const val EXTRA_TITLE = "title"
    }
}

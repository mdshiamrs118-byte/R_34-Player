package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val repository = VideoRepository()
    private lateinit var adapter: VideoAdapter
    private lateinit var refresh: SwipeRefreshLayout
    private lateinit var message: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        refresh = findViewById(R.id.swipeRefresh)
        message = findViewById(R.id.tvMessage)
        adapter = VideoAdapter { video ->
            startActivity(
                Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, video.url)
            )
        }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        val columns = (resources.configuration.screenWidthDp / 180).coerceAtLeast(2)
        list.layoutManager = GridLayoutManager(this, columns)
        list.adapter = adapter

        refresh.setColorSchemeResources(R.color.accent)
        refresh.setOnRefreshListener { loadVideos() }
        loadVideos()
    }

    private fun loadVideos() {
        refresh.isRefreshing = true
        message.visibility = View.GONE
        lifecycleScope.launch {
            try {
                val videos = repository.fetchHomeVideos(1)
                adapter.submitList(videos)
                if (videos.isEmpty()) showMessage("No videos found. Pull down to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("Load failed: ${e.message}\nPull down to retry.")
            } finally {
                refresh.isRefreshing = false
            }
        }
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }
}

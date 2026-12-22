package com.example.rule34video

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: VideoAdapter
    private val repository = VideoRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recyclerView = findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)

        adapter = VideoAdapter { video ->
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(video.url)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "No browser found", Toast.LENGTH_SHORT).show()
            }
        }
        recyclerView.adapter = adapter

        loadVideos()
    }

    private fun loadVideos() {
        lifecycleScope.launch {
            try {
                val videos = repository.fetchHomeVideos(1)
                adapter.submitList(videos)
                if (videos.isEmpty()) {
                    Toast.makeText(this@MainActivity, "No videos found", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
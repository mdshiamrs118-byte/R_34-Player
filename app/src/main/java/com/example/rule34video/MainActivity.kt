package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.ui.VideoAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val repository = VideoRepository()
    private lateinit var adapter: VideoAdapter
    private lateinit var refresh: SwipeRefreshLayout
    private lateinit var message: TextView
    private var query = ""
    private var job: Job? = null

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
        val search = findViewById<EditText>(R.id.searchInput)
        search.setOnEditorActionListener { view, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            query = view.text.toString().trim()
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(view.windowToken, 0)
            adapter.submitList(emptyList())
            loadVideos()
            true
        }

        // A tapped tag or category opens this screen with a search already filled in
        val startQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        query = startQuery
        search.setText(startQuery)

        // Back leaves the search results before it leaves the app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (query == startQuery) {
                    finish()
                } else {
                    query = startQuery
                    search.setText(startQuery)
                    adapter.submitList(emptyList())
                    loadVideos()
                }
            }
        })
        loadVideos()
    }

    private fun loadVideos() {
        job?.cancel()
        refresh.isRefreshing = true
        message.visibility = View.GONE
        job = lifecycleScope.launch {
            try {
                val videos = if (query.isEmpty()) repository.fetchHomeVideos() else repository.search(query)
                adapter.submitList(videos)
                if (videos.isEmpty()) showMessage("No videos found. Pull down to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("Load failed: ${e.message}\nPull down to retry.")
            }
            refresh.isRefreshing = false
        }
    }

    companion object {
        const val EXTRA_QUERY = "query"
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }
}

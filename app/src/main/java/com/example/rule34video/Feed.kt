package com.example.rule34video

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.rule34video.data.VideoItem
import com.example.rule34video.ui.VideoAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One swipe-to-refresh grid of videos. Home and Search each have their own. */
class Feed(
    root: View,
    private val scope: CoroutineScope,
    private val fetch: suspend () -> List<VideoItem>,
    onClick: (VideoItem) -> Unit,
    onScroll: (Int) -> Unit
) {
    private val refresh: SwipeRefreshLayout = root.findViewById(R.id.swipeRefresh)
    private val list: RecyclerView = root.findViewById(R.id.recyclerView)
    private val message: TextView = root.findViewById(R.id.tvMessage)
    private val adapter = VideoAdapter(onClick)
    private var job: Job? = null

    init {
        list.layoutManager = GridLayoutManager(list.context, Settings.columns(list.context))
        list.adapter = adapter
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = onScroll(dy)
        })
        refresh.setColorSchemeResources(R.color.accent)
        refresh.setOnRefreshListener { load() }
    }

    fun setColumns(count: Int) {
        (list.layoutManager as GridLayoutManager).spanCount = count
    }

    fun clear() {
        adapter.submitList(emptyList())
    }

    fun load() {
        job?.cancel()
        refresh.isRefreshing = true
        message.visibility = View.GONE
        job = scope.launch {
            try {
                val videos = fetch()
                adapter.submitList(videos)
                if (videos.isEmpty()) show("No videos found. Pull down to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show("Load failed: ${e.message}\nPull down to retry.")
            }
            refresh.isRefreshing = false
        }
    }

    /** Scrolls up if the list is scrolled down, otherwise reloads. */
    fun topOrRefresh() {
        if (list.canScrollVertically(-1)) toTop() else load()
    }

    fun toTop() {
        // Jump close first so a long list does not take ages to scroll
        val manager = list.layoutManager as GridLayoutManager
        if (manager.findFirstVisibleItemPosition() > 20) list.scrollToPosition(20)
        list.smoothScrollToPosition(0)
    }

    private fun show(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }
}

package com.example.rule34video

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.rule34video.data.VideoItem
import com.example.rule34video.ui.VideoAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One swipe-to-refresh grid of videos, either endless or split into pages. */
class Feed(
    root: View,
    private val scope: CoroutineScope,
    private val fetch: suspend (Int) -> List<VideoItem>,
    onClick: (VideoItem) -> Unit,
    onScroll: (Int) -> Unit
) {
    private val context = root.context
    private val refresh: SwipeRefreshLayout = root.findViewById(R.id.swipeRefresh)
    private val list: RecyclerView = root.findViewById(R.id.recyclerView)
    private val message: TextView = root.findViewById(R.id.tvMessage)
    private val adapter = VideoAdapter(onClick)
    private val manager = GridLayoutManager(context, Settings.columns(context))
    private val footer: View
    private var shown = emptyList<String>()
    private val seen = mutableSetOf<String>()
    private var job: Job? = null
    private var page = 1
    private var loading = false
    private var ended = false
    private var failed = false

    init {
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) =
                if (position >= adapter.itemCount) manager.spanCount else 1
        }
        list.layoutManager = manager
        footer = LayoutInflater.from(context).inflate(R.layout.view_footer, list, false)
        val footerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(footer) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }
        list.adapter = ConcatAdapter(adapter, footerAdapter)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                onScroll(dy)
                loadMore()
            }
        })
        footer.findViewById<View>(R.id.btnPrev).setOnClickListener { load(page - 1) }
        footer.findViewById<View>(R.id.btnNext).setOnClickListener { load(page + 1) }
        footer.findViewById<View>(R.id.tvPage).setOnClickListener {
            if (failed) {
                failed = false
                loadMore()
            }
        }
        refresh.setColorSchemeResources(R.color.accent)
        refresh.setOnRefreshListener { load() }
        updateFooter()
    }

    fun setColumns(count: Int) {
        manager.spanCount = count
    }

    /** Leaves room for the top bar that floats over the list. */
    fun setTopInset(height: Int) {
        val atTop = !list.canScrollVertically(-1)
        val side = list.paddingLeft
        list.setPadding(side, height + side, side, list.paddingBottom)
        if (atTop) list.scrollToPosition(0)
        val density = context.resources.displayMetrics.density
        refresh.setProgressViewOffset(false, height, height + (24 * density).toInt())
    }

    fun clear() {
        job?.cancel()
        loading = false
        refresh.isRefreshing = false
        page = 1
        ended = false
        shown = emptyList()
        seen.clear()
        adapter.submitList(emptyList())
        updateFooter()
    }

    /** Endless mode reloads from the start; page mode loads the wanted page. */
    fun load(target: Int = if (Settings.endless(context)) 1 else page) {
        if (target < 1) return
        job?.cancel()
        loading = true
        failed = false
        refresh.isRefreshing = true
        message.visibility = View.GONE
        job = scope.launch {
            try {
                val videos = fetch(target)
                val urls = videos.map { it.url }
                if (target > page && (videos.isEmpty() || urls == shown)) {
                    toast("No more videos")
                } else {
                    val moved = target != page
                    page = target
                    shown = urls
                    seen.clear()
                    seen.addAll(urls)
                    ended = videos.isEmpty()
                    adapter.submitList(videos)
                    if (moved) list.scrollToPosition(0)
                    if (videos.isEmpty()) show("No videos found. Pull down to retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (adapter.itemCount == 0) show("Load failed: ${e.message}\nPull down to retry.")
                else toast("Load failed: ${e.message}")
            }
            loading = false
            refresh.isRefreshing = false
            updateFooter()
            list.post { loadMore() }
        }
    }

    private fun loadMore() {
        if (!Settings.endless(context) || loading || ended || failed || adapter.itemCount == 0) return
        val last = manager.findLastVisibleItemPosition()
        if (last < 0 || last < adapter.itemCount - 7) return
        loading = true
        // Posted because the list cannot be changed in the middle of a scroll
        list.post { updateFooter() }
        job = scope.launch {
            try {
                val fresh = fetch(page + 1).filter { seen.add(it.url) }
                if (fresh.isEmpty()) {
                    ended = true
                } else {
                    page++
                    adapter.appendList(fresh)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
            loading = false
            updateFooter()
        }
    }

    private fun updateFooter() {
        val endless = Settings.endless(context)
        val hasItems = adapter.itemCount > 0
        val buttons = if (!endless && hasItems) View.VISIBLE else View.GONE
        footer.findViewById<View>(R.id.btnPrev).apply {
            visibility = buttons
            isEnabled = page > 1
        }
        footer.findViewById<View>(R.id.btnNext).visibility = buttons
        footer.findViewById<TextView>(R.id.tvPage).text = when {
            !hasItems -> ""
            !endless -> "Page $page"
            failed -> "Could not load more. Tap to retry."
            ended -> "No more videos"
            loading -> "Loading…"
            else -> ""
        }
    }

    /** Scrolls up if the list is scrolled down, otherwise reloads. */
    fun topOrRefresh() {
        if (list.canScrollVertically(-1)) toTop() else load()
    }

    fun toTop() {
        // Jump close first so a long list does not take ages to scroll
        if (manager.findFirstVisibleItemPosition() > 20) list.scrollToPosition(20)
        list.smoothScrollToPosition(0)
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun show(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }
}

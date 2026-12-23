package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Tag
import com.example.rule34video.data.TagWiki
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TagsActivity : AppCompatActivity() {

    private val tags = mutableListOf<Tag>()
    private var group = ""
    private var query = ""
    private var job: Job? = null
    private var loading = false
    private var ended = false

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_tag, parent, false)
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tag = tags[position]
            holder.itemView.findViewById<TextView>(R.id.tvName).text = tag.name
            holder.itemView.findViewById<TextView>(R.id.tvDetail).text = tag.detail
            holder.itemView.findViewById<TextView>(R.id.tvCount).text =
                if (tag.videos.isEmpty()) "" else "${tag.videos} videos"
            holder.itemView.setOnClickListener {
                SearchHistory.add(this@TagsActivity, tag.name)
                startActivity(
                    Intent(this@TagsActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_QUERY, tag.name)
                )
            }
        }

        override fun getItemCount() = tags.size
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tags)

        val nav = BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        val manager = LinearLayoutManager(this)
        list.layoutManager = manager
        list.adapter = adapter
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) nav.show(false) else if (dy < -8) nav.show(true)
                if (dy > 0 && manager.findLastVisibleItemPosition() >= tags.size - 10) load(false)
            }
        })
        findViewById<View>(R.id.tvStatus).setOnClickListener {
            ended = false
            load(tags.isEmpty())
        }

        findViewById<EditText>(R.id.searchInput).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val text = s.toString().trim()
                if (text == query) return
                query = text
                load(true, 300)
            }
        })

        val groups = findViewById<ChipGroup>(R.id.cgGroups)
        for ((slug, name) in GROUPS) {
            addChip(groups, name, slug.isEmpty()) {
                group = slug
                load(true)
            }
        }

        load(true)
    }

    private fun addChip(parent: ChipGroup, label: String, checked: Boolean, onClick: () -> Unit) {
        val chip = layoutInflater.inflate(R.layout.chip_filter, parent, false) as Chip
        chip.id = View.generateViewId()
        chip.text = label
        parent.addView(chip)
        chip.isChecked = checked
        chip.setOnClickListener { onClick() }
    }

    private fun load(reset: Boolean, wait: Long = 0) {
        if (!reset && (loading || ended)) return
        job?.cancel()
        loading = true
        if (reset) {
            ended = false
            tags.clear()
            adapter.notifyDataSetChanged()
        }
        status("Loading…")
        job = lifecycleScope.launch {
            delay(wait)
            try {
                val page = TagWiki.load(group, query, tags.size)
                val known = tags.map { it.name }.toSet()
                val fresh = page.filterNot { it.name in known }
                ended = fresh.isEmpty()
                val start = tags.size
                tags.addAll(fresh)
                adapter.notifyItemRangeInserted(start, fresh.size)
                status(if (tags.isEmpty()) "No tags found" else "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ended = !reset
                status("Load failed: ${e.message}. Tap to retry.")
            }
            loading = false
        }
    }

    private fun status(text: String) {
        val view = findViewById<TextView>(R.id.tvStatus)
        view.text = text
        view.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    private companion object {
        val GROUPS = listOf(
            "" to "All tags", "body" to "Body & features", "positions" to "Positions & acts",
            "moments" to "Moments", "camera" to "Camera", "motion" to "Motion", "sizes" to "Sizes",
            "style" to "Style & genre", "characters" to "Characters",
            "categories" to "Categories", "other" to "Other tags"
        )
    }
}

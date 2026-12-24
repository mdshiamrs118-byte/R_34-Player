package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import androidx.core.view.updatePadding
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
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

class TagsActivity : AppCompatActivity() {

    private val tags = mutableListOf<Tag>()
    private var group = ""
    private var query = ""
    private var az = false
    private var letter = ""
    private var offset = 0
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
            holder.itemView.findViewById<View>(R.id.tvDraft).visibility =
                if (tag.draft) View.VISIBLE else View.GONE
            holder.itemView.findViewById<TextView>(R.id.tvCount).text =
                if (tag.videos < 0) "" else NumberFormat.getIntegerInstance().format(tag.videos)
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
        drawBehindNavigationBar()

        val nav = BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        val tagsHeader = findViewById<View>(R.id.tagsHeader)
        drawBehindStatusBar(tagsHeader) { tagsHeader.updatePadding(top = it) }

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

        val groups = findViewById<ViewGroup>(R.id.groupRow)
        for ((slug, label) in GROUPS) {
            val pill = pill(groups, label) {
                group = slug
                load(true)
            }
            pill.isSelected = slug.isEmpty()
        }

        val letters = findViewById<ChipGroup>(R.id.cgLetters)
        for (value in listOf("All") + ('A'..'Z').map { it.toString() }) {
            val key = pill(letters, value) {
                letter = if (value == "All") "" else value
                load(true)
            }
            key.minWidth = (38 * resources.displayMetrics.density).toInt()
            key.setPadding(0, key.paddingTop, 0, key.paddingBottom)
            key.isSelected = value == "All"
        }

        val popular = findViewById<TextView>(R.id.btnPopular)
        val alphabet = findViewById<TextView>(R.id.btnAz)
        popular.isSelected = true
        fun sort(byName: Boolean) {
            az = byName
            popular.isSelected = !byName
            alphabet.isSelected = byName
            letters.visibility = if (byName) View.VISIBLE else View.GONE
            if (!byName) {
                letter = ""
                select(letters, letters.getChildAt(0))
            }
            load(true)
        }
        popular.setOnClickListener { sort(false) }
        alphabet.setOnClickListener { sort(true) }

        load(true)
    }

    private fun select(parent: ViewGroup, chosen: View) {
        for (i in 0 until parent.childCount) parent.getChildAt(i).isSelected = parent.getChildAt(i) === chosen
    }

    private fun pill(parent: ViewGroup, label: String, onClick: () -> Unit): TextView {
        val view = layoutInflater.inflate(R.layout.tag_pill, parent, false) as TextView
        view.text = label
        parent.addView(view)
        view.setOnClickListener {
            select(parent, view)
            onClick()
        }
        return view
    }

    private fun load(reset: Boolean, wait: Long = 0) {
        if (!reset && (loading || ended)) return
        job?.cancel()
        loading = true
        if (reset) {
            ended = false
            offset = 0
            tags.clear()
            adapter.notifyDataSetChanged()
            val name = GROUPS.first { it.first == group }.second.substringBefore("  ")
            findViewById<TextView>(R.id.tvSection).text =
                (if (group.isEmpty()) "All tags" else name) + if (az) " A–Z" else ""
        }
        status("Loading…")
        job = lifecycleScope.launch {
            delay(wait)
            try {
                val page = TagWiki.load(group, query, az, letter, offset)
                offset += page.received
                val known = tags.map { it.key }.toSet()
                val fresh = page.tags.filterNot { it.key in known }
                ended = page.received == 0 || offset >= page.total
                val start = tags.size
                tags.addAll(fresh)
                adapter.notifyItemRangeInserted(start, fresh.size)
                status(if (tags.isEmpty()) "No tags found" else "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ended = true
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
            "" to "All  10,961", "body" to "Body  1,682", "positions" to "Positions  796",
            "moments" to "Moments  149", "camera" to "Camera  68", "motion" to "Motion  53",
            "sizes" to "Sizes  129", "style" to "Style  661", "characters" to "Characters  4,818",
            "categories" to "Categories  2,423", "other" to "Other  182"
        )
    }
}

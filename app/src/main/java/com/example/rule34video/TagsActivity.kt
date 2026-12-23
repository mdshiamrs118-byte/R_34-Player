package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject

class TagsActivity : AppCompatActivity() {

    private data class Tag(val name: String, val videos: Int, val meaning: String)

    private var all = emptyList<Tag>()
    private var shown = emptyList<Tag>()
    private var group = "body"
    private var job: Job? = null
    private lateinit var list: RecyclerView
    private lateinit var filter: EditText
    private lateinit var status: TextView

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_suggestion, parent, false)
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tag = shown[position]
            val view = holder.itemView
            view.findViewById<TextView>(R.id.tvBadge).text = "#"
            view.findViewById<TextView>(R.id.tvName).text = tag.name
            view.findViewById<TextView>(R.id.tvDetail).apply {
                maxLines = 4
                text = "${tag.videos} videos\n${tag.meaning}"
            }
            view.setOnClickListener {
                startActivity(
                    Intent(this@TagsActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_QUERY, tag.name)
                )
            }
            // Long press shows the whole definition
            view.setOnLongClickListener {
                AlertDialog.Builder(this@TagsActivity)
                    .setTitle(tag.name)
                    .setMessage(tag.meaning)
                    .setPositiveButton("Close", null)
                    .show()
                true
            }
        }

        override fun getItemCount() = shown.size
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tags)
        group = savedInstanceState?.getString("group") ?: group
        list = findViewById(R.id.recyclerView)
        filter = findViewById(R.id.filterInput)
        status = findViewById(R.id.tvStatus)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        val nav = BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        nav.highlight(R.id.navTags)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) nav.show(false) else if (dy < -8) nav.show(true)
            }
        })

        filter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = applyFilter()
        })
        filter.setOnEditorActionListener { _, actionId, _ ->
            val words = filter.text.toString().trim()
            if (actionId != EditorInfo.IME_ACTION_SEARCH || words.isEmpty()) return@setOnEditorActionListener false
            startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_QUERY, words))
            true
        }
        load()
    }

    // Tapping the Tags button while already here goes back to the top
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        findViewById<AppBarLayout>(R.id.appBar).setExpanded(true)
        list.scrollToPosition(0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("group", group)
    }

    private fun load() {
        job?.cancel()
        all = emptyList()
        applyFilter()
        status.text = "Loading…"
        job = lifecycleScope.launch {
            try {
                val root = JSONObject(
                    VideoRepository().html("${Http.SITE}tag_wiki.php?action=tags&view=group&g=$group&limit=100")
                )
                showGroups(root)
                val items = root.getJSONArray("items")
                all = (0 until items.length()).map {
                    val item = items.getJSONObject(it)
                    Tag(item.getString("n"), item.optInt("v"), item.optString("s"))
                }
                applyFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "Could not load tags. Tap here to retry.\n${e.message}"
                status.setOnClickListener { load() }
            }
        }
    }

    private fun showGroups(root: JSONObject) {
        val groups = root.optJSONArray("groups") ?: return
        val chips = findViewById<ChipGroup>(R.id.cgGroups)
        chips.removeAllViews()
        for (i in 0 until groups.length()) {
            val item = groups.getJSONObject(i)
            val slug = item.getString("slug")
            val chip = Chip(this)
            chip.text = item.optString("short", slug)
            chip.isCheckable = true
            chip.isChecked = slug == group
            chip.setOnClickListener {
                group = slug
                load()
            }
            chips.addView(chip)
        }
    }

    private fun applyFilter() {
        val words = filter.text.toString().trim()
        shown = all.filter { it.name.contains(words, ignoreCase = true) }
        adapter.notifyDataSetChanged()
        status.text = if (shown.isEmpty() && all.isNotEmpty()) "No match here. Press search to look for videos." else ""
    }
}

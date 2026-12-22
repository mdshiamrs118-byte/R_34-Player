package com.example.rule34video

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.VideoItem
import com.example.rule34video.data.VideoRepository

class MainActivity : AppCompatActivity() {

    private val repository = VideoRepository()
    private lateinit var home: Feed
    private lateinit var results: Feed
    private lateinit var search: EditText
    private lateinit var nav: View
    private var tab = R.id.navHome
    private var query = ""
    private var navShown = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        nav = findViewById(R.id.bottomNav)
        search = findViewById(R.id.searchInput)

        home = Feed(findViewById(R.id.homeFeed), lifecycleScope,
            { repository.fetchHomeVideos() }, ::open, ::onScroll)
        results = Feed(findViewById(R.id.searchFeed), lifecycleScope,
            { if (query.isEmpty()) emptyList() else repository.search(query) }, ::open, ::onScroll)

        // A tapped tag or category arrives as a search
        val startQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        query = savedInstanceState?.getString("query") ?: startQuery
        search.setText(query)

        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            query = search.text.toString().trim()
            hideKeyboard()
            results.clear()
            results.load()
            true
        }

        findViewById<View>(R.id.navHome).setOnClickListener {
            if (tab == R.id.navHome) home.topOrRefresh() else select(R.id.navHome)
        }
        findViewById<View>(R.id.navSearch).setOnClickListener {
            if (tab == R.id.navSearch) {
                results.toTop()
                search.requestFocus()
                keyboard().showSoftInput(search, 0)
            } else select(R.id.navSearch)
        }
        findViewById<View>(R.id.navSettings).setOnClickListener { select(R.id.navSettings) }
        findViewById<View>(R.id.btnLess).setOnClickListener { changeColumns(-1) }
        findViewById<View>(R.id.btnMore).setOnClickListener { changeColumns(1) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (startQuery.isEmpty() && tab != R.id.navHome) select(R.id.navHome) else finish()
            }
        })

        select(savedInstanceState?.getInt("tab")
            ?: if (startQuery.isEmpty()) R.id.navHome else R.id.navSearch)
        home.load()
        if (query.isNotEmpty()) results.load()
    }

    override fun onResume() {
        super.onResume()
        applyColumns()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        outState.putString("query", query)
    }

    private fun select(id: Int) {
        tab = id
        hideKeyboard()
        findViewById<View>(R.id.homeFeed).visibility = visible(id == R.id.navHome)
        findViewById<View>(R.id.searchPanel).visibility = visible(id == R.id.navSearch)
        findViewById<View>(R.id.settingsPanel).visibility = visible(id == R.id.navSettings)
        for (item in listOf(R.id.navHome, R.id.navSearch, R.id.navSettings)) {
            val button = findViewById<TextView>(item)
            val color = ContextCompat.getColor(this, if (item == id) R.color.accent else R.color.white)
            button.setTextColor(color)
            TextViewCompat.setCompoundDrawableTintList(button, ColorStateList.valueOf(color))
        }
        showNav(true)
    }

    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE

    private fun onScroll(dy: Int) {
        if (dy > 8) showNav(false) else if (dy < -8) showNav(true)
    }

    private fun showNav(show: Boolean) {
        if (show == navShown) return
        navShown = show
        val distance = nav.height + 48 * resources.displayMetrics.density
        nav.animate().translationY(if (show) 0f else distance).setDuration(200).start()
    }

    private fun changeColumns(step: Int) {
        Settings.setColumns(this, Settings.columns(this) + step)
        applyColumns()
    }

    private fun applyColumns() {
        val count = Settings.columns(this)
        home.setColumns(count)
        results.setColumns(count)
        findViewById<TextView>(R.id.tvColumns).text = count.toString()
    }

    private fun open(video: VideoItem) {
        startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_URL, video.url))
    }

    private fun keyboard() = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager

    private fun hideKeyboard() {
        keyboard().hideSoftInputFromWindow(search.windowToken, 0)
    }

    companion object {
        const val EXTRA_QUERY = "query"
    }
}

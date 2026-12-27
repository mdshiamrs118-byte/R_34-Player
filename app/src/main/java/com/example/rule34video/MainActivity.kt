package com.example.rule34video

import android.view.ViewGroup
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import com.example.rule34video.util.HtmlParser
import androidx.appcompat.app.AlertDialog
import android.widget.HorizontalScrollView
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.rule34video.util.MemberParser
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.Glide
import android.widget.LinearLayout
import android.widget.ImageView
import com.example.rule34video.data.Http
import androidx.core.view.updatePadding
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.VideoItem
import com.example.rule34video.data.VideoRepository

class MainActivity : AppCompatActivity() {

    private val repository = VideoRepository()
    private lateinit var home: Feed
    private lateinit var results: Feed
    private lateinit var search: EditText
    private lateinit var topBar: View
    private lateinit var forYou: Feed
    private var onForYou = false
    private var taste = listOf<String>()
    private var sorts = listOf<Pair<String, String>>()
    private var sort = ""
    private var tab = R.id.navHome
    private var query = ""
    private var barsShown = true
    private lateinit var panel: SearchPanel
    private var panelOpen = false
    private var settingText = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        drawBehindNavigationBar()
        topBar = findViewById(R.id.topBar)
        findViewById<View>(R.id.railAll).setOnClickListener {
            if (tab == R.id.navHome && !onForYou) { showBars(true); home.topOrRefresh() } else switchHome(false)
        }
        findViewById<View>(R.id.railForYou).setOnClickListener { switchHome(true) }
        findViewById<View>(R.id.railAvatar).setOnClickListener { select(R.id.navSettings) }
        search = findViewById(R.id.searchInput)
        findViewById<View>(R.id.topSearch).setOnClickListener { onNav(R.id.navSearch) }

        home = Feed(findViewById(R.id.homeFeed), lifecycleScope,
            { page -> repository.fetchHomeVideos(page) }, ::open, ::onScroll)
        forYou = Feed(findViewById(R.id.forYouFeed), lifecycleScope, ::fetchForYou, ::open, ::onScroll)
        showHomeTabs()
        results = Feed(findViewById(R.id.searchFeed), lifecycleScope,
            { page -> if (query.isEmpty()) emptyList() else repository.search(query, page) }, ::open, ::onScroll)

        // A tapped tag or category arrives as a search
        val startQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        query = savedInstanceState?.getString("query") ?: startQuery
        search.setText(query)
        panel = SearchPanel(findViewById(R.id.suggestions), lifecycleScope, ::runSearch, { taste.toList() }) {
            hideKeyboard()
            startActivity(Intent(this, TagsActivity::class.java))
        }
        if (startQuery.isNotEmpty() && savedInstanceState == null) SearchHistory.add(this, startQuery)

        search.setOnFocusChangeListener { _, focused -> if (focused) openPanel() }
        search.setOnClickListener { openPanel() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (!settingText && search.hasFocus()) openPanel()
            }
        })

        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            runSearch(search.text.toString())
            true
        }

        findViewById<View>(R.id.btnLess).setOnClickListener { changeColumns(-1) }
        findViewById<View>(R.id.btnMore).setOnClickListener { changeColumns(1) }

        val endless = findViewById<SwitchMaterial>(R.id.swEndless)
        endless.isChecked = Settings.endless(this)
        endless.setOnCheckedChangeListener { _, checked ->
            Settings.setEndless(this, checked)
            home.clear()
            home.load()
            results.clear()
            if (query.isNotEmpty()) results.load()
        }

        drawBehindStatusBar(topBar) { topBar.updatePadding(top = it) }

        // The lists scroll underneath the top bar, so pad them by its height
        topBar.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val height = bottom - top
            topBar.post {
                findViewById<View>(R.id.rail).updatePadding(top = height)
                home.setTopInset(height)
                forYou.setTopInset(height)
                results.setTopInset(height)
                panel.setTopInset(height)
                findViewById<View>(R.id.settingsPanel).updatePadding(top = height)
            }
        }

        findViewById<View>(R.id.searchBack).setOnClickListener { select(R.id.navHome) }
        findViewById<View>(R.id.searchClear).setOnClickListener { search.setText(""); search.requestFocus(); openPanel() }
        findViewById<View>(R.id.searchGo).setOnClickListener { runSearch(search.text.toString()) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (tab == R.id.navSearch && panelOpen && query.isNotEmpty()) closePanel()
                else if (startQuery.isEmpty() && tab != R.id.navHome) select(R.id.navHome)
                else finish()
            }
        })

        select(savedInstanceState?.getInt("tab")
            ?: if (startQuery.isEmpty()) R.id.navHome else R.id.navSearch)
        loadProfileCard()
        home.load()
        if (query.isNotEmpty()) results.load()
    }

    // A bottom button tapped on a video page
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val wanted = intent.getIntExtra(EXTRA_TAB, 0)
        if (wanted != 0) select(wanted)
    }

    private fun onNav(id: Int) {
        if (id != tab) {
            select(id)
        } else if (id == R.id.navHome) {
            showBars(true)
            home.topOrRefresh()
        } else if (id == R.id.navSearch) {
            showBars(true)
            results.toTop()
            search.requestFocus()
            keyboard().showSoftInput(search, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        applyColumns()
        showAccount()
    }

    private fun showAccount() {
        val rows = findViewById<LinearLayout>(R.id.accountRows)
        loadProfileCard()
        if (rows.childCount > 0) return
        group(rows, "Library", "♥  Favourites" to "my/favourites/videos/",
            "◷  Watch later" to "my/favourites/videos-watch-later/", "↺  History" to "my/history/",
            "☰  Playlists" to "my/playlists/", "▶  Uploads" to "my/videos/", "▮  Stats" to "my/stats/")
        group(rows, "Social", "◉  Subscriptions" to "my/subscriptions/", "✉  Messages" to "my/messages/")
        group(rows, "Settings", "✎  Profile" to "my/settings/profile/",
            "⚿  Account and password" to "page:account", "⊘  Content filters" to "page:filters",
            "♪  Notifications" to "page:notifications", "★  For you" to "page:foryou",
            "◐  Privacy" to "page:privacy")
        group(rows, "Session", "→  Log in" to "login/", "⏻  Log out" to "logout/")
    }

    private fun group(parent: LinearLayout, title: String, vararg items: Pair<String, String>) {
        val card = layoutInflater.inflate(R.layout.account_group, parent, false) as LinearLayout
        (card.getChildAt(0) as TextView).text = title
        for ((label, path) in items) {
            val row = layoutInflater.inflate(R.layout.account_row, card, false)
            row.findViewById<TextView>(R.id.tvLabel).text = label
            row.setOnClickListener {
                val name = label.substringAfter("  ")
                if (path == "my/settings/profile/") startActivity(Intent(this, ProfileActivity::class.java))
                else if (path.startsWith("page:")) startActivity(
                    Intent(this, SiteSettingsActivity::class.java)
                        .putExtra(SiteSettingsActivity.EXTRA_PAGE, path.removePrefix("page:"))
                )
                else if (path == "my/playlists/") startActivity(Intent(this, PlaylistsActivity::class.java))
                else if (path == "my/messages/") startActivity(Intent(this, MessagesActivity::class.java))
                else if (path == "my/stats/") startActivity(Intent(this, StatsActivity::class.java))
                else if (path == "login/") startActivity(Intent(this, AuthActivity::class.java))
                else if (path == "my/videos/") startActivity(Intent(this, UploadsActivity::class.java))
                else if (path in AccountActivity.LISTS) AccountActivity.open(this, name, path)
                else WebActivity.open(this, Http.SITE + path)
            }
            card.addView(row)
        }
        parent.addView(card)
    }

    /** Who is logged in, found through the "Public profile" link on the account page. */
    private fun loadProfileCard() {
        val name = findViewById<TextView>(R.id.tvMe)
        val detail = findViewById<TextView>(R.id.tvMeDetail)
        lifecycleScope.launch {
            try {
                val mine = repository.html("${Http.SITE}my/")
                val id = if ("/logout/" in mine) Regex("""/members/(\d+)/""").find(mine)?.groupValues?.get(1) else null
                if (id == null) {
                    name.text = "Not logged in"
                    detail.text = "Tap to log in"
                    findViewById<ImageView>(R.id.ivMe).setImageResource(R.drawable.logo)
                    findViewById<View>(R.id.meCard).setOnClickListener {
                        startActivity(Intent(this@MainActivity, AuthActivity::class.java))
                    }
                    return@launch
                }
                val url = "${Http.SITE}members/$id/"
                val html = repository.html(url)
                val me = MemberParser.profile(html, id.toLong())
                name.text = me.name
                findViewById<TextView>(R.id.railAvatar).text = me.name.take(2).uppercase()
                detail.text = MemberParser.counts(html).filterKeys { it.isNotEmpty() && it != "Overview" }
                    .entries.joinToString("   •   ") { "${it.value.ifEmpty { "0" }} ${it.key}" }
                val avatar = GlideUrl(me.avatar, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
                Glide.with(this@MainActivity).load(avatar).circleCrop().error(R.drawable.logo)
                    .into(findViewById<ImageView>(R.id.ivMe))
                findViewById<View>(R.id.meCard).setOnClickListener {
                    MemberActivity.open(this@MainActivity, url)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                name.text = "Could not load your profile"
                detail.text = e.message
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        outState.putString("query", query)
    }

    private fun select(id: Int) {
        tab = id
        hideKeyboard()
        findViewById<View>(R.id.homeFeed).visibility = visible(id == R.id.navHome && !onForYou)
        findViewById<View>(R.id.forYouFeed).visibility = visible(id == R.id.navHome && onForYou)
        findViewById<View>(R.id.homeTabs).visibility = visible(id == R.id.navHome)
        findViewById<View>(R.id.searchFeed).visibility = visible(id == R.id.navSearch)
        findViewById<View>(R.id.searchRow).visibility = visible(id == R.id.navSearch)
        findViewById<View>(R.id.titleRow).visibility = visible(id != R.id.navSearch)
        findViewById<View>(R.id.railWrap).visibility = visible(id != R.id.navSearch)
        findViewById<View>(R.id.settingsPanel).visibility = visible(id == R.id.navSettings)
        findViewById<View>(R.id.railAll).isSelected = id == R.id.navHome && !onForYou
        findViewById<View>(R.id.railForYou).isSelected = id == R.id.navHome && onForYou
        updatePanel()
        showBars(true)
    }

    private fun showHomeTabs() {
        val box = findViewById<LinearLayout>(R.id.homeTabs)
        box.removeAllViews()
        if (!onForYou || sorts.isEmpty()) return
        val scroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this)
        scroller.addView(row)
        box.addView(scroller)
        row.pill("⇅ " + (sorts.firstOrNull { it.second == sort }?.first ?: "Sort")) {
            AlertDialog.Builder(this).setItems(sorts.map { it.first }.toTypedArray()) { _, which ->
                sort = sorts[which].second
                showHomeTabs()
                forYou.clear()
                forYou.load()
            }.show()
        }
        // The "Your taste" tags; tapping one searches for it
        taste.forEach { name -> row.pill(name) { select(R.id.navSearch); runSearch(name) } }
    }

    private fun switchHome(wanted: Boolean) {
        onForYou = wanted
        showHomeTabs()
        select(R.id.navHome)
        if (wanted && sorts.isEmpty()) forYou.load()
    }

    private suspend fun fetchForYou(page: Int): List<VideoItem> {
        val url = "${Http.SITE}for-you/" + (if (page > 1) "$page/" else "") +
            (if (sort.isEmpty()) "" else "?sort_by=$sort")
        val html = repository.html(url)
        val doc = org.jsoup.Jsoup.parse(html, Http.SITE)
        if (page == 1) {
            taste = doc.select(".rec-pill[data-fy-name]").eachAttr("data-fy-name")
            sorts = doc.select(".fs-sortlinks a").map { it.text() to it.attr("data-sort") }
            showHomeTabs()
        }
        // Without this check a logged out page would show unrelated videos
        if (doc.selectFirst("#foryou") == null) return emptyList()
        return HtmlParser.parseVideoList(html)
    }

    private fun runSearch(text: String) {
        val wanted = text.trim()
        if (wanted.isEmpty()) return
        query = wanted
        settingText = true
        search.setText(wanted)
        search.setSelection(search.text.length)
        settingText = false
        SearchHistory.add(this, wanted)
        closePanel()
        results.clear()
        results.load()
    }

    private fun openPanel() {
        panelOpen = true
        showBars(true)
        updatePanel()
    }

    private fun closePanel() {
        panelOpen = false
        hideKeyboard()
        search.clearFocus()
        updatePanel()
    }

    /** With nothing searched yet, the history is what the Search tab shows. */
    private fun updatePanel() {
        if (tab == R.id.navSearch && (panelOpen || query.isEmpty())) {
            panel.show(search.text.toString().trim())
        } else {
            panel.hide()
        }
    }

    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE

    private fun onScroll(dy: Int) {
        if (dy > 8) showBars(false) else if (dy < -8) showBars(true)
    }

    private var railAnimator: ValueAnimator? = null

    private fun showBars(show: Boolean) {
        if (show == barsShown) return
        barsShown = show
        val rail = findViewById<View>(R.id.railWrap)
        val params = rail.layoutParams as ViewGroup.MarginLayoutParams
        railAnimator?.cancel()
        railAnimator = ValueAnimator.ofInt(params.marginStart, if (show) 0 else -rail.width).apply {
            duration = 200
            addUpdateListener { params.marginStart = it.animatedValue as Int; rail.layoutParams = params }
            start()
        }
        topBar.animate().translationY(if (show) 0f else -topBar.height.toFloat()).setDuration(200).start()
    }

    private fun changeColumns(step: Int) {
        Settings.setColumns(this, Settings.columns(this) + step)
        applyColumns()
    }

    private fun applyColumns() {
        val count = Settings.columns(this)
        home.setColumns(count)
        forYou.setColumns(count)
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
        const val EXTRA_TAB = "tab"
    }
}

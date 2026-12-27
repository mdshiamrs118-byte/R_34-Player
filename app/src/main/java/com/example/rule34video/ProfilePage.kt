package com.example.rule34video

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.util.MemberParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The profile screen, its 3x3 menu and the settings list behind it. */
class ProfilePage(private val activity: MainActivity, private val back: () -> Unit) {
    private val box: LinearLayout = activity.findViewById(R.id.profileBox)
    private val settings: LinearLayout = activity.findViewById(R.id.settingsBox)
    private var name = "Profile"
    private var sub = "Loading..."
    private var publicUrl = ""
    private var loggedIn = false
    private var counts = listOf<Pair<String, String>>()
    private var job: Job? = null
    var inSettings = false
        private set

    init {
        val title = settings.label("← Settings", 18f, Color.BLACK, true)
        settings.removeView(title)
        settings.addView(title, 0)
        title.setOnClickListener { showSettings(false) }
        rows(settings, listOf("Profile", "Account and password", "Content filters",
            "Notifications", "For you", "Privacy"))
    }

    fun showSettings(show: Boolean) {
        inSettings = show
        settings.visibility = if (show) View.VISIBLE else View.GONE
        box.visibility = if (show) View.GONE else View.VISIBLE
    }

    fun load() {
        render()
        job?.cancel()
        job = activity.lifecycleScope.launch {
            try {
                val repository = VideoRepository()
                val mine = repository.html("${Http.SITE}my/")
                val id = if ("/logout/" in mine) Regex("""/members/(\d+)/""").find(mine)?.groupValues?.get(1) else null
                loggedIn = id != null
                if (id == null) {
                    name = "Not logged in"; sub = "Tap to log in"; publicUrl = ""; counts = emptyList()
                } else {
                    publicUrl = "${Http.SITE}members/$id/"
                    val html = repository.html(publicUrl)
                    name = MemberParser.profile(html, id.toLong()).name
                    sub = "View public profile"
                    counts = MemberParser.counts(html).filterKeys { it.isNotEmpty() && it != "Overview" }
                        .map { it.key to it.value.ifEmpty { "0" } }
                    activity.findViewById<TextView>(R.id.railAvatar).text = name.take(2).uppercase()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                name = "Could not load"; sub = e.message.orEmpty()
            }
            render()
        }
    }

    private fun shape(colors: IntArray, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        cornerRadius = activity.dp(radius).toFloat()
        setStroke(activity.dp(3), Color.BLACK)
    }

    private fun render() {
        box.removeAllViews()
        val banner = box.box(row = true, top = 0)
        banner.background = shape(intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#5CE1E6")), 12)
        val pad = activity.dp(10)
        banner.setPadding(pad, pad, pad, pad)
        banner.pill("←", CARD) { back() }
        val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        banner.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = activity.dp(8) })
        info.label(name, 16f, Color.BLACK, true)
        info.label(sub, 11f, Color.BLACK, true)
        info.setOnClickListener {
            if (publicUrl.isNotEmpty()) MemberActivity.open(activity, publicUrl) else go("Log in")
        }
        val grid = View(activity)
        banner.addView(grid, LinearLayout.LayoutParams(activity.dp(18), activity.dp(18)).apply { marginEnd = activity.dp(6) })
        grid.setBackgroundResource(R.drawable.ic_grid)
        grid.contentDescription = "Menu"
        grid.setOnClickListener { menu() }

        counts.chunked(2).forEach { pair ->
            val row = box.box(row = true, top = 10)
            pair.forEach { (key, value) ->
                val stat = row.pill("$value\n$key", CARD, 1f) {
                    val target = listOf("Uploads" to "video", "Favourites" to "fav", "Playlists" to "playlist",
                        "Subscriptions" to "subscri").firstOrNull { key.contains(it.second, true) }
                    if (target != null) go(target.first)
                }
                stat.textSize = 13f
            }
        }
    }

    private fun menu() {
        val dialog = Dialog(activity)
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(intArrayOf(Color.WHITE, Color.WHITE), 14)
            val pad = activity.dp(8)
            setPadding(pad, pad, pad, pad)
        }
        list.label(name, 14f, Color.BLACK, true)
        val items = listOf("Profile", "Uploads", "Favourites", "Watch later", "History", "Playlists",
            "Subscriptions", "Messages", "Stats", "Settings")
        rows(list, items) { dialog.dismiss() }
        val foot = list.box(row = true, top = 6)
        val session = if (loggedIn) "Log out" else "Log in"
        foot.pill(session, CARD) { dialog.dismiss(); go(session) }
        foot.pill("UPLOAD VIDEO", ON, 1f) { dialog.dismiss(); go("Upload video") }
        dialog.setContentView(android.widget.ScrollView(activity).apply { addView(list) })
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.TOP or Gravity.END)
        }
        dialog.show()
        dialog.window?.setLayout(activity.dp(260), -2)
    }

    private fun rows(parent: LinearLayout, items: List<String>, before: () -> Unit = {}) {
        items.forEach { item ->
            val count = counts.firstOrNull { it.first.equals(item, true) }?.second
            val row = parent.label(if (count == null) item else "$item  ($count)", 13f, Color.BLACK, true)
            row.setPadding(activity.dp(8), activity.dp(9), activity.dp(8), activity.dp(9))
            row.setOnClickListener {
                before()
                // "Profile" means this screen in the menu, and editing the profile inside settings
                if (parent === settings) go(if (item == "Profile") "Edit profile" else item)
                else if (item == "Profile") showSettings(false)
                else if (item == "Settings") showSettings(true)
                else go(item)
            }
        }
    }

    private fun go(item: String) {
        fun start(target: Class<*>) = activity.startActivity(Intent(activity, target))
        fun page(key: String) = activity.startActivity(
            Intent(activity, SiteSettingsActivity::class.java).putExtra(SiteSettingsActivity.EXTRA_PAGE, key))
        fun site(path: String) =
            if (path in AccountActivity.LISTS) AccountActivity.open(activity, item, path)
            else WebActivity.open(activity, Http.SITE + path)
        when (item) {
            "Uploads" -> start(UploadsActivity::class.java)
            "Upload video" -> start(UploadActivity::class.java)
            "Playlists" -> start(PlaylistsActivity::class.java)
            "Messages" -> start(MessagesActivity::class.java)
            "Stats" -> start(StatsActivity::class.java)
            "Log in" -> start(AuthActivity::class.java)
            "Edit profile" -> start(ProfileActivity::class.java)
            "Account and password" -> page("account")
            "Content filters" -> page("filters")
            "Notifications" -> page("notifications")
            "For you" -> page("foryou")
            "Privacy" -> page("privacy")
            "Favourites" -> site("my/favourites/videos/")
            "Watch later" -> site("my/favourites/videos-watch-later/")
            "History" -> site("my/history/")
            "Subscriptions" -> site("my/subscriptions/")
            "Log out" -> site("logout/")
        }
    }
}

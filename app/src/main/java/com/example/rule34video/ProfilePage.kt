package com.example.rule34video

import android.app.Dialog
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.Glide
import android.widget.ImageView
import android.widget.FrameLayout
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
    private var avatar = ""
    private var cover = ""
    private var subscribers = ""
    private var counts = listOf<Pair<String, String>>()
    private var job: Job? = null
    var inSettings = false
        private set

    init {
        val title = settings.backRow("Settings") { showSettings(false) }
        settings.removeView(title)
        settings.addView(title, 0)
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
                    avatar = ""; cover = ""; subscribers = ""
                } else {
                    publicUrl = "${Http.SITE}members/$id/"
                    val html = repository.html(publicUrl)
                    val member = MemberParser.profile(html, id.toLong())
                    name = member.name
                    avatar = member.avatar; cover = member.cover; subscribers = member.stats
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

    private fun source(url: String) = GlideUrl(url, LazyHeaders.Builder()
        .addHeader("Referer", Http.SITE).addHeader("User-Agent", Http.USER_AGENT).build())

    private fun render() {
        box.removeAllViews()
        box.setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(16))
        // Cover picture behind, with the gradient showing if it can't load
        val frame = FrameLayout(activity)
        frame.background = shape(intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#5CE1E6")), 12)
        frame.clipToOutline = true
        box.addView(frame, LinearLayout.LayoutParams(-1, activity.dp(108)))
        val picture = ImageView(activity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        frame.addView(picture, FrameLayout.LayoutParams(-1, -1))
        if (cover.isNotEmpty()) Glide.with(activity).load(source(cover)).into(picture)
        frame.foreground = shape(intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT), 12)
        val banner = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        frame.addView(banner, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
        val pad = activity.dp(10)
        banner.setPadding(pad, pad, pad, pad)
        val arrow = View(activity)
        arrow.setBackgroundResource(R.drawable.back_box)
        arrow.contentDescription = "Back"
        arrow.setOnClickListener { back() }
        arrow.sink()
        banner.addView(arrow, LinearLayout.LayoutParams(activity.dp(32), activity.dp(32)))
        val face = ImageView(activity)
        banner.addView(face, LinearLayout.LayoutParams(activity.dp(68), activity.dp(68)).apply { marginStart = activity.dp(8) })
        // Black ring around the picture
        face.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
        face.setPadding(activity.dp(3), activity.dp(3), activity.dp(3), activity.dp(3))
        Glide.with(activity).load(if (avatar.isEmpty()) null else source(avatar))
            .placeholder(R.drawable.logo).error(R.drawable.logo).circleCrop().into(face)
        val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        banner.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = activity.dp(8) })
        info.background = activity.neo(Color.WHITE)
        info.setPadding(activity.dp(8), activity.dp(3), activity.dp(10), activity.dp(5))
        info.label(name, 16f, Color.BLACK, true)
        info.label(sub, 11f, Color.BLACK, true)
        info.setOnClickListener {
            if (publicUrl.isNotEmpty()) MemberActivity.open(activity, publicUrl) else go("Log in")
        }
        val grid = View(activity)
        banner.addView(grid, LinearLayout.LayoutParams(activity.dp(32), activity.dp(32)).apply { marginEnd = activity.dp(6) })
        grid.setBackgroundResource(R.drawable.grid_button)
        grid.contentDescription = "Menu"
        grid.setOnClickListener { menu() }
        grid.sink()

        if (loggedIn) {
            val number = Regex("""[\d.,]+[KkMm]?""").find(subscribers)?.value ?: "0"
            (counts + ("Subscribers" to number)).chunked(2).forEach { pair ->
                val row = box.box(row = true, top = 8)
                pair.forEachIndexed { column, (key, value) ->
                    val stat = TextView(activity).apply {
                        text = "$value\n$key"; textSize = 14f; gravity = Gravity.CENTER
                        setTextColor(Color.BLACK); typeface = android.graphics.Typeface.DEFAULT_BOLD
                        background = activity.neo(Color.WHITE, 10)
                        setPadding(activity.dp(8), activity.dp(10), activity.dp(11), activity.dp(13))
                    }
                    row.addView(stat, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        if (column == 0) marginEnd = activity.dp(8)
                    })
                }
            }
        }
    }

    fun menu() {
        val dialog = Dialog(activity)
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(intArrayOf(Color.WHITE, Color.WHITE), 14)
            val pad = activity.dp(8)
            setPadding(pad, pad, pad, pad)
        }
        list.label(name, 14f, Color.BLACK, true)
        val items = listOf("Profile", "Uploads", "Favourites", "Playlists",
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
            row.background = activity.neo(Color.WHITE)
            row.setPadding(activity.dp(10), activity.dp(8), activity.dp(13), activity.dp(11))
            (row.layoutParams as LinearLayout.LayoutParams).apply { width = -1; topMargin = activity.dp(5) }
            row.sink()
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
            "Uploads" -> activity.startActivity(Intent(activity, UploadsActivity::class.java)
                .putExtra("name", name).putExtra("avatar", avatar).putExtra("cover", cover))
            "Upload video" -> start(UploadActivity::class.java)
            "Playlists" -> activity.startActivity(Intent(activity, PlaylistsActivity::class.java)
                .putExtra("name", name).putExtra("avatar", avatar).putExtra("cover", cover))
            "Messages" -> start(MessagesActivity::class.java)
            "Stats" -> start(StatsActivity::class.java)
            "Log in" -> start(AuthActivity::class.java)
            "Edit profile" -> start(ProfileActivity::class.java)
            "Account and password" -> page("account")
            "Content filters" -> page("filters")
            "Notifications" -> page("notifications")
            "For you" -> page("foryou")
            "Privacy" -> page("privacy")
            "Favourites" -> activity.startActivity(Intent(activity, FavouritesActivity::class.java)
                .putExtra("name", name).putExtra("avatar", avatar).putExtra("cover", cover))
            "Watch later" -> site("my/favourites/videos-watch-later/")
            "History" -> site("my/history/")
            "Subscriptions" -> site("my/subscriptions/")
            "Log out" -> site("logout/")
        }
    }
}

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
    private val header = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    var inSettings = false
        private set

    init {
        rows(settings, listOf("Profile", "Account and password", "Content filters",
            "Notifications", "For you", "Privacy", "Stats"))
        // Everything moves into a padded body so the banner can span the screen
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(16))
        }
        while (settings.childCount > 0) {
            val child = settings.getChildAt(0)
            settings.removeViewAt(0)
            body.addView(child)
        }
        settings.setPadding(0, 0, 0, 0)
        settings.addView(header)
        settings.addView(body)
    }

    fun showSettings(show: Boolean) {
        inSettings = show
        if (show) neoStyle(settings)
        header.removeAllViews()
        if (show) activity.pageBanner(header) { showSettings(false) }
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
                    // A different account never keeps the last one's pictures
                    if (publicUrl != "${Http.SITE}members/$id/") {
                        avatar = ""; cover = ""; MenuData.members = null
                        MenuData.stamp = System.currentTimeMillis()
                    }
                    publicUrl = "${Http.SITE}members/$id/"
                    val html = repository.html(publicUrl)
                    val member = MemberParser.profile(html, id.toLong())
                    name = member.name
                    avatar = fresh(member.avatar); cover = fresh(member.cover); subscribers = member.stats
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
            try {
                MenuData.members = if (loggedIn) fetchMembers().size else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The menu just shows no number
            }
        }
    }

    private fun shape(colors: IntArray, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        cornerRadius = activity.dp(radius).toFloat()
        setStroke(activity.dp(3), Color.BLACK)
    }

    private fun source(url: String) = GlideUrl(url, LazyHeaders.Builder()
        .addHeader("Referer", Http.SITE).addHeader("User-Agent", Http.USER_AGENT).build())

    private fun fresh(url: String) =
        if (url.isEmpty()) "" else url + (if ('?' in url) "&" else "?") + "v=" + MenuData.stamp

    private fun render() {
        box.removeAllViews()
        MenuData.name = name; MenuData.avatar = avatar; MenuData.cover = cover
        MenuData.sub = sub; MenuData.publicUrl = publicUrl
        MenuData.loggedIn = loggedIn; MenuData.counts = counts
        box.setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(16))
        activity.pageBanner(box, inset = false) { back() }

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

    private fun rows(parent: LinearLayout, items: List<String>) {
        items.forEach { item ->
            // .settings-btn from the HTML: icon and name on the left, arrow on the right
            val icons = mapOf("Profile" to "👤", "Account and password" to "🔑", "Content filters" to "🎛", "Notifications" to "🔔", "For you" to "✨", "Privacy" to "🛡", "Stats" to "📊")
            val row = parent.box(row = true, top = 10)
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            row.background = activity.hardShadow(Color.WHITE, 12f, 3f, 4f)
            row.setPadding(activity.dp(17), activity.dp(16), activity.dp(21), activity.dp(20))
            val name = row.label("${icons[item].orEmpty()}   ${item.uppercase()}", 13f, Color.BLACK, true)
            name.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            row.label("→", 14f, Color.BLACK, true)
            row.sink()
            // "Profile" inside settings means editing the profile
            row.setOnClickListener { openSection(activity, if (item == "Profile") "Edit profile" else item) }
        }
    }
}

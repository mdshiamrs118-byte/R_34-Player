package com.example.rule34video

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.GranularRoundedCorners
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Http

/** What the profile page last loaded, so the menu can open from any screen. */
object MenuData {
    var name = "Profile"
    var sub = "View public profile"
    var publicUrl = ""
    var avatar = ""
    var cover = ""
    var loggedIn = false
    var counts = listOf<Pair<String, String>>()
    var members: Int? = null
    /** Added to picture addresses; a new value makes them download again. */
    var stamp = System.currentTimeMillis()
}

private fun source(url: String) = GlideUrl(url, LazyHeaders.Builder()
    .addHeader("Referer", Http.SITE).addHeader("User-Agent", Http.USER_AGENT).build())

/** The HTML's quick profile popup, hanging under the 3x3 button. */
fun showProfileMenu(activity: Activity, anchor: View) {
    val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
    val unit = activity.resources.displayMetrics.density
    fun px(v: Float) = (v * unit).toInt()
    fun text(value: String, size: Float) = TextView(activity).apply {
        text = value
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size)
        setTextColor(Color.BLACK)
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
        includeFontPadding = false
    }
    fun box(color: Int, radius: Float, border: Float) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius * unit; setStroke(px(border), Color.BLACK)
    }
    fun line(parent: LinearLayout, height: Float) =
        parent.addView(View(activity).apply { setBackgroundColor(Color.BLACK) }, -1, px(height))
    fun press(label: String) { dialog.dismiss(); openSection(activity, label) }

    val card = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = activity.hardShadow(Color.WHITE, 14f, 3f, 6f)
        setPadding(px(3f), px(3f), px(9f), px(9f))
        isClickable = true
    }

    val banner = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(10f), px(10f), px(10f), px(10f))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#FF9F43"))).apply {
            val r = 11f * unit
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
    }
    // Your cover picture behind the header; the gradient stays if it can't load
    val header = FrameLayout(activity)
    card.addView(header, -1, px(54f))
    if (MenuData.cover.isNotEmpty()) ImageView(activity).let {
        header.addView(it, -1, -1)
        val r = 11f * unit
        Glide.with(activity).load(source(MenuData.cover))
            .transform(CenterCrop(), GranularRoundedCorners(r, r, 0f, 0f)).into(it)
        banner.background = null
        header.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#FF9F43"))).apply {
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
    }
    header.addView(banner, -1, -1)
    val face = ImageView(activity).apply {
        background = box(Color.parseColor("#FFE966"), 17f, 2.5f)
        setPadding(px(2.5f), px(2.5f), px(2.5f), px(2.5f))
    }
    banner.addView(face, px(34f), px(34f))
    Glide.with(activity).load(if (MenuData.avatar.isEmpty()) null else source(MenuData.avatar))
        .placeholder(R.drawable.logo).error(R.drawable.logo).circleCrop().into(face)
    banner.addView(text(MenuData.name, 13f).apply {
        setPadding(px(8f), 0, 0, 0)
        setShadowLayer(px(4f).toFloat(), 0f, 0f, Color.WHITE)
    },
        LinearLayout.LayoutParams(0, -2, 1f))
    val close = text("×", 15f).apply {
        gravity = Gravity.CENTER
        background = box(Color.WHITE, 6f, 2f)
        setOnClickListener { dialog.dismiss() }
    }
    banner.addView(close, px(24f), px(24f))
    line(card, 3f)

    val list = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(6f), px(6f), px(6f), px(3f))
    }
    card.addView(list, -1, -2)
    val keys = mapOf("Uploads" to "video", "Favourites" to "fav", "Playlists" to "playlist",
        "Subscriptions" to "subscri", "Messages" to "message")
    for (item in listOf("Profile", "Uploads", "Favourites", "Playlists", "Subscriptions", "Messages", "Settings")) {
        val row = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(10f), 0, px(10f), 0)
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), box(Color.parseColor("#FFE966"), 7f, 2f))
                addState(intArrayOf(), GradientDrawable())
            }
            setOnClickListener { press(item) }
        }
        list.addView(row, LinearLayout.LayoutParams(-1, px(29f)).apply { bottomMargin = px(3f) })
        row.addView(text(item, 11f), LinearLayout.LayoutParams(0, -2, 1f))
        val key = keys[item] ?: continue
        // Subscriptions shows how many members you follow
        val count = (if (item == "Subscriptions") MenuData.members?.toString()
            else MenuData.counts.firstOrNull { it.first.contains(key, true) }?.second) ?: continue
        row.addView(text(count, 10f).apply {
            background = box(Color.parseColor("#00F0B5"), 5f, 1.5f)
            setPadding(px(6f), px(1f), px(6f), px(2f))
        })
    }

    line(card, 2.5f)
    val footer = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(8f), px(7f), px(8f), px(7f))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#FFE966"))
            val r = 11f * unit
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
    }
    card.addView(footer, -1, -2)
    val session = if (MenuData.loggedIn) "Log out" else "Log in"
    footer.addView(text(session, 10f).apply {
        gravity = Gravity.CENTER
        background = box(Color.WHITE, 6f, 2f)
        setPadding(px(9f), 0, px(9f), 0)
        setOnClickListener { press(session) }
    }, -2, px(25f))
    footer.addView(text("UPLOAD VIDEO", 10f).apply {
        gravity = Gravity.CENTER
        background = activity.hardShadow(Color.parseColor("#00F0B5"), 6f, 2f, 2f)
        setPadding(0, 0, px(2f), px(2f))
        sink()
        setOnClickListener { press("Upload video") }
    }, LinearLayout.LayoutParams(0, px(27f), 1f).apply { marginStart = px(6f) })

    // Dimmed backdrop; a tap outside the card closes the menu
    val frame = FrameLayout(activity).apply {
        setBackgroundColor(0x5C000000)
        setOnClickListener { dialog.dismiss() }
    }
    card.alpha = 0f
    frame.addView(card, FrameLayout.LayoutParams(px(262f), -2, Gravity.TOP or Gravity.END))
    dialog.setContentView(frame)
    dialog.show()
    frame.post {
        val button = IntArray(2).also { anchor.getLocationOnScreen(it) }
        val screen = IntArray(2).also { frame.getLocationOnScreen(it) }
        card.layoutParams = (card.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = button[1] + anchor.height - screen[1] + px(4f)
            marginEnd = maxOf(0, screen[0] + frame.width - button[0] - anchor.width - px(4f))
        }
        card.pivotX = px(256f).toFloat()
        card.pivotY = 0f
        card.scaleX = 0.95f
        card.scaleY = 0.95f
        card.translationY = -px(8f).toFloat()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(180).start()
    }
}

fun openSection(activity: Activity, item: String) {
    fun start(target: Class<*>) = activity.startActivity(Intent(activity, target))
    fun header(target: Class<*>) = activity.startActivity(Intent(activity, target)
        .putExtra("name", MenuData.name).putExtra("avatar", MenuData.avatar).putExtra("cover", MenuData.cover))
    fun account(settings: Boolean) = activity.startActivity(Intent(activity, MainActivity::class.java)
        .putExtra("account", true).putExtra("settings", settings)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    fun page(key: String) = activity.startActivity(
        Intent(activity, SiteSettingsActivity::class.java).putExtra(SiteSettingsActivity.EXTRA_PAGE, key))
    fun site(path: String) =
        if (path in AccountActivity.LISTS) AccountActivity.open(activity, item, path)
        else WebActivity.open(activity, Http.SITE + path)
    when (item) {
        "Profile" -> account(false)
        "Settings" -> account(true)
        "Uploads" -> header(UploadsActivity::class.java)
        "Favourites" -> header(FavouritesActivity::class.java)
        "Playlists" -> header(PlaylistsActivity::class.java)
        "Upload video" -> start(UploadActivity::class.java)
        "Messages" -> start(MessagesActivity::class.java)
        "Stats" -> start(StatsActivity::class.java)
        "Log in" -> start(AuthActivity::class.java)
        "Edit profile" -> start(ProfileActivity::class.java)
        "Account and password" -> page("account")
        "Content filters" -> page("filters")
        "Notifications" -> page("notifications")
        "For you" -> page("foryou")
        "Privacy" -> page("privacy")
        "Subscriptions" -> header(SubscriptionsActivity::class.java)
        "Log out" -> site("logout/")
    }
}

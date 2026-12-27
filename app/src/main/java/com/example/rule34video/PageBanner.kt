package com.example.rule34video

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Http

/** The profile page's banner, shared by every page so they can't drift apart. */
fun Activity.pageBanner(column: LinearLayout, inset: Boolean = true, back: () -> Unit) {
    fun source(url: String) = GlideUrl(url, LazyHeaders.Builder()
        .addHeader("Referer", Http.SITE).addHeader("User-Agent", Http.USER_AGENT).build())
    fun outline(colors: IntArray) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        cornerRadius = dp(12).toFloat()
        setStroke(dp(3), Color.BLACK)
    }
    val frame = FrameLayout(this)
    frame.background = outline(intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#5CE1E6")))
    frame.clipToOutline = true
    column.addView(frame, LinearLayout.LayoutParams(-1, dp(108)).apply {
        if (inset) { leftMargin = dp(10); rightMargin = dp(10); topMargin = dp(4) }
    })
    val picture = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    frame.addView(picture, FrameLayout.LayoutParams(-1, -1))
    if (MenuData.cover.isNotEmpty()) Glide.with(this).load(source(MenuData.cover)).into(picture)
    frame.foreground = outline(intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT))
    val row = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(10), dp(10))
    }
    frame.addView(row, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
    row.backButton(back)
    val face = ImageView(this)
    face.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
    face.setPadding(dp(3), dp(3), dp(3), dp(3))
    row.addView(face, LinearLayout.LayoutParams(dp(68), dp(68)).apply { marginStart = dp(8) })
    Glide.with(this).load(if (MenuData.avatar.isEmpty()) null else source(MenuData.avatar))
        .placeholder(R.drawable.logo).error(R.drawable.logo).circleCrop().into(face)
    val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    row.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
    // A soft white tint behind the letters keeps them readable over any picture
    for ((value, size) in listOf(MenuData.name to 16f, MenuData.sub to 11f))
        info.label(value, size, Color.BLACK, true).setShadowLayer(6f, 0f, 0f, Color.WHITE)
    info.setOnClickListener {
        if (MenuData.publicUrl.isNotEmpty()) MemberActivity.open(this, MenuData.publicUrl)
        else openSection(this, "Log in")
    }
    val grid = View(this).apply { setBackgroundResource(R.drawable.grid_button); contentDescription = "Menu"; sink() }
    grid.setOnClickListener { showProfileMenu(this, grid) }
    row.addView(grid, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(6) })
}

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

/** Back, your picture and name over your banner, and the 3x3 button. */
fun Activity.pageBanner(column: LinearLayout, subtitle: String, back: () -> Unit) {
    fun source(url: String) = GlideUrl(url, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
    val frame = FrameLayout(this)
    frame.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#5CE1E6")))
    column.addView(frame, LinearLayout.LayoutParams(-1, dp(78)))
    if (MenuData.cover.isNotEmpty()) ImageView(this).let {
        it.scaleType = ImageView.ScaleType.CENTER_CROP
        frame.addView(it, -1, -1)
        Glide.with(this).load(source(MenuData.cover)).into(it)
    }
    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0) }
    frame.addView(row, -1, -1)
    row.backButton(back)
    val face = ImageView(this)
    face.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
    face.setPadding(dp(3), dp(3), dp(3), dp(3))
    row.addView(face, LinearLayout.LayoutParams(dp(55), dp(55)).apply { marginStart = dp(12) })
    Glide.with(this).load(if (MenuData.avatar.isEmpty()) null else source(MenuData.avatar))
        .placeholder(R.drawable.logo).error(R.drawable.logo).circleCrop().into(face)
    val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    row.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
    for ((value, size) in listOf(MenuData.name to 16f, subtitle to 11f))
        info.label(value, size, bold = true).setShadowLayer(6f, 0f, 0f, Color.WHITE)
    val grid = View(this).apply { setBackgroundResource(R.drawable.grid_button); contentDescription = "Menu"; sink() }
    grid.setOnClickListener { showProfileMenu(this, grid) }
    row.addView(grid, LinearLayout.LayoutParams(dp(32), dp(32)))
    column.addView(View(this).apply { setBackgroundColor(Color.BLACK) }, -1, dp(3))
}

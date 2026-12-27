package com.example.rule34video

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.max
import kotlin.math.min

/**
 * Sizes every screen like the HTML design: a 390 x 820 layout stretched to fill the phone,
 * so 1dp here is 1px there whatever the phone's display or font size is set to.
 */
open class ScaledActivity : AppCompatActivity() {
    override fun attachBaseContext(base: Context) {
        val metrics = base.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val scale = min(min(width, height) / 390f, max(width, height) / 820f)
        val config = Configuration(base.resources.configuration)
        config.densityDpi = (scale * 160).toInt()
        config.fontScale = 1f
        config.screenWidthDp = (width / scale).toInt()
        config.screenHeightDp = (height / scale).toInt()
        config.smallestScreenWidthDp = (min(width, height) / scale).toInt()
        super.attachBaseContext(base.createConfigurationContext(config))
    }
}

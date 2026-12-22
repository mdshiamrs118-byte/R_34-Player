package com.example.rule34video.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout

/** Keeps thumbnails 16:9 at any column count. */
class RatioFrameLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val height = MeasureSpec.getSize(widthSpec) * 9 / 16
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }
}

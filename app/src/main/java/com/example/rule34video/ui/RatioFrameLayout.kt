package com.example.rule34video.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout

/** Keeps thumbnails 16:9 at any column count. */
class RatioFrameLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    // Scrolling away, switching tabs or leaving the screen ends the preview
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) post { Preview.stopIn(this) }
    }

    override fun onDetachedFromWindow() {
        Preview.stopIn(this)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val height = MeasureSpec.getSize(widthSpec) * 9 / 16
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }
}

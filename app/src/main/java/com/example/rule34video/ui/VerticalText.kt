package com.example.rule34video.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/** Text reading bottom to top, background included, for the left rail. */
class VerticalText(context: Context, attrs: AttributeSet) : AppCompatTextView(context, attrs) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        super.onMeasure(heightSpec, widthSpec)
        setMeasuredDimension(measuredHeight, measuredWidth)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(0f, height.toFloat())
        canvas.rotate(-90f)
        background?.let { it.setBounds(0, 0, height, width); it.draw(canvas) }
        paint.color = currentTextColor
        val y = width / 2f - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(text.toString().uppercase(), (height - paint.measureText(text.toString().uppercase())) / 2f, y, paint)
        canvas.restore()
    }

    // The background is drawn rotated in onDraw instead
    override fun draw(canvas: Canvas) = onDraw(canvas)
}

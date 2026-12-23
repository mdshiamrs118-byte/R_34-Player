package com.example.rule34video

import android.graphics.Canvas
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rule34video.data.Suggestion
import com.example.rule34video.data.Suggestions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Search history and live suggestions, shown over the results while searching. */
class SearchPanel(
    private val list: RecyclerView,
    private val scope: CoroutineScope,
    private val onPick: (String) -> Unit
) {
    private val context = list.context
    private val rows = mutableListOf<Suggestion>()
    private var job: Job? = null

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_suggestion, parent, false)
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            holder.itemView.findViewById<TextView>(R.id.tvBadge).text = row.badge
            holder.itemView.findViewById<TextView>(R.id.tvName).text = row.title
            holder.itemView.findViewById<TextView>(R.id.tvDetail).text = row.detail
            holder.itemView.setOnClickListener { onPick(row.title) }
        }

        override fun getItemCount() = rows.size
    }

    init {
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        addSwipeToDelete()
    }

    fun show(text: String) {
        list.visibility = View.VISIBLE
        job?.cancel()
        val past = SearchHistory.all(context)
            .filter { it.contains(text, ignoreCase = true) }
            .map { Suggestion(it, "Recent • swipe to delete", HISTORY) }
        submit(past)
        if (text.length < 2) return
        job = scope.launch {
            delay(250) // Wait for a pause in typing
            submit(past.take(3) + Suggestions.fetch(text))
        }
    }

    fun hide() {
        job?.cancel()
        list.visibility = View.GONE
    }

    fun setTopInset(height: Int) {
        list.setPadding(0, height, 0, list.paddingBottom)
    }

    private fun submit(items: List<Suggestion>) {
        rows.clear()
        rows.addAll(items)
        adapter.notifyDataSetChanged()
    }

    private fun addSwipeToDelete() {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val directions = ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT

        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, directions) {
            override fun onMove(
                view: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder
            ) = false

            // Only history can be swiped away
            override fun getSwipeDirs(view: RecyclerView, holder: RecyclerView.ViewHolder): Int =
                if (rows.getOrNull(holder.bindingAdapterPosition)?.badge == HISTORY) directions else 0

            override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) {
                val position = holder.bindingAdapterPosition
                if (position !in rows.indices) return
                SearchHistory.remove(context, rows.removeAt(position).title)
                adapter.notifyItemRemoved(position)
            }

            override fun onChildDraw(
                canvas: Canvas, view: RecyclerView, holder: RecyclerView.ViewHolder,
                dX: Float, dY: Float, state: Int, active: Boolean
            ) {
                val row = holder.itemView
                if (dX != 0f) {
                    val density = context.resources.displayMetrics.density
                    paint.color = ContextCompat.getColor(context, R.color.accent)
                    val left = if (dX > 0) row.left.toFloat() else row.right + dX
                    val right = if (dX > 0) row.left + dX else row.right.toFloat()
                    canvas.drawRect(left, row.top.toFloat(), right, row.bottom.toFloat(), paint)
                    paint.color = ContextCompat.getColor(context, R.color.white)
                    paint.textSize = 14 * density
                    paint.textAlign = if (dX > 0) Paint.Align.LEFT else Paint.Align.RIGHT
                    val x = if (dX > 0) row.left + 20 * density else row.right - 20 * density
                    canvas.drawText("Delete", x, (row.top + row.bottom) / 2f + 5 * density, paint)
                }
                super.onChildDraw(canvas, view, holder, dX, dY, state, active)
            }
        }).attachToRecyclerView(list)
    }

    private companion object {
        const val HISTORY = "↺"
    }
}

package com.example.rule34video.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.R
import com.example.rule34video.data.VideoItem

class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    private val thumbnail: ImageView = itemView.findViewById(R.id.ivThumbnail)
    private val title: TextView = itemView.findViewById(R.id.tvTitle)
    private val duration: TextView = itemView.findViewById(R.id.tvDuration)
    private val views: TextView = itemView.findViewById(R.id.tvViews)

    fun bind(item: VideoItem) {
        title.text = item.title
        duration.text = item.duration
        views.text = item.views

        Glide.with(itemView.context)
            .load(item.thumbnail.takeIf { it.isNotEmpty() }?.let {
                GlideUrl(it, LazyHeaders.Builder().addHeader("Referer", "https://rule34video.com/").build())
            })
            .placeholder(android.R.color.darker_gray)
            .error(android.R.color.darker_gray)
            .into(thumbnail)
    }
}
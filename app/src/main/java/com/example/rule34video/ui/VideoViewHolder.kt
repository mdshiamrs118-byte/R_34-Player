package com.example.rule34video.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.R
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoItem

class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    private val thumbnail: ImageView = itemView.findViewById(R.id.ivThumbnail)
    private val title: TextView = itemView.findViewById(R.id.tvTitle)
    private val duration: TextView = itemView.findViewById(R.id.tvDuration)
    private val views: TextView = itemView.findViewById(R.id.tvViews)

    fun bind(item: VideoItem) {
        val frame = thumbnail.parent as ViewGroup
        Preview.stopIn(frame)
        frame.clipToOutline = true
        itemView.setOnLongClickListener {
            if (item.previewUrl.isEmpty()) {
                Toast.makeText(itemView.context, "No preview for this video", Toast.LENGTH_SHORT).show()
            } else {
                Preview.start(frame, item.previewUrl)
            }
            true
        }

        title.text = item.title
        duration.text = item.duration
        views.text = item.views

        // Small list thumbnails first; the large poster only if they fail
        val glide = Glide.with(itemView.context)
        val listed = item.thumbnail.takeIf { "videos_screenshots" in it }
        val first = listed ?: screenshot(item.url, "336x189/1.jpg")
        val backup = glide.load(image(screenshot(item.url, "preview.jpg")))
            .error(android.R.color.darker_gray)

        glide.load(image(first))
            .placeholder(android.R.color.darker_gray)
            .error(backup)
            .into(thumbnail)
    }

    private fun screenshot(pageUrl: String, file: String): String {
        val id = Regex("""/videos?/(\d+)""").find(pageUrl)?.groupValues?.get(1)?.toLongOrNull()
            ?: return ""
        return "${Http.SITE}contents/videos_screenshots/${id / 1000 * 1000}/$id/$file"
    }

    private fun image(url: String): GlideUrl? =
        if (url.isEmpty()) null
        else GlideUrl(
            url,
            LazyHeaders.Builder()
                .addHeader("Referer", Http.SITE)
                .addHeader("User-Agent", Http.USER_AGENT)
                .build()
        )
}

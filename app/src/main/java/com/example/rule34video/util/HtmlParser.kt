package com.example.rule34video.util

import com.example.rule34video.data.VideoItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object HtmlParser {

    private const val BASE_URL = "https://rule34video.com"

    fun parseVideoList(html: String): List<VideoItem> {
        val doc: Document = Jsoup.parse(html, BASE_URL)
        val items = mutableListOf<VideoItem>()

        // From recording: #custom_list_videos_most_recent_videos_items > .item.thumb[data-video-card-id]
        // Ads have no data-video-card-id, so they are skipped automatically
        // Search pages use a different container, so fall back to any video card
        val cards = doc.select("#custom_list_videos_most_recent_videos_items > .item.thumb[data-video-card-id]")
            .ifEmpty { doc.select(".item.thumb") }

        for (card in cards) {
            val id = card.attr("data-video-card-id").ifEmpty { card.attr("data-fy-card") }
            val link = card.selectFirst("a.th") ?: continue
            val href = link.absUrl("href")
            if (!href.contains("/video")) continue
            val title = card.selectFirst(".thumb_title")?.text() ?: ""
            // Lazy-loaded images keep the real address in a data-* attribute
            val image = card.selectFirst("img.thumb")?.also { if (it.hasAttr("data-rd-src")) it.attr("src", it.attr("data-rd-src")) }
            val thumb = listOf("data-original", "data-src", "data-webp", "src")
                .map { image?.absUrl(it).orEmpty() }
                .firstOrNull { it.startsWith("http") }
                .orEmpty()
            val duration = card.selectFirst(".time")?.text() ?: ""
            val rating = card.selectFirst(".rating")?.text() ?: ""
            val views = card.selectFirst(".video-views-count")?.text() ?: ""
            val comments = card.selectFirst(".video-comments-count")?.text() ?: ""
            val submitted = card.selectFirst(".video-card-meta__date")?.attr("title") ?: ""

            val isFuta = card.selectFirst(".futa") != null
            val hasSound = card.selectFirst(".sound") != null

            items.add(
                VideoItem(
                    previewUrl = card.selectFirst("[data-preview]")?.absUrl("data-preview").orEmpty(),
                    id = id,
                    title = title,
                    url = href,
                    thumbnail = thumb,
                    duration = duration,
                    rating = rating,
                    views = views,
                    comments = comments,
                    submitted = submitted,
                    isFuta = isFuta,
                    hasSound = hasSound
                )
            )
        }
        return items.distinctBy { it.url }
    }
}
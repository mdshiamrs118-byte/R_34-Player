package com.example.rule34video.util

import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoPage
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/** Reads a video page. Selectors follow yt-dlp's extractor for this site. */
object PageParser {

    fun parse(html: String, pageUrl: String): VideoPage {
        val doc = Jsoup.parse(html, Http.SITE)
        val stats = listOfNotNull(
            stat(html, "icon-calendar"),
            stat(html, "icon-eye")?.let { "👁 $it" },
            stat(html, "icon-clock")?.let { "🕒 $it" }
        ).joinToString("    ")

        return VideoPage(
            title = doc.selectFirst("h1")?.text().orEmpty(),
            stats = stats,
            about = doc.selectFirst("meta[property=og:description], meta[name=description]")
                ?.attr("content").orEmpty(),
            uploader = column(doc, "Uploaded By", ".name").firstOrNull().orEmpty(),
            artists = column(doc, "Artist", ".item"),
            categories = column(doc, "Categories", ".item"),
            tags = doc.select("a.tag_item[href*=/tags/]").map { it.text() }
                .filter { it.isNotBlank() }.distinct(),
            streams = StreamParser.parse(html),
            related = HtmlParser.parseVideoList(html).filter { it.url.trimEnd('/') != pageUrl.trimEnd('/') }
        )
    }

    private fun stat(html: String, icon: String) =
        Regex("""$icon[\s\S]{0,120}?<span>\s*([^<]+?)\s*</span>""").find(html)?.groupValues?.get(1)

    private fun column(doc: Document, label: String, selector: String): List<String> =
        doc.select(".col").toList()
            .filter { it.selectFirst(".label")?.text()?.startsWith(label) == true }
            .flatMap { col -> col.select(selector).map { it.text().trim() } }
            .filter { it.isNotBlank() }
            .distinct()
}

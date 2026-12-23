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
            stat(html, "icon-eye")?.let { "$it views" }
        ).joinToString(" • ")

        // Character tags are written as "name (series)"
        val allTags = doc.select("a.tag_item[href*=/tags/]").map { it.text().trim() }
            .filter { it.isNotBlank() }.distinct()
        val (characters, tags) = allTags.partition { Regex(""".+ \(.+\)""").matches(it) }

        // Only trust the block labelled "Uploaded by": comments also link to members
        val block = doc.select(".col").toList()
            .firstOrNull { it.selectFirst(".label")?.text()?.startsWith("Uploaded", true) == true }
            ?: doc.select(":containsOwn(Uploaded by)").first()?.parent()
        val pill = doc.selectFirst("a.video_meta_pill[href*=/members/]")
        val link = pill ?: block?.selectFirst("a[href*=/members/]")
        val name = pill?.text() ?: block?.selectFirst(".name")?.text() ?: link?.text().orEmpty()
        val image = pill?.selectFirst("img") ?: block?.selectFirst("img")

        return VideoPage(
            title = doc.selectFirst("h1")?.text().orEmpty(),
            stats = stats,
            about = doc.selectFirst("meta[property=og:description], meta[name=description]")
                ?.attr("content").orEmpty(),
            uploader = name.trim(),
            uploaderUrl = link?.absUrl("href").orEmpty(),
            avatar = listOf("data-original", "data-src", "src")
                .map { image?.absUrl(it).orEmpty() }.firstOrNull { it.startsWith("http") }.orEmpty(),
            duration = stat(html, "icon-clock").orEmpty(),
            characters = characters,
            artists = (column(doc, "Artist", ".item") + pills(doc, "/models/")).distinct(),
            categories = (column(doc, "Categories", ".item") + pills(doc, "/categories/")).distinct(),
            tags = tags,
            streams = StreamParser.parse(html),
            related = HtmlParser.parseVideoList(html).filter { it.url.trimEnd('/') != pageUrl.trimEnd('/') }
        )
    }

    private fun pills(doc: Document, path: String) =
        doc.select("a.video_meta_pill[href*=$path]").map { it.text().trim() }.filter { it.isNotBlank() }

    private fun stat(html: String, icon: String) =
        Regex("""$icon[\s\S]{0,120}?<span>\s*([^<]+?)\s*</span>""").find(html)?.groupValues?.get(1)

    private fun column(doc: Document, label: String, selector: String): List<String> =
        doc.select(".col").toList()
            .filter { it.selectFirst(".label")?.text()?.startsWith(label, true) == true }
            .flatMap { col -> col.select(selector).map { it.text().trim() } }
            .filter { it.isNotBlank() }
            .distinct()
}

package com.example.rule34video.util

import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class Member(
    val name: String,
    val avatar: String,
    val cover: String,
    val tagline: String,
    val stats: String,
    val about: String,
    val links: List<Pair<String, String>>
)

object MemberParser {

    fun profile(html: String, id: Long): Member {
        val doc = Jsoup.parse(html, Http.SITE)
        // Image addresses follow from the member ID if the page markup differs
        val base = "${Http.SITE}contents/avatars/${id / 1000 * 1000}/$id"
        fun image(element: Element?, fallback: String) =
            element?.absUrl("src")?.takeIf { it.startsWith("http") } ?: fallback

        val facts = doc.select(".ma-dl > div").map {
            "${it.selectFirst("dt")?.text().orEmpty()}: ${it.selectFirst("dd")?.text().orEmpty()}"
        }
        val text = doc.selectFirst(".ma-pub__about .ma-card p")?.text().orEmpty()

        return Member(
            name = doc.selectFirst("#rdp-name, .ma-hero__id h1, h1")?.text().orEmpty(),
            avatar = image(doc.selectFirst(".ma-av--xl img"), "$base.png"),
            cover = image(doc.selectFirst("img.ma-hero__cover, .ma-hero__cover img"), "${base}c.png"),
            tagline = doc.selectFirst(".ma-hero__id p")?.text().orEmpty(),
            stats = doc.select(".ma-stats .ma-stat").map { it.text() }.joinToString("  •  "),
            about = (listOf(text) + facts).filter { it.isNotBlank() }.joinToString("\n"),
            links = doc.select(".ma-hero__links a").map { it.text().trim() to it.absUrl("href") }
                .filter { it.first.isNotEmpty() && it.second.startsWith("http") }
        )
    }

    fun isFor(html: String, id: String): Boolean {
        val canonical = Jsoup.parse(html).selectFirst("link[rel=canonical]")?.attr("href").orEmpty()
        return canonical.isEmpty() || "/members/$id/" in canonical
    }

    /** The address behind the site's "Next" link, if it is a real one. */
    fun nextPage(html: String): String? = Jsoup.parse(html, Http.SITE).select("a").toList()
        .firstOrNull { it.text().startsWith("Next") && "from" in it.attr("href") }
        ?.absUrl("href")

    fun pageCount(html: String): Int? =
        Regex("""Page\s+\d+\s+of\s+(\d+)""").find(Jsoup.parse(html).text())?.groupValues?.get(1)?.toIntOrNull()

    /** Member pages use their own card markup. */
    fun videos(html: String): List<VideoItem> {
        val cards = Jsoup.parse(html, Http.SITE).select(".item.ma-v[data-video-card-id]")
        val items = cards.toList().mapNotNull { card ->
            val link = card.selectFirst("a.ma-thumb, a[href*=/video]") ?: return@mapNotNull null
            val meta = card.select(".ma-v__m span").map { it.text() }
            VideoItem(
                id = card.attr("data-video-card-id"),
                title = card.selectFirst(".ma-v__t")?.text() ?: card.attr("data-title"),
                url = link.absUrl("href"),
                thumbnail = card.selectFirst("img")?.absUrl("src").orEmpty(),
                duration = card.selectFirst(".ma-dur")?.text().orEmpty(),
                rating = "",
                views = meta.firstOrNull().orEmpty(),
                comments = "",
                submitted = meta.getOrNull(1).orEmpty(),
                isFuta = false,
                hasSound = false,
                previewUrl = card.selectFirst("[data-preview]")?.absUrl("data-preview").orEmpty()
            )
        }.distinctBy { it.url }
        // Fall back to the ordinary card layout
        return items.ifEmpty { HtmlParser.parseVideoList(html) }
    }
}

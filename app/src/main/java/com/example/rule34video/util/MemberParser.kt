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
            stats = doc.select(".ma-stats .ma-stat").map { it.text() }
                .filter { "Subscribers" in it }.joinToString(),
            about = (listOf(text) + facts).filter { it.isNotBlank() }.joinToString("\n"),
            links = doc.select(".ma-hero__links a").map { it.text().trim() to it.absUrl("href") }
                .filter { it.first.isNotEmpty() && it.second.startsWith("http") }
        )
    }

    fun pageCount(html: String): Int? =
        Regex("""Page\s+\d+\s+of\s+(\d+)""").find(Jsoup.parse(html).text())?.groupValues?.get(1)?.toIntOrNull()

    /** The numbers shown on the profile's own tabs, by tab name. */
    fun counts(html: String): Map<String, String> =
        Jsoup.parse(html).select("nav.ma-ptabs a").toList().associate {
            it.ownText().trim() to it.select(".ma-count").text().trim('(', ')', ' ')
        }

    /** Only cards inside the named list count, so nothing else on the page slips in. */
    fun videos(html: String, listId: String): List<VideoItem> {
        val cards = Jsoup.parse(html, Http.SITE).select("#$listId .item.ma-v[data-video-card-id]")
        return cards.toList().mapNotNull { card ->
            val link = card.selectFirst("a.ma-thumb") ?: return@mapNotNull null
            val meta = card.select(".ma-v__m span").map { it.text() }
            item(
                url = link.absUrl("href"),
                title = card.attr("data-title"),
                thumbnail = card.selectFirst("img")?.absUrl("src").orEmpty(),
                duration = card.selectFirst(".ma-dur")?.text().orEmpty(),
                views = meta.firstOrNull().orEmpty(),
                preview = link.absUrl("data-preview")
            )
        }.distinctBy { it.url }
    }

    /** Your own lists: the cards inside the page's video list, or else every video card. */
    fun accountVideos(html: String): List<VideoItem> {
        val doc = Jsoup.parse(html, Http.SITE)
        val inList = doc.select("[id^=list_videos] .item.ma-v")
        val cards = if (inList.isEmpty()) doc.select(".item.ma-v, .item.thumb") else inList
        return cards.toList().mapNotNull { card ->
            val link = card.selectFirst("a[href*=/video/]") ?: return@mapNotNull null
            val image = card.selectFirst("img")
            item(
                url = link.absUrl("href"),
                title = card.attr("data-title").ifEmpty { link.attr("title").ifEmpty { image?.attr("alt").orEmpty() } },
                thumbnail = listOf("data-original", "data-rd-jpg", "data-src", "src")
                    .mapNotNull { image?.absUrl(it) }.firstOrNull { it.startsWith("http") }.orEmpty(),
                duration = card.selectFirst(".ma-dur, .time")?.text().orEmpty()
            )
        }.distinctBy { it.url }
    }

    /** Playlists reuse the video card, with the video count where the duration goes. */
    fun playlists(html: String): List<VideoItem> =
        Jsoup.parse(html, Http.SITE).select("[id^=list_playlists] .item.ma-pl")
            .toList().map { card ->
                item(
                    url = card.absUrl("data-url"),
                    title = card.attr("data-title"),
                    thumbnail = card.selectFirst("img")?.absUrl("src").orEmpty(),
                    duration = "${card.attr("data-count")} videos",
                    views = "${card.attr("data-views")} views"
                )
            }

    /** The videos inside one playlist. */
    fun playlistVideos(html: String): List<VideoItem> {
        val doc = Jsoup.parse(html, Http.SITE)
        val inside = doc.select("[id*=playlist] a[href*=/video/]")
        val links = if (inside.isEmpty()) doc.select("a[href*=/video/]") else inside
        return links.toList().groupBy { it.absUrl("href") }.map { (url, same) ->
            val title = same.map { it.attr("title") }.firstOrNull { it.isNotBlank() }
                ?: same.map { it.text() }.maxByOrNull { it.length }.orEmpty()
            val image = same.mapNotNull { it.selectFirst("img") }.firstOrNull()
            item(url = url, title = title, thumbnail = image?.absUrl("src").orEmpty())
        }
    }

    private fun item(
        url: String, title: String, thumbnail: String,
        duration: String = "", views: String = "", preview: String = ""
    ) = VideoItem(
        id = url, title = title, url = url, thumbnail = thumbnail, duration = duration,
        rating = "", views = views, comments = "", submitted = "",
        isFuta = false, hasSound = false, previewUrl = preview
    )
}

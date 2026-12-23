package com.example.rule34video.data

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import okhttp3.HttpUrl.Companion.toHttpUrl

data class Tag(val name: String, val detail: String, val videos: String)

/** Reads the site's Tags page itself; only "load more" uses its data address. */
object TagWiki {

    suspend fun load(group: String, query: String, offset: Int): List<Tag> {
        val path = if (offset == 0) "tags/" else "tag_wiki.php"
        val url = (Http.SITE + path).toHttpUrl().newBuilder()
        if (group.isNotEmpty()) url.addQueryParameter("g", group)
        if (query.isNotEmpty()) url.addQueryParameter("q", query)
        if (offset > 0) {
            url.addQueryParameter("action", "tags")
                .addQueryParameter("view", if (group.isEmpty()) "home" else "group")
                .addQueryParameter("offset", offset.toString())
                .addQueryParameter("limit", "50")
        }
        val body = VideoRepository().html(url.build().toString())
        return if (offset == 0) fromPage(body) else fromData(body)
    }

    private fun isTagLink(link: Element): Boolean {
        val href = link.attr("href")
        return ("/tags/" in href || "/categories/" in href) && "?" !in href && "#" !in href
    }

    // Every entry has a definition link; its row also holds the name and video count
    private fun fromPage(html: String): List<Tag> =
        Jsoup.parse(html, Http.SITE).select("a[href*=?tag=]").toList().mapNotNull { definition ->
            var row = definition.parent()
            while (row != null && !(row.text().contains("videos") && row.select("a").any { isTagLink(it) })) {
                row = row.parent()
            }
            val name = row?.select("a")?.firstOrNull { isTagLink(it) }?.text().orEmpty()
            if (row == null || name.isEmpty()) return@mapNotNull null
            val group = row.selectFirst(".twt-row__g")?.text().orEmpty()
            val count = Regex("""([\d,]+)\s*videos""").findAll(row.text()).lastOrNull()
                ?.groupValues?.get(1).orEmpty()
            Tag(
                name,
                listOf(group, definition.text()).filter { it.isNotBlank() }.joinToString(" • "),
                count
            )
        }.distinctBy { it.name }

    /** The shape of this answer varies, so accept either a list of entries or ready-made rows. */
    private fun fromData(body: String): List<Tag> {
        val root = JSONObject(body)
        for (key in root.keys()) {
            val value = root.get(key)
            if (value is String && "?tag=" in value) return fromPage(value)
            if (value is JSONArray && value.optJSONObject(0)?.has("n") == true) {
                return (0 until value.length()).map {
                    val item = value.getJSONObject(it)
                    Tag(item.optString("n"), item.optString("s"), item.optString("v"))
                }
            }
        }
        val names = root.keys().asSequence().joinToString()
        throw RuntimeException("Unknown answer ($names) ${root.optString("message")}")
    }
}

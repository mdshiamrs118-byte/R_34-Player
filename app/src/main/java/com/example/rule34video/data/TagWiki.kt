package com.example.rule34video.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

data class Tag(val key: String, val name: String, val detail: String, val videos: Int, val draft: Boolean)

/** received counts what the site sent, so paging stays in step even when entries are filtered. */
data class TagList(val tags: List<Tag>, val received: Int, val total: Int)

object TagWiki {

    suspend fun load(group: String, query: String, az: Boolean, letter: String, offset: Int): TagList {
        // "popular" is the request seen on the real page. Group requests were not recorded, so check them.
        var answer = request("popular", group, query, az, letter, offset)
        if (group.isNotEmpty() && (answer.second.isEmpty() || answer.second.any { it.optString("slug") != group })) {
            answer = request("group", group, query, az, letter, offset)
        }
        val items = answer.second
        val matching = items.filter {
            query.isEmpty() || it.optString("n").contains(query, true) || it.optString("s").contains(query, true)
        }
        // If the site ignored the search words, use its search-as-you-type lists instead
        if (query.isNotEmpty() && matching.size < items.size / 2) {
            val found = Suggestions.fetch(query).map { Tag(it.badge + it.title, it.title, it.detail, -1, false) }
            return TagList(if (offset == 0) found else emptyList(), 0, found.size)
        }
        val tags = matching.map {
            Tag(
                it.optString("t") + it.optInt("oid"),
                it.optString("n"),
                it.optString("s"),
                it.optInt("v"),
                it.optInt("d") == 1
            )
        }
        return TagList(tags, items.size, answer.first)
    }

    private suspend fun request(
        view: String, group: String, query: String, az: Boolean, letter: String, offset: Int
    ): Pair<Int, List<JSONObject>> {
        val url = "${Http.SITE}tag_wiki.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "tags")
            .addQueryParameter("view", view)
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("limit", "50")
        if (group.isNotEmpty()) url.addQueryParameter("g", group)
        if (query.isNotEmpty()) url.addQueryParameter("q", query)
        if (az) url.addQueryParameter("sort", "az")
        if (letter.isNotEmpty()) url.addQueryParameter("letter", letter)
        val root = JSONObject(VideoRepository().html(url.build().toString()))
        val items = root.optJSONArray("items")
            ?: throw RuntimeException(root.optString("message", "The site sent no list"))
        return root.optInt("total", Int.MAX_VALUE) to (0 until items.length()).map { items.getJSONObject(it) }
    }
}

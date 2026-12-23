package com.example.rule34video.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject

data class Tag(val id: Int, val name: String, val detail: String, val videos: Int)

data class TagPage(val total: Int, val groups: List<Pair<String, String>>, val tags: List<Tag>)

object TagWiki {
    private const val PAGE = 50

    suspend fun load(group: String, query: String, letter: String, offset: Int): TagPage =
        withContext(Dispatchers.IO) {
            val url = "${Http.SITE}tag_wiki.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "tags")
                .addQueryParameter("view", if (group.isEmpty()) "home" else "group")
                .addQueryParameter("offset", offset.toString())
                .addQueryParameter("limit", PAGE.toString())
            if (group.isNotEmpty()) url.addQueryParameter("g", group)
            if (query.isNotEmpty()) url.addQueryParameter("q", query)
            if (letter.isNotEmpty()) url.addQueryParameter("sort", "az").addQueryParameter("letter", letter)

            val request = Request.Builder()
                .url(url.build())
                .header("User-Agent", Http.USER_AGENT)
                .header("Referer", Http.SITE)
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw RuntimeException("HTTP ${response.code}")
                parse(JSONObject(response.body?.string().orEmpty()))
            }
        }

    private fun parse(root: JSONObject): TagPage {
        val groups = root.optJSONArray("groups")
        val items = root.getJSONArray("items")
        return TagPage(
            total = root.optJSONObject("totals")?.optInt("entries") ?: 0,
            groups = (0 until (groups?.length() ?: 0)).map {
                val group = groups!!.getJSONObject(it)
                group.optString("slug") to group.optString("name")
            },
            tags = (0 until items.length()).map {
                val item = items.getJSONObject(it)
                Tag(
                    id = item.optInt("id"),
                    name = item.optString("n"),
                    detail = listOf(item.optString("gn"), item.optString("s"))
                        .filter { text -> text.isNotBlank() && text != "null" }.joinToString(" • "),
                    videos = item.optInt("v")
                )
            }
        )
    }
}

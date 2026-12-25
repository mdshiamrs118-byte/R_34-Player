package com.example.rule34video.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject

data class Suggestion(val title: String, val detail: String, val badge: String, val id: String = "")

object Suggestions {

    /** Asks the site's three search-as-you-type addresses at the same time. */
    suspend fun fetch(query: String): List<Suggestion> = coroutineScope {
        val tags = async(Dispatchers.IO) { load("tags_json.php", query, "T", "Tag") }
        val artists = async(Dispatchers.IO) { load("models_json.php", query, "A", "Artist") }
        val categories = async(Dispatchers.IO) { load("categories_json.php", query, "C", "Category") }
        tags.await().take(10) + artists.await().take(5) + categories.await().take(5)
    }

    private fun load(file: String, query: String, badge: String, type: String): List<Suggestion> =
        try {
            val url = (Http.SITE + file).toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("advanced_search", "true")
                .addQueryParameter("id", "true")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", Http.USER_AGENT)
                .header("Referer", Http.SITE)
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
            Http.client.newCall(request).execute().use { response ->
                val items = JSONObject(response.body?.string().orEmpty()).getJSONArray("items")
                (0 until items.length()).map { index ->
                    val item = items.getJSONObject(index)
                    val total = item.optString("total")
                    Suggestion(
                        item.getString("title"),
                        if (total.isEmpty()) type else "$type • $total videos",
                        badge,
                        item.optString("id")
                    )
                }
            }
        } catch (e: Exception) {
            // One list failing should not hide the other two
            emptyList()
        }
}

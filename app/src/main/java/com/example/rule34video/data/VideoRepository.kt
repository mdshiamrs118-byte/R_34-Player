package com.example.rule34video.data

import com.example.rule34video.util.HtmlParser
import com.example.rule34video.util.PageParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

class VideoRepository {

    // Pages after the first come from the site's own list-loading requests
    suspend fun fetchHomeVideos(page: Int): List<VideoItem> {
        val url = if (page == 1) "${Http.SITE}?sort_by=post_date"
        else "${Http.SITE}?mode=async&function=get_block" +
            "&block_id=custom_list_videos_most_recent_videos&sort_by=post_date&from=$page"
        return HtmlParser.parseVideoList(download(url))
    }

    suspend fun search(query: String, page: Int): List<VideoItem> {
        val url = "${Http.SITE}search/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
        if (page > 1) {
            url.addQueryParameter("mode", "async")
                .addQueryParameter("function", "get_block")
                .addQueryParameter("block_id", "custom_list_videos_videos_list_search")
                .addQueryParameter("from_videos", page.toString())
                .addQueryParameter("from_albums", page.toString())
        }
        return HtmlParser.parseVideoList(download(url.build().toString()))
    }

    suspend fun fetchPage(pageUrl: String): VideoPage {
        val html = download(pageUrl)
        return withContext(Dispatchers.Default) { PageParser.parse(html, pageUrl) }
    }

    suspend fun html(url: String): String = download(url)

    private suspend fun download(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", Http.USER_AGENT)
            .header("Referer", Http.SITE)
            .build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw RuntimeException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
    }
}

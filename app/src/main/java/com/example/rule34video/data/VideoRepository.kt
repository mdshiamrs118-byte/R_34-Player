package com.example.rule34video.data

import com.example.rule34video.util.HtmlParser
import com.example.rule34video.util.StreamParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

class VideoRepository {

    suspend fun fetchHomeVideos(): List<VideoItem> =
        HtmlParser.parseVideoList(download("${Http.SITE}?sort_by=post_date"))

    suspend fun search(query: String): List<VideoItem> {
        val url = "${Http.SITE}search/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build()
        return HtmlParser.parseVideoList(download(url.toString()))
    }

    suspend fun fetchStreams(pageUrl: String): List<Stream> =
        StreamParser.parse(download(pageUrl))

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

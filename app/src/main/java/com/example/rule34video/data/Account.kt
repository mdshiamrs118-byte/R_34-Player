package com.example.rule34video.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONObject

/** Account changes, sent the way the site's own pages send them. */
object Account {

    class Result(val error: String?, val body: String = "")

    private suspend fun token(): String = try {
        JSONObject(VideoRepository().html("${Http.SITE}playlist_security.php")).optString("csrf_token")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ""
    }

    suspend fun post(url: String, body: RequestBody, csrf: String = ""): Result = try {
        withContext(Dispatchers.IO) {
            val key = csrf.ifEmpty { token() }
            val request = Request.Builder()
                .url(url)
                .post(body)
                .header("User-Agent", Http.USER_AGENT)
                .header("Referer", url)
                .header("Origin", Http.SITE.trimEnd('/'))
                .header("X-Requested-With", "XMLHttpRequest")
                .header("X-Playlist-CSRF", key)
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .build()
            Http.client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) Result("HTTP ${response.code}") else read(text)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result(e.message ?: "Request failed")
    }

    // Answers are JSON, or for a few actions a piece of a web page
    private fun read(text: String): Result {
        if (!text.trimStart().startsWith("{")) {
            val worked = "class=\"success\"" in text || "data-playlist-id" in text
            return Result(if (worked) null else "The site refused it. Are you logged in?", text)
        }
        val answer = JSONObject(text)
        if (answer.optString("status") == "success") return Result(null, text)
        val error = answer.optJSONArray("errors")?.optJSONObject(0)
        val reason = error?.let { "${it.optString("code")} ${it.optString("field")}".trim() }
        return Result(reason ?: "The site refused it. Are you logged in?", text)
    }

    suspend fun request(url: String, vararg params: Pair<String, String>): Result {
        val key = token()
        val form = FormBody.Builder()
            .add("mode", "async")
            .add("format", "json")
            .add("csrf_token", key)
        for ((name, value) in params) form.add(name, value)
        return post(url, form.build(), key)
    }

    /** Returns null on success, otherwise why the site refused. */
    suspend fun send(url: String, vararg params: Pair<String, String>) = request(url, *params).error
}

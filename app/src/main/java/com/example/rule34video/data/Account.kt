package com.example.rule34video.data

import org.json.JSONObject

/** Account changes, using the standard requests of the engine this kind of site runs on. */
object Account {

    /** Returns null on success, otherwise why the site refused. */
    suspend fun send(pageUrl: String, vararg params: Pair<String, String>): String? = try {
        val query = (listOf("mode" to "async", "format" to "json") + params)
            .joinToString("&") { "${it.first}=${it.second}" }
        val body = VideoRepository().html("$pageUrl?$query")
        val answer = JSONObject(body)
        if (answer.optString("status") == "success") null
        else answer.optJSONArray("errors")?.optJSONObject(0)?.let {
            it.optString("message").ifEmpty { it.optString("code") }
        } ?: "The site refused it. Are you logged in?"
    } catch (e: org.json.JSONException) {
        "The site didn't accept this request"
    } catch (e: java.io.IOException) {
        e.message
    } catch (e: RuntimeException) {
        e.message
    }
}

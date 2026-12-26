package com.example.rule34video.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** The Notifications and For you switches, sent exactly as the site's pages send them. */
object Preferences {

    suspend fun history(): JSONObject = call("my_history.php?_=${System.currentTimeMillis()}")

    suspend fun setHistoryPaused(paused: Boolean, revision: Int, token: String): JSONObject {
        val json = JSONObject().put("action", if (paused) "pause" else "resume").put("revision", revision)
        val body = json.toString().toByteArray().toRequestBody("application/json; charset=utf-8".toMediaType())
        return call("my_history.php", body, "X-History-CSRF" to token)
    }

    suspend fun forYou(): JSONObject = call("for_you.php?action=state")

    suspend fun setForYou(name: String, on: Boolean, token: String): JSONObject = call(
        "for_you.php?action=settings",
        FormBody.Builder().add(name, if (on) "1" else "0").build(), "X-ForYou-CSRF" to token
    )

    suspend fun resetForYou(token: String): JSONObject = call(
        "for_you.php?action=reset",
        FormBody.Builder().add("confirm", "1").build(), "X-ForYou-CSRF" to token
    )

    private suspend fun call(
        path: String, body: RequestBody? = null, header: Pair<String, String>? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(Http.SITE + path)
            .header("User-Agent", Http.USER_AGENT)
            .header("Referer", "${Http.SITE}my/settings/")
            .header("Origin", Http.SITE.trimEnd('/'))
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
        if (body != null) request.post(body)
        if (header != null) request.header(header.first, header.second)
        Http.client.newCall(request.build()).execute().use {
            if (!it.isSuccessful) throw RuntimeException("HTTP ${it.code}")
            val answer = JSONObject(it.body?.string().orEmpty())
            val status = answer.optString("status")
            if (status != "success" && status != "ok") throw RuntimeException("The site refused it")
            answer
        }
    }
}

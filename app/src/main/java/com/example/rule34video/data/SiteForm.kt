package com.example.rule34video.data

import okhttp3.FormBody
import okhttp3.MultipartBody
import okhttp3.Request
import org.jsoup.Jsoup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One of the site's settings forms: read with its current values, changed and sent back. */
class SiteForm(
    private val address: String,
    private val multipart: Boolean,
    val fields: LinkedHashMap<String, String>,
    val switchOn: Boolean
) {
    suspend fun submit() = withContext(Dispatchers.IO) {
        val body = if (multipart) {
            MultipartBody.Builder().setType(MultipartBody.FORM)
                .apply { fields.forEach { (name, value) -> addFormDataPart(name, value) } }.build()
        } else {
            FormBody.Builder().apply { fields.forEach { (name, value) -> add(name, value) } }.build()
        }
        val request = Request.Builder().url(address).post(body)
            .header("User-Agent", Http.USER_AGENT)
            .header("Referer", address)
            .header("Origin", Http.SITE.trimEnd('/'))
            .build()
        Http.client.newCall(request).execute().use {
            if (!it.isSuccessful) throw RuntimeException("HTTP ${it.code}")
        }
    }

    companion object {
        /** Returns null when the form is missing, which normally means you are logged out. */
        suspend fun load(path: String, selector: String): SiteForm? {
            val address = Http.SITE + path
            val page = Jsoup.parse(VideoRepository().html(address), address)
            val form = page.selectFirst(selector) ?: return null
            val fields = LinkedHashMap<String, String>()
            for (field in form.select("input[name], select[name], textarea[name]")) {
                val type = field.attr("type")
                if (type == "file" || type == "submit" || type == "button") continue
                if ((type == "checkbox" || type == "radio") && !field.hasAttr("checked")) continue
                fields[field.attr("name")] = when (field.tagName()) {
                    "select" -> field.selectFirst("option[selected]")?.attr("value").orEmpty()
                    "textarea" -> field.wholeText()
                    else -> field.attr("value")
                }
            }
            val on = form.selectFirst("[role=switch]")?.attr("aria-checked") == "true"
            val target = form.absUrl("action").ifEmpty { address }
            return SiteForm(target, "multipart" in form.attr("enctype"), fields, on)
        }
    }
}

package com.example.rule34video.util

import com.example.rule34video.data.Http
import com.example.rule34video.data.Stream
import org.jsoup.Jsoup

/** Finds the playable MP4 links on a video page (method based on yt-dlp). */
object StreamParser {

    fun parse(html: String): List<Stream> {
        val downloads = Jsoup.parse(html, Http.SITE)
            .select("a[href*=download=true]")
            .toList()
            .filter { it.text().contains("MP4", ignoreCase = true) }
            .map { Stream(quality(it.text()), it.absUrl("href")) }

        return downloads.ifEmpty { fromPlayerConfig(html) }
            .distinctBy { it.url }
            .sortedByDescending { it.quality }
    }

    private fun quality(text: String) =
        Regex("""(\d{3,4})p""").find(text)?.groupValues?.get(1)?.toInt() ?: 0

    private fun value(html: String, key: String) =
        Regex("""\b$key\s*:\s*'([^']*)'""").find(html)?.groupValues?.get(1)

    private fun fromPlayerConfig(html: String): List<Stream> {
        val license = value(html, "license_code")
        return listOf("video_url", "video_alt_url", "video_alt_url2", "video_alt_url3").mapNotNull { key ->
            var url = value(html, key) ?: return@mapNotNull null
            if (url.startsWith("function/0/")) {
                url = decode(url.removePrefix("function/0/"), license ?: return@mapNotNull null)
            }
            if (!url.startsWith("http")) return@mapNotNull null
            Stream(quality(value(html, "${key}_text").orEmpty()), url)
        }
    }

    // The player scrambles part of the link using the page's license code
    private fun decode(url: String, licenseCode: String): String {
        val code = licenseCode.replace("$", "")
        val digits = code.map { it.digitToInt() }
        val mod = code.replace('0', '1')
        val center = mod.length / 2
        val difference = mod.substring(0, center + 1).toLong() - mod.substring(center).toLong()
        val key = (4 * Math.abs(difference)).toString().take(center + 1)
        val token = key.flatMapIndexed { i, c ->
            (0..3).map { offset -> (digits[i + offset] + c.digitToInt()) % 10 }
        }

        val parts = url.split("/").toMutableList()
        val hash = parts[5].take(32)
        val order = IntArray(32) { it }
        var sum = 0
        for (from in 31 downTo 0) {
            sum += token[from]
            val to = (from + sum) % 32
            order[from] = order[to].also { order[to] = order[from] }
        }
        parts[5] = order.map { hash[it] }.joinToString("") + parts[5].drop(32)
        return parts.joinToString("/")
    }
}

package com.example.rule34video.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object Http {
    const val SITE = "https://rule34video.com/"
    const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    // The site can tie video links to the session, so pages and player share cookies
    private val cookies = mutableListOf<Cookie>()

    private val jar = object : CookieJar {
        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (c in cookies) {
                this@Http.cookies.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                this@Http.cookies.add(c)
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl) =
            cookies.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}

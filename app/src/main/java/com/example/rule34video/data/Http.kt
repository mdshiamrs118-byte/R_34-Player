package com.example.rule34video.data

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object Http {
    const val SITE = "https://rule34video.com/"
    const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    // Shared with the in-app web pages, so logging in there logs in the whole app
    private val jar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (cookie in cookies) CookieManager.getInstance().setCookie(url.toString(), cookie.toString())
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            CookieManager.getInstance().getCookie(url.toString()).orEmpty()
                .split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}

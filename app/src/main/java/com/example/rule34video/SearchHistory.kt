package com.example.rule34video

import android.content.Context

/** Past searches, newest first, kept only on this phone. */
object SearchHistory {
    private fun prefs(context: Context) = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun all(context: Context): List<String> =
        prefs(context).getString("list", "").orEmpty().split('\n').filter { it.isNotEmpty() }

    fun add(context: Context, query: String) =
        save(context, listOf(query) + all(context).filterNot { it.equals(query, ignoreCase = true) })

    fun remove(context: Context, query: String) = save(context, all(context) - query)

    private fun save(context: Context, items: List<String>) {
        prefs(context).edit().putString("list", items.take(30).joinToString("\n")).apply()
    }
}

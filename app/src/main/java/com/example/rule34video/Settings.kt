package com.example.rule34video

import android.content.Context

object Settings {
    private const val COLUMNS = "columns"

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun columns(context: Context) = prefs(context).getInt(COLUMNS, 2).coerceIn(1, 6)

    fun endless(context: Context) = prefs(context).getBoolean("endless", true)

    fun setEndless(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("endless", value).apply()
    }

    /** Followed uploaders, saved on this phone as name to profile address. */
    fun following(context: Context): Map<String, String> =
        prefs(context).getStringSet("following", emptySet()).orEmpty()
            .associate { it.substringBefore('\n') to it.substringAfter('\n') }

    fun isFollowing(context: Context, name: String) = following(context).containsKey(name)

    fun toggleFollow(context: Context, name: String, url: String) {
        val all = following(context).toMutableMap()
        if (all.remove(name) == null) all[name] = url
        prefs(context).edit().putStringSet("following", all.map { "${it.key}\n${it.value}" }.toSet()).apply()
    }

    fun setColumns(context: Context, value: Int) {
        prefs(context).edit().putInt(COLUMNS, value.coerceIn(1, 6)).apply()
    }
}

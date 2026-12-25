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

    fun setColumns(context: Context, value: Int) {
        prefs(context).edit().putInt(COLUMNS, value.coerceIn(1, 6)).apply()
    }
}

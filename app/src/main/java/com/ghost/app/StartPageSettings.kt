package com.ghost.app

import android.content.Context
import android.net.Uri

object StartPageSettings {
    const val DEFAULT_URL = "https://accounts.spotify.com/en/login"
    private const val PREFS = "ghost_settings"
    private const val KEY_START_URL = "start_url"

    val PRESETS = emptyList<Pair<String, String>>()

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_START_URL, DEFAULT_URL) ?: DEFAULT_URL

    fun set(context: Context, url: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_START_URL, url).apply()
    }

    /** Returns a clean http(s) URL, adding https:// if missing, or null if invalid. */
    fun normalize(input: String?): String? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val withScheme = if ("://" in text) text else "https://$text"
        val uri = Uri.parse(withScheme)
        val okScheme = uri.scheme == "https" || uri.scheme == "http"
        return if (okScheme && !uri.host.isNullOrBlank()) uri.toString() else null
    }
}

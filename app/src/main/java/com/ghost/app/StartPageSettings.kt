package com.ghost.app

import android.content.Context
import android.net.Uri

object StartPageSettings {
    const val DEFAULT_URL = "https://accounts.spotify.com/en/login"
    private const val PREFS = "ghost_settings"
    private const val KEY_START_URL = "start_url"

    enum class AutoPlayMode { DISABLED }
    enum class GuiHackMode { MOBILE_CSS_JS, WIDE_WINDOW, NONE }
    enum class FullscreenMode { DISABLED, ENABLED }
    enum class TimerMode(val minutes: Int) {
        DISABLED(0),
        FIVE_MINUTES(5),
        TEN_MINUTES(10),
        THIRTY_MINUTES(30),
        SIXTY_MINUTES(60)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun getBoolean(context: Context, key: String, default: Boolean) =
        preferences(context).getBoolean(key, default)

    private fun setBoolean(context: Context, key: String, value: Boolean) {
        preferences(context).edit().putBoolean(key, value).apply()
    }

    fun get(context: Context): String =
        preferences(context).getString(KEY_START_URL, DEFAULT_URL)
            ?.takeUnless { it == "https://example.com" } ?: DEFAULT_URL

    fun set(context: Context, url: String) {
        preferences(context).edit().putString(KEY_START_URL, url).apply()
    }

    fun serviceWasRunning(context: Context) = getBoolean(context, "service_running", false)
    fun setServiceRunning(context: Context, running: Boolean) =
        setBoolean(context, "service_running", running)

    /** Returns a clean http(s) URL, adding https:// if missing, or null if invalid. */
    fun normalize(input: String?): String? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val withScheme = if ("://" in text) text else "https://$text"
        val uri = Uri.parse(withScheme)
        val okScheme = uri.scheme == "https" || uri.scheme == "http"
        return if (okScheme && !uri.host.isNullOrBlank()) uri.toString() else null
    }

    fun autoCloseNowPlaying(context: Context) = getBoolean(context, "auto_close_now_playing", false)
    fun setAutoCloseNowPlaying(context: Context, value: Boolean) =
        setBoolean(context, "auto_close_now_playing", value)

    fun takePlayerControl(context: Context) = getBoolean(context, "take_player_control", true)
    fun setTakePlayerControl(context: Context, value: Boolean) =
        setBoolean(context, "take_player_control", value)

    fun guiHackMode(context: Context) = enumValue(context, "gui_hack_mode", GuiHackMode.MOBILE_CSS_JS)
    fun setGuiHackMode(context: Context, value: GuiHackMode) = setEnum(context, "gui_hack_mode", value)

    fun androidAuto(context: Context) = getBoolean(context, "android_auto", true)
    fun setAndroidAuto(context: Context, value: Boolean) = setBoolean(context, "android_auto", value)

    fun amoledTheme(context: Context) = getBoolean(context, "amoled_theme", false)
    fun setAmoledTheme(context: Context, value: Boolean) = setBoolean(context, "amoled_theme", value)

    fun fullscreenMode(context: Context) = enumValue(context, "fullscreen_mode", FullscreenMode.DISABLED)
    fun setFullscreenMode(context: Context, value: FullscreenMode) =
        setEnum(context, "fullscreen_mode", value)

    fun stopOnRecentSwipe(context: Context) = getBoolean(context, "stop_on_recent_swipe", false)
    fun setStopOnRecentSwipe(context: Context, value: Boolean) =
        setBoolean(context, "stop_on_recent_swipe", value)

    fun inactivityTimer(context: Context) = enumValue(context, "inactivity_timer", TimerMode.DISABLED)
    fun setInactivityTimer(context: Context, value: TimerMode) =
        setEnum(context, "inactivity_timer", value)

    fun sleepTimer(context: Context) = enumValue(context, "sleep_timer", TimerMode.DISABLED)
    fun setSleepTimer(context: Context, value: TimerMode) = setEnum(context, "sleep_timer", value)

    fun forcePortrait(context: Context) = getBoolean(context, "force_portrait", true)
    fun setForcePortrait(context: Context, value: Boolean) = setBoolean(context, "force_portrait", value)

    fun forceEnglish(context: Context) = getBoolean(context, "force_english", false)
    fun setForceEnglish(context: Context, value: Boolean) = setBoolean(context, "force_english", value)

    fun playOnHeadphones(context: Context) = getBoolean(context, "play_on_headphones", false)
    fun setPlayOnHeadphones(context: Context, value: Boolean) =
        setBoolean(context, "play_on_headphones", value)

    fun stopOnHeadphonesDisconnect(context: Context) =
        getBoolean(context, "stop_on_headphones_disconnect", true)
    fun setStopOnHeadphonesDisconnect(context: Context, value: Boolean) =
        setBoolean(context, "stop_on_headphones_disconnect", value)

    fun playOnBluetooth(context: Context) = getBoolean(context, "play_on_bluetooth", true)
    fun setPlayOnBluetooth(context: Context, value: Boolean) =
        setBoolean(context, "play_on_bluetooth", value)

    fun stopOnBluetoothDisconnect(context: Context) =
        getBoolean(context, "stop_on_bluetooth_disconnect", true)
    fun setStopOnBluetoothDisconnect(context: Context, value: Boolean) =
        setBoolean(context, "stop_on_bluetooth_disconnect", value)

    private fun <T : Enum<T>> enumValue(context: Context, key: String, default: T): T {
        val value = preferences(context).getString(key, default.name) ?: default.name
        return default.javaClass.enumConstants.firstOrNull { it.name == value } ?: default
    }

    private fun <T : Enum<T>> setEnum(context: Context, key: String, value: T) {
        preferences(context).edit().putString(key, value.name).apply()
    }
}

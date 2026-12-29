package io.github.alexmuraru27.ownyourframe

import android.content.SharedPreferences

class AppSettings(private val prefs: SharedPreferences)
{
    var intervalSeconds: Int
        get() = prefs.getInt(KEY_INTERVAL, DEFAULT_INTERVAL_SECONDS)
        set(value) = prefs.edit().putInt(KEY_INTERVAL, value).apply()

    var randomOrder: Boolean
        get() = prefs.getBoolean(KEY_RANDOM, false)
        set(value) = prefs.edit().putBoolean(KEY_RANDOM, value).apply()

    var webServerEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEB_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WEB_ENABLED, value).apply()

    companion object
    {
        val INTERVAL_CHOICES_SECONDS = intArrayOf(5, 10, 15, 30, 60, 300, 900)
        const val DEFAULT_INTERVAL_SECONDS = 15
        private const val KEY_INTERVAL = "interval_seconds"
        private const val KEY_RANDOM = "random_order"
        private const val KEY_WEB_ENABLED = "web_server_enabled"
    }
}

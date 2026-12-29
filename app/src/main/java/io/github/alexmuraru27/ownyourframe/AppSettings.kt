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

    /** A single photo may be zoomed to fill the screen when that crops little of it. */
    var fillScreen: Boolean
        get() = prefs.getBoolean(KEY_FILL_SCREEN, false)
        set(value) = prefs.edit().putBoolean(KEY_FILL_SCREEN, value).apply()

    var collagesEnabled: Boolean
        get() = prefs.getBoolean(KEY_COLLAGES, true)
        set(value) = prefs.edit().putBoolean(KEY_COLLAGES, value).apply()

    /** The most photos one collage may show (2–5). */
    var maxPhotosPerSlide: Int
        get() = prefs.getInt(KEY_MAX_PHOTOS, DEFAULT_MAX_PHOTOS)
        set(value) = prefs.edit().putInt(KEY_MAX_PHOTOS, value).apply()

    var webServerEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEB_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WEB_ENABLED, value).apply()

    var sleepEnabled: Boolean
        get() = prefs.getBoolean(KEY_SLEEP_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SLEEP_ENABLED, value).apply()

    /** Minutes after midnight. */
    var sleepAtMinute: Int
        get() = prefs.getInt(KEY_SLEEP_AT, DEFAULT_SLEEP_AT_MINUTE)
        set(value) = prefs.edit().putInt(KEY_SLEEP_AT, value).apply()

    /** Minutes after midnight. */
    var wakeAtMinute: Int
        get() = prefs.getInt(KEY_WAKE_AT, DEFAULT_WAKE_AT_MINUTE)
        set(value) = prefs.edit().putInt(KEY_WAKE_AT, value).apply()

    companion object
    {
        val INTERVAL_CHOICES_SECONDS = intArrayOf(5, 10, 15, 30, 60, 300, 900)
        const val DEFAULT_INTERVAL_SECONDS = 15
        const val MIN_COLLAGE_PHOTOS = 2
        private const val DEFAULT_MAX_PHOTOS = 4
        private const val DEFAULT_SLEEP_AT_MINUTE = 22 * 60
        private const val DEFAULT_WAKE_AT_MINUTE = 7 * 60
        private const val KEY_INTERVAL = "interval_seconds"
        private const val KEY_RANDOM = "random_order"
        private const val KEY_FILL_SCREEN = "fill_screen"
        private const val KEY_COLLAGES = "collages_enabled"
        private const val KEY_MAX_PHOTOS = "max_photos_per_slide"
        private const val KEY_WEB_ENABLED = "web_server_enabled"
        private const val KEY_SLEEP_ENABLED = "sleep_enabled"
        private const val KEY_SLEEP_AT = "sleep_at_minute"
        private const val KEY_WAKE_AT = "wake_at_minute"
    }
}

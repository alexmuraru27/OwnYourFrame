package io.github.alexmuraru27.ownyourframe.widgets

import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Readable time zone names for the picker: "Buenos Aires · America/Argentina · GMT-03:00". */
object TimeZones
{
    private val REGIONS = listOf("Africa/", "America/", "Antarctica/", "Asia/", "Atlantic/", "Australia/", "Europe/", "Indian/", "Pacific/")

    class Choice(val id: String, val label: String)
    {
        // ArrayAdapter shows and filters items by their text.
        override fun toString(): String
        {
            return label
        }
    }

    /** City-based zones only (no legacy aliases like "EST5EDT"), sorted by city name. */
    fun choices(nowMillis: Long): List<Choice>
    {
        return TimeZone.getAvailableIDs()
            .filter { id -> REGIONS.any { id.startsWith(it) } }
            .map { Choice(it, label(it, nowMillis)) }
            .sortedBy { it.label }
    }

    fun label(id: String, nowMillis: Long): String
    {
        val city = id.substringAfterLast('/').replace('_', ' ')
        val region = id.substringBeforeLast('/')
        return "$city · $region · ${offset(TimeZone.getTimeZone(id).getOffset(nowMillis))}"
    }

    fun offset(offsetMillis: Int): String
    {
        val minutes = abs(offsetMillis) / 60_000
        var sign = "+"
        if (offsetMillis < 0)
        {
            sign = "-"
        }
        return String.format(Locale.ROOT, "GMT%s%02d:%02d", sign, minutes / 60, minutes % 60)
    }
}

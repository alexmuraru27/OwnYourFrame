package io.github.alexmuraru27.ownyourframe

import java.util.Locale

object Formats
{
    private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

    fun bytes(count: Long): String
    {
        var value = count.toDouble()
        var unit = 0
        while (value >= 1024 && unit < UNITS.size - 1)
        {
            value /= 1024
            unit++
        }
        if (unit == 0)
        {
            return "$count B"
        }
        return String.format(Locale.US, "%.1f %s", value, UNITS[unit])
    }
}

package io.github.alexmuraru27.ownyourframe.widgets

/** WMO weather codes as used by Open-Meteo, mapped to an emoji and a short description. */
object WeatherCodes
{
    class Look(val emoji: String, val description: String)

    private val LOOKS = mapOf(
        0 to Look("☀️", "Clear"),
        1 to Look("🌤️", "Mostly clear"),
        2 to Look("⛅", "Partly cloudy"),
        3 to Look("☁️", "Cloudy"),
        45 to Look("🌫️", "Fog"),
        48 to Look("🌫️", "Fog"),
        51 to Look("🌦️", "Drizzle"),
        53 to Look("🌦️", "Drizzle"),
        55 to Look("🌦️", "Drizzle"),
        56 to Look("🌧️", "Freezing drizzle"),
        57 to Look("🌧️", "Freezing drizzle"),
        61 to Look("🌧️", "Light rain"),
        63 to Look("🌧️", "Rain"),
        65 to Look("🌧️", "Heavy rain"),
        66 to Look("🌧️", "Freezing rain"),
        67 to Look("🌧️", "Freezing rain"),
        71 to Look("🌨️", "Light snow"),
        73 to Look("🌨️", "Snow"),
        75 to Look("❄️", "Heavy snow"),
        77 to Look("🌨️", "Snow grains"),
        80 to Look("🌦️", "Showers"),
        81 to Look("🌧️", "Showers"),
        82 to Look("🌧️", "Heavy showers"),
        85 to Look("🌨️", "Snow showers"),
        86 to Look("🌨️", "Snow showers"),
        95 to Look("⛈️", "Thunderstorm"),
        96 to Look("⛈️", "Thunderstorm"),
        99 to Look("⛈️", "Thunderstorm")
    )

    private val UNKNOWN = Look("🌡️", "")

    fun lookFor(code: Int): Look
    {
        return LOOKS[code] ?: UNKNOWN
    }
}

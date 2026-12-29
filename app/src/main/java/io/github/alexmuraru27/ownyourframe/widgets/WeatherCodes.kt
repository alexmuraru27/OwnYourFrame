package io.github.alexmuraru27.ownyourframe.widgets

import io.github.alexmuraru27.ownyourframe.R

/** WMO weather codes as used by Open-Meteo, mapped to an icon and a short description. */
object WeatherCodes
{
    class Look(val icon: Int, val description: String)

    private val partlyCloudy = R.drawable.ic_weather_partly_cloudy
    private val fog = R.drawable.ic_weather_fog
    private val rain = R.drawable.ic_weather_rain
    private val snow = R.drawable.ic_weather_snow
    private val storm = R.drawable.ic_weather_storm

    private val LOOKS = mapOf(
        0 to Look(R.drawable.ic_brightness, "Clear"),
        1 to Look(partlyCloudy, "Mostly clear"),
        2 to Look(partlyCloudy, "Partly cloudy"),
        3 to Look(R.drawable.ic_weather_cloud, "Cloudy"),
        45 to Look(fog, "Fog"),
        48 to Look(fog, "Fog"),
        51 to Look(rain, "Drizzle"),
        53 to Look(rain, "Drizzle"),
        55 to Look(rain, "Drizzle"),
        56 to Look(rain, "Freezing drizzle"),
        57 to Look(rain, "Freezing drizzle"),
        61 to Look(rain, "Light rain"),
        63 to Look(rain, "Rain"),
        65 to Look(rain, "Heavy rain"),
        66 to Look(rain, "Freezing rain"),
        67 to Look(rain, "Freezing rain"),
        71 to Look(snow, "Light snow"),
        73 to Look(snow, "Snow"),
        75 to Look(snow, "Heavy snow"),
        77 to Look(snow, "Snow grains"),
        80 to Look(rain, "Showers"),
        81 to Look(rain, "Showers"),
        82 to Look(rain, "Heavy showers"),
        85 to Look(snow, "Snow showers"),
        86 to Look(snow, "Snow showers"),
        95 to Look(storm, "Thunderstorm"),
        96 to Look(storm, "Thunderstorm"),
        99 to Look(storm, "Thunderstorm")
    )

    private val UNKNOWN = Look(0, "")

    fun lookFor(code: Int): Look
    {
        return LOOKS[code] ?: UNKNOWN
    }
}

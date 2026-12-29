package io.github.alexmuraru27.ownyourframe.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetsTest
{
    @Test
    fun parsesCurrentWeather()
    {
        val json = """{"latitude":44.44,"current":{"time":"2026-12-30T00:00","temperature_2m":-3.4,"weather_code":71}}"""
        val parsed = WeatherService.parseCurrent(json)
        assertEquals(-3.4, parsed.first, 0.001)
        assertEquals(71, parsed.second)
    }

    @Test
    fun parsesCitySearchWithAndWithoutRegion()
    {
        val json = """{"results":[
            {"name":"Bucharest","latitude":44.43,"longitude":26.10,"country":"Romania","admin1":"Bucuresti","timezone":"Europe/Bucharest"},
            {"name":"Monaco","latitude":43.73,"longitude":7.42,"country":"Monaco"},
            {"name":"Bucharest","latitude":44.43,"longitude":26.10,"country":"Romania","admin1":"Bucharest"}
        ]}"""
        val places = WeatherService.parseSearch(json)
        assertEquals(3, places.size)
        assertEquals("Bucharest, Bucuresti, Romania", places[0].label)
        assertEquals(26.10, places[0].longitude, 0.001)
        assertEquals("Europe/Bucharest", places[0].timeZone)
        assertEquals("Monaco, Monaco", places[1].label)
        assertEquals("", places[1].timeZone)
        assertEquals("Bucharest, Romania", places[2].label)
    }

    @Test
    fun searchWithoutResultsIsEmpty()
    {
        assertTrue(WeatherService.parseSearch("""{"generationtime_ms":0.5}""").isEmpty())
    }

    @Test
    fun timeZoneLabelsAreReadable()
    {
        assertEquals("GMT+05:30", TimeZones.offset(19_800_000))
        assertEquals("GMT-03:00", TimeZones.offset(-10_800_000))
        assertEquals("GMT+00:00", TimeZones.offset(0))
        assertEquals("Buenos Aires · America/Argentina · GMT-03:00", TimeZones.label("America/Argentina/Buenos_Aires", 0L))
        val choices = TimeZones.choices(0L)
        assertTrue(choices.any { it.id == "Europe/Bucharest" })
        assertTrue(choices.none { it.id == "EST5EDT" || it.id.startsWith("Etc/") })
    }

    @Test
    fun placementStaysInsideTheContainer()
    {
        assertEquals(0f, WidgetPlacement.offset(0f, 1000, 200), 0.001f)
        assertEquals(800f, WidgetPlacement.offset(1f, 1000, 200), 0.001f)
        assertEquals(800f, WidgetPlacement.offset(5f, 1000, 200), 0.001f)
        assertEquals(0f, WidgetPlacement.offset(0.5f, 100, 200), 0.001f)
    }

    @Test
    fun fractionIsTheInverseOfOffset()
    {
        assertEquals(0.25f, WidgetPlacement.fraction(200f, 1000, 200), 0.001f)
        assertEquals(1f, WidgetPlacement.fraction(5000f, 1000, 200), 0.001f)
        assertEquals(0f, WidgetPlacement.fraction(-50f, 1000, 200), 0.001f)
        assertEquals(0f, WidgetPlacement.fraction(50f, 100, 200), 0.001f)
    }
}

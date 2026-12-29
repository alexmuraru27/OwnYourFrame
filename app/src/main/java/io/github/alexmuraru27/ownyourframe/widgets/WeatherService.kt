package io.github.alexmuraru27.ownyourframe.widgets

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import io.github.alexmuraru27.ownyourframe.AppSettings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Current weather from Open-Meteo (no account, no API key). This is the only outbound connection OwnYourFrame makes,
 * and only while weather is switched on: it sends just the chosen coordinates, at most every [MAX_AGE_MILLIS].
 */
class WeatherService(private val cache: SharedPreferences)
{
    class Reading(val temperature: Double, val weatherCode: Int, val fahrenheit: Boolean, val fetchedAt: Long)

    class Place(val label: String, val latitude: Double, val longitude: Double, val timeZone: String)

    private val network = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var fetching = false

    /** The last reading for the current location and unit, if it is recent enough to show. */
    fun current(settings: AppSettings): Reading?
    {
        if (!settings.weatherEnabled || cache.getString(KEY_FOR, null) != requestKey(settings))
        {
            return null
        }
        val fetchedAt = cache.getLong(KEY_FETCHED_AT, 0L)
        if (System.currentTimeMillis() - fetchedAt > SHOW_FOR_MILLIS)
        {
            return null
        }
        val temperature = cache.getString(KEY_TEMPERATURE, null)?.toDoubleOrNull() ?: return null
        return Reading(temperature, cache.getInt(KEY_CODE, 0), settings.weatherFahrenheit, fetchedAt)
    }

    /**
     * Fetches a new reading in the background when the cached one is missing or older than [MAX_AGE_MILLIS]. Without
     * a chosen location, the city of the frame's time zone is looked up and saved first.
     */
    fun refreshIfStale(settings: AppSettings, onUpdated: () -> Unit)
    {
        if (!settings.weatherEnabled || fetching)
        {
            return
        }
        val age = System.currentTimeMillis() - cache.getLong(KEY_FETCHED_AT, 0L)
        val upToDate = cache.getString(KEY_FOR, null) == requestKey(settings) && age < MAX_AGE_MILLIS
        if (settings.weatherPlace.isNotEmpty() && upToDate)
        {
            return
        }
        fetching = true
        network.execute {
            try
            {
                if (settings.weatherPlace.isEmpty())
                {
                    val place = placeForTimeZone(TimeZone.getDefault().id) ?: return@execute
                    settings.weatherPlace = place.label
                    settings.weatherLatitude = place.latitude
                    settings.weatherLongitude = place.longitude
                }
                fetchCurrent(settings)
                mainHandler.post(onUpdated)
            }
            catch (e: Exception)
            {
                // Offline or blocked at the router: keep showing the cached reading while it is recent enough.
            }
            finally
            {
                fetching = false
            }
        }
    }

    /** City search for the location picker. [onResult] runs on the main thread; null means the search failed. */
    fun search(query: String, onResult: (List<Place>?) -> Unit)
    {
        network.execute {
            val places = try
            {
                parseSearch(get(searchUrl(query)))
            }
            catch (e: Exception)
            {
                null
            }
            mainHandler.post { onResult(places) }
        }
    }

    /** Runs on the network thread. */
    private fun fetchCurrent(settings: AppSettings)
    {
        val key = requestKey(settings)
        var url = "https://api.open-meteo.com/v1/forecast?latitude=${settings.weatherLatitude}" +
            "&longitude=${settings.weatherLongitude}&current=temperature_2m,weather_code&timezone=auto"
        if (settings.weatherFahrenheit)
        {
            url += "&temperature_unit=fahrenheit"
        }
        val parsed = parseCurrent(get(url))
        cache.edit()
            .putString(KEY_FOR, key)
            .putString(KEY_TEMPERATURE, parsed.first.toString())
            .putInt(KEY_CODE, parsed.second)
            .putLong(KEY_FETCHED_AT, System.currentTimeMillis())
            .apply()
    }

    /**
     * Runs on the network thread. The frame cannot geolocate (no GPS, no network location), so the default location
     * is the city its time zone is named after: Europe/Athens gives Athens.
     */
    private fun placeForTimeZone(zone: String): Place?
    {
        if (!zone.contains('/'))
        {
            return null
        }
        val city = zone.substringAfterLast('/').replace('_', ' ')
        val places = parseSearch(get(searchUrl(city)))
        return places.firstOrNull { it.timeZone == zone } ?: places.firstOrNull()
    }

    private fun searchUrl(query: String): String
    {
        val name = URLEncoder.encode(query, "UTF-8")
        return "https://geocoding-api.open-meteo.com/v1/search?name=$name&count=8&language=en&format=json"
    }

    private fun requestKey(settings: AppSettings): String
    {
        return "${settings.weatherLatitude},${settings.weatherLongitude},${settings.weatherFahrenheit}"
    }

    private fun get(url: String): String
    {
        val connection = URL(url).openConnection() as HttpURLConnection
        try
        {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", "OwnYourFrame")
            if (connection.responseCode != 200)
            {
                throw IllegalStateException("HTTP ${connection.responseCode}")
            }
            return connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        finally
        {
            connection.disconnect()
        }
    }

    companion object
    {
        const val MAX_AGE_MILLIS = 30L * 60L * 1000L
        private const val SHOW_FOR_MILLIS = 3L * 60L * 60L * 1000L
        private const val TIMEOUT_MILLIS = 10_000
        private const val KEY_FOR = "for"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_CODE = "code"
        private const val KEY_FETCHED_AT = "fetched_at"

        /** Temperature and WMO weather code from an Open-Meteo forecast response. */
        fun parseCurrent(json: String): Pair<Double, Int>
        {
            val current = JSONObject(json).getJSONObject("current")
            return Pair(current.getDouble("temperature_2m"), current.getInt("weather_code"))
        }

        fun parseSearch(json: String): List<Place>
        {
            val root = JSONObject(json)
            val results = root.optJSONArray("results") ?: return emptyList()
            val places = ArrayList<Place>()
            for (index in 0 until results.length())
            {
                val item = results.getJSONObject(index)
                val parts = ArrayList<String>()
                parts.add(item.getString("name"))
                val region = item.optString("admin1")
                if (region.isNotEmpty() && region != parts[0])
                {
                    parts.add(region)
                }
                val country = item.optString("country")
                if (country.isNotEmpty())
                {
                    parts.add(country)
                }
                places.add(Place(parts.joinToString(", "), item.getDouble("latitude"), item.getDouble("longitude"), item.optString("timezone")))
            }
            return places
        }
    }
}

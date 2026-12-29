package io.github.alexmuraru27.ownyourframe.settings

import android.app.Activity
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.widgets.TimeZones
import io.github.alexmuraru27.ownyourframe.widgets.WeatherService
import io.github.alexmuraru27.ownyourframe.widgets.WidgetVariant
import java.util.TimeZone
import kotlin.math.roundToInt

/** The Widgets settings page: clock, date and weather shown over the slideshow. */
class WidgetsPage(
    private val activity: Activity,
    private val app: OwnYourFrameApp,
    private val onSummaryChanged: (String) -> Unit
)
{
    private val settings = app.settings
    private val options = activity.findViewById<View>(R.id.widget_options)
    private val weatherOptions = activity.findViewById<View>(R.id.weather_options)
    private val zoneButton = activity.findViewById<Button>(R.id.widget_time_zone)
    private val locationButton = activity.findViewById<Button>(R.id.weather_location)

    init
    {
        bindSwitch(R.id.widget_enabled, settings.widgetEnabled) { settings.widgetEnabled = it }
        bindSwitch(R.id.widget_show_time, settings.widgetShowTime) { settings.widgetShowTime = it }
        bindSwitch(R.id.widget_show_date, settings.widgetShowDate) { settings.widgetShowDate = it }
        bindSwitch(R.id.weather_enabled, settings.weatherEnabled) { settings.weatherEnabled = it }

        val variants = WidgetVariant.values()
        bindSpinner(R.id.widget_variant, variants.map { activity.getString(it.labelRes) }, variants.indexOf(WidgetVariant.from(settings.widgetVariant))) {
            settings.widgetVariant = variants[it].id
        }

        val units = listOf(activity.getString(R.string.weather_unit_celsius), activity.getString(R.string.weather_unit_fahrenheit))
        var unitIndex = 0
        if (settings.weatherFahrenheit)
        {
            unitIndex = 1
        }
        bindSpinner(R.id.weather_unit, units, unitIndex) { settings.weatherFahrenheit = it == 1 }

        zoneButton.setOnClickListener { askForTimeZone() }
        locationButton.setOnClickListener { askForCity() }
        refresh()
    }

    private fun refresh()
    {
        options.visibility = visibleIf(settings.widgetEnabled)
        weatherOptions.visibility = visibleIf(settings.weatherEnabled)
        zoneButton.text = zoneLabel()
        if (settings.weatherPlace.isEmpty())
        {
            locationButton.setText(R.string.weather_choose_location)
        }
        else
        {
            locationButton.text = settings.weatherPlace
        }
        onSummaryChanged(summary())
    }

    private fun zoneLabel(): String
    {
        if (settings.widgetTimeZone.isEmpty())
        {
            return activity.getString(R.string.widget_time_zone_frame, TimeZone.getDefault().id)
        }
        return TimeZones.label(settings.widgetTimeZone, System.currentTimeMillis())
    }

    private fun summary(): String
    {
        if (!settings.widgetEnabled)
        {
            return activity.getString(R.string.widgets_summary_off)
        }
        val parts = ArrayList<String>()
        parts.add(activity.getString(WidgetVariant.from(settings.widgetVariant).labelRes))
        if (settings.widgetShowTime)
        {
            parts.add(activity.getString(R.string.widget_show_time).lowercase())
        }
        if (settings.widgetShowDate)
        {
            parts.add(activity.getString(R.string.widget_show_date).lowercase())
        }
        if (settings.weatherEnabled && settings.weatherPlace.isEmpty())
        {
            parts.add(activity.getString(R.string.widgets_summary_no_place))
        }
        else if (settings.weatherEnabled)
        {
            parts.add(activity.getString(R.string.widgets_summary_weather, settings.weatherPlace.substringBefore(',')))
        }
        return parts.joinToString(" · ")
    }

    /** A search box over the list of zones: typing a city, region or "GMT+02" narrows it down. */
    private fun askForTimeZone()
    {
        val choices = ArrayList<TimeZones.Choice>()
        choices.add(TimeZones.Choice("", activity.getString(R.string.widget_time_zone_frame, TimeZone.getDefault().id)))
        choices.addAll(TimeZones.choices(System.currentTimeMillis()))
        val adapter = ArrayAdapter(activity, android.R.layout.simple_list_item_1, choices)

        val search = EditText(activity)
        search.setHint(R.string.widget_time_zone_search)
        search.setSingleLine()
        search.addTextChangedListener(object : TextWatcher
        {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int)
            {
            }

            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int)
            {
            }

            override fun afterTextChanged(text: Editable?)
            {
                adapter.filter.filter(text)
            }
        })
        val list = ListView(activity)
        list.adapter = adapter

        val padding = dp(20)
        val content = LinearLayout(activity)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(padding, 0, padding, 0)
        content.addView(search, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        content.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)))

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.widget_time_zone)
            .setView(content)
            .setNegativeButton(R.string.credentials_cancel, null)
            .show()
        list.setOnItemClickListener { _, _, position, _ ->
            val choice = adapter.getItem(position) ?: return@setOnItemClickListener
            settings.widgetTimeZone = choice.id
            dialog.dismiss()
            refresh()
        }
    }

    private fun askForCity()
    {
        val input = EditText(activity)
        input.setHint(R.string.weather_search_hint)
        input.setSingleLine()
        AlertDialog.Builder(activity)
            .setTitle(R.string.weather_search_title)
            .setView(input)
            .setPositiveButton(R.string.weather_search) { _, _ ->
                val query = input.text.toString().trim()
                if (query.isNotEmpty())
                {
                    app.weather.search(query) { places -> showCityChoices(places) }
                }
            }
            .setNegativeButton(R.string.credentials_cancel, null)
            .show()
    }

    private fun showCityChoices(places: List<WeatherService.Place>?)
    {
        if (activity.isFinishing)
        {
            return
        }
        if (places == null)
        {
            Toast.makeText(activity, R.string.weather_search_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (places.isEmpty())
        {
            Toast.makeText(activity, R.string.weather_search_empty, Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.weather_search_title)
            .setItems(places.map { it.label }.toTypedArray()) { _, index ->
                val place = places[index]
                settings.weatherPlace = place.label
                settings.weatherLatitude = place.latitude
                settings.weatherLongitude = place.longitude
                refresh()
            }
            .show()
    }

    private fun bindSwitch(id: Int, checked: Boolean, save: (Boolean) -> Unit)
    {
        val view = activity.findViewById<Switch>(id)
        view.isChecked = checked
        view.setOnCheckedChangeListener { _, isChecked ->
            save(isChecked)
            refresh()
        }
    }

    private fun bindSpinner(id: Int, labels: List<String>, selected: Int, save: (Int) -> Unit)
    {
        val spinner = activity.findViewById<Spinner>(id)
        spinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, labels)
        spinner.setSelection(selected.coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener
        {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long)
            {
                save(position)
                refresh()
            }

            override fun onNothingSelected(parent: AdapterView<*>?)
            {
            }
        }
    }

    private fun visibleIf(condition: Boolean): Int
    {
        if (condition)
        {
            return View.VISIBLE
        }
        return View.GONE
    }

    private fun dp(value: Int): Int
    {
        return (value * activity.resources.displayMetrics.density).roundToInt()
    }
}

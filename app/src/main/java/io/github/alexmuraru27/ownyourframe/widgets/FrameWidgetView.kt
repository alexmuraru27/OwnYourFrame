package io.github.alexmuraru27.ownyourframe.widgets

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import io.github.alexmuraru27.ownyourframe.AppSettings
import io.github.alexmuraru27.ownyourframe.R
import kotlin.math.max
import kotlin.math.roundToInt

/** The look of the combined clock, calendar and weather widget. */
enum class WidgetVariant(
    val id: String,
    val labelRes: Int,
    val horizontal: Boolean,
    val timeSp: Float,
    val dateSp: Float,
    val weatherSp: Float,
    val datePattern: String,
    val card: Boolean
)
{
    CLASSIC("classic", R.string.widget_variant_classic, false, 64f, 20f, 20f, "EEEE, d MMMM", false),
    CARD("card", R.string.widget_variant_card, false, 56f, 18f, 18f, "EEEE, d MMMM", true),
    COMPACT("compact", R.string.widget_variant_compact, true, 26f, 18f, 18f, "EEE d MMM", true),
    BIG_CLOCK("big-clock", R.string.widget_variant_big_clock, false, 112f, 22f, 22f, "EEEE d MMMM", false);

    companion object
    {
        fun from(id: String): WidgetVariant
        {
            return values().firstOrNull { it.id == id } ?: CLASSIC
        }
    }
}

/** Keeps the widget fully on screen: positions are fractions of the space left around it. */
object WidgetPlacement
{
    /** Distance between the widget and the screen edges, in pixels. */
    const val SCREEN_MARGIN_PX = 32

    fun offset(fraction: Float, containerSize: Int, widgetSize: Int): Float
    {
        return fraction.coerceIn(0f, 1f) * max(0, containerSize - widgetSize)
    }

    fun fraction(offset: Float, containerSize: Int, widgetSize: Int): Float
    {
        val room = containerSize - widgetSize
        if (room <= 0)
        {
            return 0f
        }
        return (offset / room).coerceIn(0f, 1f)
    }

    /** Moves [widget] to the given fractions of the free space inside [container], [SCREEN_MARGIN_PX] from the edges. */
    fun place(widget: View, container: View, fractionX: Float, fractionY: Float)
    {
        val areaWidth = container.width - 2 * SCREEN_MARGIN_PX
        val areaHeight = container.height - 2 * SCREEN_MARGIN_PX
        widget.translationX = SCREEN_MARGIN_PX + offset(fractionX, areaWidth, widget.width)
        widget.translationY = SCREEN_MARGIN_PX + offset(fractionY, areaHeight, widget.height)
    }
}

/** Clock, date and weather in one block, styled by [WidgetVariant]. Time and date update by themselves. */
class FrameWidgetView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs)
{
    private val timeView = TextClock(context)
    private val dateView = TextClock(context)
    private val weatherView = TextView(context)

    init
    {
        timeView.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        timeView.format24Hour = "HH:mm"
        timeView.format12Hour = "h:mm"
        for (view in listOf(timeView, dateView, weatherView))
        {
            view.setTextColor(Color.WHITE)
            view.includeFontPadding = false
            addView(view)
        }
    }

    fun bind(settings: AppSettings, reading: WeatherService.Reading?)
    {
        val variant = WidgetVariant.from(settings.widgetVariant)
        orientation = if (variant.horizontal) HORIZONTAL else VERTICAL
        gravity = Gravity.CENTER_VERTICAL

        var zone: String? = null
        if (settings.widgetTimeZone.isNotEmpty())
        {
            zone = settings.widgetTimeZone
        }
        timeView.timeZone = zone
        dateView.timeZone = zone
        dateView.format24Hour = variant.datePattern
        dateView.format12Hour = variant.datePattern

        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, variant.timeSp)
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, variant.dateSp)
        weatherView.setTextSize(TypedValue.COMPLEX_UNIT_SP, variant.weatherSp)
        timeView.visibility = visibleIf(settings.widgetShowTime)
        dateView.visibility = visibleIf(settings.widgetShowDate)
        weatherView.visibility = visibleIf(reading != null)
        if (reading != null)
        {
            bindWeather(reading, settings.weatherPlace)
        }

        styleBlock(variant)
    }

    private fun bindWeather(reading: WeatherService.Reading, place: String)
    {
        val look = WeatherCodes.lookFor(reading.weatherCode)
        var unit = "°C"
        if (reading.fahrenheit)
        {
            unit = "°F"
        }
        val city = place.substringBefore(',')
        val temperature = "${reading.temperature.roundToInt()}$unit"
        val condition = "$temperature ${look.description}".trimEnd()
        weatherView.text = "$condition · $city"
        val icon = if (look.icon != 0) context.getDrawable(look.icon) else null
        val size = weatherView.textSize.roundToInt()
        icon?.setBounds(0, 0, size, size)
        weatherView.compoundDrawablePadding = dp(6)
        weatherView.setCompoundDrawablesRelative(icon, null, null, null)
    }

    private fun styleBlock(variant: WidgetVariant)
    {
        val spacing = dp(if (variant.horizontal) 16 else 4)
        for (index in 1 until childCount)
        {
            val params = getChildAt(index).layoutParams as LayoutParams
            params.marginStart = 0
            params.topMargin = 0
            if (variant.horizontal)
            {
                params.marginStart = spacing
            }
            else
            {
                params.topMargin = spacing
            }
            getChildAt(index).layoutParams = params
        }

        if (variant.card)
        {
            val background = GradientDrawable()
            background.setColor(CARD_COLOR)
            background.cornerRadius = dp(if (variant.horizontal) 32 else 20).toFloat()
            setBackground(background)
            setPadding(dp(24), dp(14), dp(24), dp(16))
            setShadow(false)
        }
        else
        {
            background = null
            setPadding(0, 0, 0, 0)
            setShadow(true)
        }
    }

    /** Text over a bare photo gets a soft shadow so it stays readable on bright pictures. */
    private fun setShadow(enabled: Boolean)
    {
        for (view in listOf(timeView, dateView, weatherView))
        {
            if (enabled)
            {
                view.setShadowLayer(dp(6).toFloat(), 0f, dp(1).toFloat(), SHADOW_COLOR)
            }
            else
            {
                view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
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
        return (value * resources.displayMetrics.density).roundToInt()
    }

    companion object
    {
        private val CARD_COLOR = Color.argb(170, 16, 19, 22)
        private val SHADOW_COLOR = Color.argb(200, 0, 0, 0)
    }
}

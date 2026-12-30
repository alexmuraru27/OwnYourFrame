package io.github.alexmuraru27.ownyourframe.display

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import java.time.LocalTime
import java.time.ZonedDateTime

/** The frame's system brightness. Changing it needs the "Modify system settings" permission. */
object Brightness
{
    const val MIN = 10
    const val MAX = 255

    fun canChange(context: Context): Boolean
    {
        return Settings.System.canWrite(context)
    }

    fun current(context: Context): Int
    {
        return Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, MAX)
    }

    fun set(context: Context, value: Int)
    {
        if (!canChange(context))
        {
            return
        }
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(MIN, MAX))
    }
}

/**
 * Turns the screen off at the sleep time and on at the wake time. Android 11 only lets an app switch the
 * screen off through a device admin's "lock now"; the frame has no lock screen, so waking shows the frame directly.
 */
object SleepSchedule
{
    const val ACTION_SLEEP = "io.github.alexmuraru27.ownyourframe.action.SLEEP"
    const val ACTION_WAKE = "io.github.alexmuraru27.ownyourframe.action.WAKE"

    fun adminComponent(context: Context): ComponentName
    {
        return ComponentName(context, SleepAdminReceiver::class.java)
    }

    fun isAdminActive(context: Context): Boolean
    {
        return devicePolicy(context).isAdminActive(adminComponent(context))
    }

    /** Gives up the device-admin permission, so OwnYourFrame can be uninstalled normally. */
    fun removeAdmin(context: Context)
    {
        if (isAdminActive(context))
        {
            devicePolicy(context).removeActiveAdmin(adminComponent(context))
        }
    }

    fun lockNow(context: Context)
    {
        if (isAdminActive(context))
        {
            devicePolicy(context).lockNow()
        }
    }

    /** A short wake lock that turns the screen on; the frame's "never" screen timeout keeps it on afterwards. */
    @Suppress("DEPRECATION")
    fun wakeScreen(context: Context)
    {
        val power = context.getSystemService(PowerManager::class.java)
        val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE
        power.newWakeLock(flags, "OwnYourFrame:wake").acquire(WAKE_HOLD_MILLIS)
    }

    /**
     * After Android's clock was set (by the network or by hand): sleeps or wakes the screen to match the new time.
     * Not used at boot, where the frame's reset clock would put it to sleep at the wrong moment.
     */
    fun matchClock(context: Context)
    {
        val settings = OwnYourFrameApp.from(context).settings
        if (!settings.sleepEnabled || !isAdminActive(context))
        {
            return
        }
        if (isSleepTime(LocalTime.now(), settings.sleepAtMinute, settings.wakeAtMinute))
        {
            lockNow(context)
        }
        else
        {
            wakeScreen(context)
        }
    }

    /** Arms the next sleep and wake alarms, or cancels them when sleep mode is off. */
    fun apply(context: Context)
    {
        val settings = OwnYourFrameApp.from(context).settings
        val alarms = context.getSystemService(AlarmManager::class.java)
        val sleep = alarmIntent(context, ACTION_SLEEP)
        val wake = alarmIntent(context, ACTION_WAKE)
        alarms.cancel(sleep)
        alarms.cancel(wake)
        if (!settings.sleepEnabled || !isAdminActive(context))
        {
            return
        }
        val now = ZonedDateTime.now()
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, epochMillis(nextOccurrence(now, settings.sleepAtMinute)), sleep)
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, epochMillis(nextOccurrence(now, settings.wakeAtMinute)), wake)
    }

    /** The next time after [now] that the clock shows [minuteOfDay]. */
    fun nextOccurrence(now: ZonedDateTime, minuteOfDay: Int): ZonedDateTime
    {
        val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        if (today.isAfter(now))
        {
            return today
        }
        return now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /** True when [time] is within the sleep hours, which may run past midnight (e.g. 22:00–07:00). */
    fun isSleepTime(time: LocalTime, sleepAtMinute: Int, wakeAtMinute: Int): Boolean
    {
        val minute = time.hour * 60 + time.minute
        if (sleepAtMinute == wakeAtMinute)
        {
            return false
        }
        if (sleepAtMinute < wakeAtMinute)
        {
            return minute >= sleepAtMinute && minute < wakeAtMinute
        }
        return minute >= sleepAtMinute || minute < wakeAtMinute
    }

    fun formatMinute(minuteOfDay: Int): String
    {
        return String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)
    }

    private fun epochMillis(time: ZonedDateTime): Long
    {
        return time.toInstant().toEpochMilli()
    }

    private fun alarmIntent(context: Context, action: String): PendingIntent
    {
        val intent = Intent(context, SleepScheduleReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun devicePolicy(context: Context): DevicePolicyManager
    {
        return context.getSystemService(DevicePolicyManager::class.java)
    }

    private const val WAKE_HOLD_MILLIS = 10_000L
}

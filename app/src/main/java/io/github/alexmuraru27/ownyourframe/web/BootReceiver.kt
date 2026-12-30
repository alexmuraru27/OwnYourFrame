package io.github.alexmuraru27.ownyourframe.web

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.alexmuraru27.ownyourframe.display.SleepSchedule

/**
 * After boot or an app update: starts the web server when enabled and re-arms sleep mode. After the clock or time
 * zone was set (by the network or by hand): re-arms sleep mode and sleeps or wakes the screen to match the new time.
 */
class BootReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED)
        {
            WebServerService.sync(context)
        }
        SleepSchedule.apply(context)
        if (intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED)
        {
            SleepSchedule.matchClock(context)
        }
    }
}

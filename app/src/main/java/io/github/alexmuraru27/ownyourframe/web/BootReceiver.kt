package io.github.alexmuraru27.ownyourframe.web

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.alexmuraru27.ownyourframe.display.SleepSchedule

/**
 * After boot or an app update: starts the web server when enabled and re-arms sleep mode. After a clock or time
 * zone change: re-arms sleep mode. Never opens OwnYourFrame's UI over Frameo.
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
    }
}

package io.github.alexmuraru27.ownyourframe.web

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the web server after boot or an app update when it is enabled. Never opens OwnYourFrame's UI over Frameo. */
class BootReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED)
        {
            WebServerService.sync(context)
        }
    }
}

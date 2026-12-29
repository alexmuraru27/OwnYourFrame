package io.github.alexmuraru27.ownyourframe

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object Navigation
{
    fun openAndroidSettings(activity: Activity)
    {
        open(activity, Intent(Settings.ACTION_SETTINGS), null)
    }

    fun openDeveloperOptions(activity: Activity, fallbackMessage: String)
    {
        open(activity, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), fallbackMessage)
    }

    /** Opens the Wi-Fi panel; falls back to the full Wi-Fi settings screen. */
    fun openWifi(activity: Activity)
    {
        try
        {
            activity.startActivity(Intent(Settings.Panel.ACTION_WIFI))
        }
        catch (e: ActivityNotFoundException)
        {
            open(activity, Intent(Settings.ACTION_WIFI_SETTINGS), null)
        }
    }

    fun open(activity: Activity, intent: Intent, failureMessage: String?)
    {
        try
        {
            activity.startActivity(intent)
        }
        catch (e: ActivityNotFoundException)
        {
            if (failureMessage != null)
            {
                Toast.makeText(activity, failureMessage, Toast.LENGTH_LONG).show()
            }
        }
    }
}

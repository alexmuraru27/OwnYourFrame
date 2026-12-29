package io.github.alexmuraru27.ownyourframe

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object Navigation
{
    private const val FRAMEO_PACKAGE = "net.frameo.frame"

    /** OwnYourFrame is the Home app, so Frameo is opened through its own Home screen activity. */
    fun exitToFrameo(activity: Activity)
    {
        open(activity, frameoIntent(), null)
    }

    /** False once Frameo is disabled or removed; the Maintenance button is hidden then. */
    fun canOpenFrameo(activity: Activity): Boolean
    {
        return frameoIntent().resolveActivity(activity.packageManager) != null
    }

    private fun frameoIntent(): Intent
    {
        val intent = Intent(Intent.ACTION_MAIN)
        intent.addCategory(Intent.CATEGORY_HOME)
        intent.setPackage(FRAMEO_PACKAGE)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent
    }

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

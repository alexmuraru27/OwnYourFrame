package io.github.alexmuraru27.ownyourframe.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp

/**
 * Called by `tools/uninstall.ps1` over ADB (DUMP permission: shell and system only). Android refuses to uninstall an
 * app that is an active device admin, so sleep mode is turned off and the admin permission given up first.
 */
class PrepareUninstallReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        OwnYourFrameApp.from(context).settings.sleepEnabled = false
        SleepSchedule.apply(context)
        SleepSchedule.removeAdmin(context)
        Log.i(TAG, "Ready to uninstall: sleep mode off, device admin removed.")
    }

    companion object
    {
        private const val TAG = "OwnYourFrame"
    }
}

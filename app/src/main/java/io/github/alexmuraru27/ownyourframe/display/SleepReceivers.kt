package io.github.alexmuraru27.ownyourframe.display

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/** Device admin used only for "lock now" (screen off) by sleep mode. */
class SleepAdminReceiver : DeviceAdminReceiver()

/** Fires at the sleep and wake times, then arms the next ones. */
class SleepScheduleReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        when (intent.action)
        {
            SleepSchedule.ACTION_SLEEP -> SleepSchedule.lockNow(context)
            SleepSchedule.ACTION_WAKE -> wakeScreen(context)
        }
        SleepSchedule.apply(context)
    }

    /** A short wake lock that turns the screen on; the frame's "never" screen timeout keeps it on afterwards. */
    @Suppress("DEPRECATION")
    private fun wakeScreen(context: Context)
    {
        val power = context.getSystemService(PowerManager::class.java)
        val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE
        power.newWakeLock(flags, "OwnYourFrame:wake").acquire(WAKE_HOLD_MILLIS)
    }

    companion object
    {
        private const val WAKE_HOLD_MILLIS = 10_000L
    }
}

package io.github.alexmuraru27.ownyourframe.display

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import java.time.LocalTime

/** Device admin used only for "lock now" (screen off) by sleep mode. */
class SleepAdminReceiver : DeviceAdminReceiver()

/** Fires at the sleep and wake times, then arms the next ones. */
class SleepScheduleReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        // The frame boots with a wrong clock until it gets network time; when the clock then jumps, alarms armed
        // for the wrong day fire at once. So act only when the clock really is in, or out of, the sleep hours.
        val settings = OwnYourFrameApp.from(context).settings
        val sleepTime = SleepSchedule.isSleepTime(LocalTime.now(), settings.sleepAtMinute, settings.wakeAtMinute)
        if (intent.action == SleepSchedule.ACTION_SLEEP && sleepTime)
        {
            SleepSchedule.lockNow(context)
        }
        if (intent.action == SleepSchedule.ACTION_WAKE && !sleepTime)
        {
            SleepSchedule.wakeScreen(context)
        }
        SleepSchedule.apply(context)
    }
}

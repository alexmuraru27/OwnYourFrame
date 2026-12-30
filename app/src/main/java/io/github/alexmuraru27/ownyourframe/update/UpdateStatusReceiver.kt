package io.github.alexmuraru27.ownyourframe.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

/** Android's answer to an update from [SelfUpdater]: shows its confirmation screen, or logs why it failed. */
class UpdateStatusReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION)
        {
            // Android 11 always asks someone at the frame to confirm an app update.
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(confirm)
            return
        }
        if (status != PackageInstaller.STATUS_SUCCESS)
        {
            Log.w(TAG, "Update not installed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        }
    }

    companion object
    {
        private const val TAG = "OwnYourFrame"
    }
}

package io.github.alexmuraru27.ownyourframe.web

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp

/**
 * Sets the initial web login during installation (`tools/install.ps1`, over ADB) and turns the web server on.
 * Only callers holding the DUMP permission (the ADB shell and the system) can reach it. Never overwrites a login
 * that already exists.
 */
class ProvisionReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        val app = OwnYourFrameApp.from(context)
        val username = intent.getStringExtra("username")?.trim() ?: ""
        val password = intent.getStringExtra("password") ?: ""
        val keepExisting = app.credentials.isSet
        if (!keepExisting && !CredentialStore.isValid(username, password))
        {
            Log.w(TAG, "Rejected default web login: invalid username or password length.")
            return
        }

        val pending = goAsync()
        app.io.execute {
            if (keepExisting)
            {
                Log.i(TAG, "Web login already set; keeping it. Web server enabled.")
            }
            else
            {
                app.changeCredentials(username, password)
                Log.i(TAG, "Default web login set for '$username'; web server enabled.")
            }
            app.settings.webServerEnabled = true
            WebServerService.sync(context)
            pending.finish()
        }
    }

    companion object
    {
        private const val TAG = "OwnYourFrame"
    }
}

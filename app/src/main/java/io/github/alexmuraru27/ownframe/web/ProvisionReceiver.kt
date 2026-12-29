package io.github.alexmuraru27.ownframe.web

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.alexmuraru27.ownframe.OwnFrameApp

/**
 * Sets the initial web login during installation (`tools/install.ps1`, over ADB). Only callers holding the
 * DUMP permission (the ADB shell and the system) can reach it. Never overwrites a login that already exists.
 */
class ProvisionReceiver : BroadcastReceiver()
{
    override fun onReceive(context: Context, intent: Intent)
    {
        val app = OwnFrameApp.from(context)
        val username = intent.getStringExtra("username")?.trim() ?: ""
        val password = intent.getStringExtra("password") ?: ""
        if (app.credentials.isSet)
        {
            Log.i(TAG, "Web login already set; keeping it.")
            return
        }
        if (!CredentialStore.isValid(username, password))
        {
            Log.w(TAG, "Rejected default web login: invalid username or password length.")
            return
        }

        val pending = goAsync()
        app.io.execute {
            app.changeCredentials(username, password)
            app.settings.webServerEnabled = true
            WebServerService.sync(context)
            Log.i(TAG, "Default web login set for '$username'; web server enabled.")
            pending.finish()
        }
    }

    companion object
    {
        private const val TAG = "OwnFrame"
    }
}

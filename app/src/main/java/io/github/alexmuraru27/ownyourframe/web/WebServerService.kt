package io.github.alexmuraru27.ownyourframe.web

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.settings.SettingsActivity

/**
 * Keeps the local web server running while Frameo is on screen. The server listens only while Wi-Fi is
 * connected, bound to the Wi-Fi address, and is restarted when that address changes.
 */
class WebServerService : Service()
{
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var connectivity: ConnectivityManager
    private var server: HttpServer? = null
    private var boundAddress: WifiAddress? = null
    private var wifiNetwork: Network? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback()
    {
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties)
        {
            val address = WifiAddress.from(linkProperties)
            handler.post { onWifiChanged(network, address) }
        }

        override fun onLost(network: Network)
        {
            handler.post {
                if (network == wifiNetwork)
                {
                    onWifiChanged(null, null)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder?
    {
        return null
    }

    override fun onCreate()
    {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.web_status_waiting)))
        ServerStatus.update(ServerStatus.State.WAITING_FOR_WIFI, null, null)

        connectivity = getSystemService(ConnectivityManager::class.java)
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(request, networkCallback)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int
    {
        if (!shouldRun(this))
        {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy()
    {
        connectivity.unregisterNetworkCallback(networkCallback)
        stopServer()
        ServerStatus.update(ServerStatus.State.STOPPED, null, null)
        super.onDestroy()
    }

    private fun onWifiChanged(network: Network?, address: WifiAddress?)
    {
        if (address == boundAddress && server != null)
        {
            return
        }
        stopServer()
        wifiNetwork = network
        if (address == null)
        {
            ServerStatus.update(ServerStatus.State.WAITING_FOR_WIFI, null, null)
            updateNotification(getString(R.string.web_status_waiting))
            return
        }
        if (address.prefixLength < LocalSubnet.MIN_PREFIX)
        {
            ServerStatus.update(ServerStatus.State.ERROR, null, "Unsupported network prefix /${address.prefixLength}")
            return
        }
        startServer(address)
    }

    private fun startServer(address: WifiAddress)
    {
        val url = address.url(WebApp.PORT)
        val webApp = WebApp(OwnYourFrameApp.from(this), assets, address.hostAddress, WebApp.PORT)
        val listener = object : HttpServer.Listener
        {
            override fun onStarted()
            {
                ServerStatus.update(ServerStatus.State.RUNNING, url, null)
                handler.post { updateNotification(url) }
            }

            override fun onFailed(error: Exception)
            {
                ServerStatus.update(ServerStatus.State.ERROR, null, error.message ?: error.javaClass.simpleName)
            }
        }
        val newServer = HttpServer(address.address, WebApp.PORT, address.subnet(), webApp, listener)
        server = newServer
        boundAddress = address
        newServer.start()
    }

    private fun stopServer()
    {
        server?.stop()
        server = null
        boundAddress = null
    }

    private fun createNotificationChannel()
    {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification
    {
        val openSettings = PendingIntent.getActivity(
            this,
            0,
            Intent(this, SettingsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openSettings)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String)
    {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object
    {
        private const val CHANNEL_ID = "web_server"
        private const val NOTIFICATION_ID = 1

        fun shouldRun(context: Context): Boolean
        {
            val app = OwnYourFrameApp.from(context)
            return app.settings.webServerEnabled && app.credentials.isSet
        }

        /** Starts or stops the service to match the current settings. */
        fun sync(context: Context)
        {
            val intent = Intent(context, WebServerService::class.java)
            if (shouldRun(context))
            {
                context.startForegroundService(intent)
            }
            else
            {
                context.stopService(intent)
            }
        }
    }
}

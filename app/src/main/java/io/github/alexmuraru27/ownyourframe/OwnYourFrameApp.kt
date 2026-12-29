package io.github.alexmuraru27.ownyourframe

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import io.github.alexmuraru27.ownyourframe.display.SleepSchedule
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.web.CredentialStore
import io.github.alexmuraru27.ownyourframe.web.LoginThrottle
import io.github.alexmuraru27.ownyourframe.web.SessionManager
import io.github.alexmuraru27.ownyourframe.web.Thumbnails
import io.github.alexmuraru27.ownyourframe.widgets.WeatherService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class OwnYourFrameApp : Application()
{
    lateinit var settings: AppSettings
        private set
    lateinit var library: PhotoLibrary
        private set
    lateinit var credentials: CredentialStore
        private set
    lateinit var thumbnails: Thumbnails
        private set
    lateinit var weather: WeatherService
        private set
    val sessions = SessionManager()
    val loginThrottle = LoginThrottle()

    /** Single background thread for SD-card scans and other short disk work. */
    val io: ExecutorService = Executors.newSingleThreadExecutor()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val periodicCardCheck = object : Runnable
    {
        override fun run()
        {
            io.execute { library.refreshIfChanged() }
            mainHandler.postDelayed(this, CARD_CHECK_INTERVAL_MILLIS)
        }
    }

    override fun onCreate()
    {
        super.onCreate()
        settings = AppSettings(getSharedPreferences("settings", MODE_PRIVATE))
        library = PhotoLibrary(this)
        credentials = CredentialStore(getSharedPreferences("credentials", MODE_PRIVATE))
        thumbnails = Thumbnails(cacheDir)
        weather = WeatherService(getSharedPreferences("weather_cache", MODE_PRIVATE))
        registerCardReceiver()
        io.execute { library.refresh() }
        mainHandler.postDelayed(periodicCardCheck, CARD_CHECK_INTERVAL_MILLIS)
        SleepSchedule.apply(this)
    }

    /** Saves new web credentials and logs out every open web session. */
    fun changeCredentials(username: String, password: String)
    {
        credentials.set(username, password)
        sessions.invalidateAll()
        loginThrottle.reset()
    }

    private fun registerCardReceiver()
    {
        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_MEDIA_MOUNTED)
        filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED)
        filter.addAction(Intent.ACTION_MEDIA_EJECT)
        filter.addAction(Intent.ACTION_MEDIA_REMOVED)
        filter.addDataScheme("file")
        val receiver = object : BroadcastReceiver()
        {
            override fun onReceive(context: Context, intent: Intent)
            {
                io.execute { library.refresh() }
            }
        }
        registerReceiver(receiver, filter)
    }

    companion object
    {
        private const val CARD_CHECK_INTERVAL_MILLIS = 2L * 60L * 1000L

        fun from(context: Context): OwnYourFrameApp
        {
            return context.applicationContext as OwnYourFrameApp
        }
    }
}

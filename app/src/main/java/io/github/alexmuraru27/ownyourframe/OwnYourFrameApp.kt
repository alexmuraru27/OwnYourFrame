package io.github.alexmuraru27.ownyourframe

import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import io.github.alexmuraru27.ownyourframe.display.SleepSchedule
import io.github.alexmuraru27.ownyourframe.slideshow.SlideshowActivity
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.web.CredentialStore
import io.github.alexmuraru27.ownyourframe.web.LoginThrottle
import io.github.alexmuraru27.ownyourframe.web.QuickLogin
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
    val quickLogin = QuickLogin()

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
        mainHandler.postDelayed({ returnToFrontIfHome() }, RETURN_TO_FRONT_DELAY_MILLIS)
    }

    /**
     * When the process starts again after a crash or a low-memory kill, Android shows the task underneath (often
     * Frameo) instead of Home. As the Home app, the slideshow comes back to the front.
     */
    private fun returnToFrontIfHome()
    {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        if (state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND)
        {
            return
        }
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        if (home?.activityInfo?.packageName != packageName)
        {
            return
        }
        startActivity(Intent(this, SlideshowActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
        private const val RETURN_TO_FRONT_DELAY_MILLIS = 3_000L

        fun from(context: Context): OwnYourFrameApp
        {
            return context.applicationContext as OwnYourFrameApp
        }
    }
}

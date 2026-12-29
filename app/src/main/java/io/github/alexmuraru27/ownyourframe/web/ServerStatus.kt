package io.github.alexmuraru27.ownyourframe.web

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

/** Web server state shown in OwnYourFrame's settings. Listeners are called on the main thread. */
object ServerStatus
{
    enum class State
    {
        STOPPED,
        WAITING_FOR_WIFI,
        RUNNING,
        ERROR
    }

    @Volatile
    var state = State.STOPPED
        private set

    @Volatile
    var url: String? = null
        private set

    @Volatile
    var error: String? = null
        private set

    private val listeners = CopyOnWriteArrayList<Runnable>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun update(newState: State, newUrl: String?, newError: String?)
    {
        state = newState
        url = newUrl
        error = newError
        mainHandler.post {
            for (listener in listeners)
            {
                listener.run()
            }
        }
    }

    fun addListener(listener: Runnable)
    {
        listeners.add(listener)
    }

    fun removeListener(listener: Runnable)
    {
        listeners.remove(listener)
    }
}

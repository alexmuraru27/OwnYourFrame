package io.github.alexmuraru27.ownyourframe.slideshow

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import io.github.alexmuraru27.ownyourframe.AppSettings
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.image.PhotoShape
import io.github.alexmuraru27.ownyourframe.settings.SettingsActivity
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.widgets.FrameWidgetView
import io.github.alexmuraru27.ownyourframe.widgets.WeatherService
import io.github.alexmuraru27.ownyourframe.widgets.WidgetPlacement
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.random.Random

/**
 * Fullscreen slideshow of the photos at the SD-card root.
 * Each slide shows 1–5 photos (see [Collages]). Memory: the shown slide, the one fading out and the one being\n * rendered, each one screen-sized bitmap, plus a single cell-sized photo while a collage is drawn.
 */
class SlideshowActivity : Activity()
{
    private enum class Direction
    {
        NEXT,
        PREVIOUS
    }

    private lateinit var app: OwnYourFrameApp
    private lateinit var photoViews: Array<ImageView>
    private lateinit var messageView: TextView
    private lateinit var overlay: View
    private lateinit var controls: View
    private lateinit var root: View
    private lateinit var widget: FrameWidgetView
    private var draggingWidget = false
    private var grabX = 0f
    private var grabY = 0f
    private var dragFractionX = 0f
    private var dragFractionY = 0f

    private val handler = Handler(Looper.getMainLooper())
    private val playlist = Playlist()
    private var decoder: ExecutorService? = null
    private var playlistVersion = -1L
    private var frontIndex = 0
    private var shown: Bitmap? = null
    private var fadingOut: Bitmap? = null
    private var started = false
    private var generation = 0
    private val history = ArrayList<Slide>()
    private var historyIndex = -1
    private var orientation = Configuration.ORIENTATION_UNDEFINED

    /** Photo shapes by name, so the look-ahead does not re-read the same headers for every slide. */
    private val aspectCache = ConcurrentHashMap<String, Float>()

    private val advanceRunnable = Runnable { show(Direction.NEXT, MAX_SKIPPED_PHOTOS) }
    private val reloadRunnable = Runnable { reload() }
    private val hideOverlayRunnable = Runnable { hideOverlay() }
    private val weatherRunnable = object : Runnable
    {
        override fun run()
        {
            app.weather.refreshIfStale(app.settings) { bindWidget() }
            handler.postDelayed(this, WEATHER_CHECK_MILLIS)
        }
    }
    private var internetUp = false
    private val networkCallback = object : ConnectivityManager.NetworkCallback()
    {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities)
        {
            // VALIDATED: Android reached the Internet over this network, not just joined Wi-Fi.
            val up = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            handler.post { onInternetChanged(up) }
        }

        override fun onLost(network: Network)
        {
            handler.post { onInternetChanged(false) }
        }
    }
    private val minSwipeDistance by lazy { MIN_SWIPE_DP * resources.displayMetrics.density }
    private val minSwipeVelocity by lazy { ViewConfiguration.get(this).scaledMinimumFlingVelocity.toFloat() }

    override fun onCreate(savedInstanceState: Bundle?)
    {
        super.onCreate(savedInstanceState)
        app = OwnYourFrameApp.from(this)
        setContentView(R.layout.activity_slideshow)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        photoViews = arrayOf(findViewById(R.id.photo_a), findViewById(R.id.photo_b))
        messageView = findViewById(R.id.message)
        overlay = findViewById(R.id.overlay)
        controls = findViewById(R.id.controls)

        overlay.setOnClickListener { hideOverlay() }
        findViewById<View>(R.id.settings_button).setOnClickListener {
            hideOverlay()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.photos_button).setOnClickListener {
            hideOverlay()
            startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_OPEN_PHOTOS, true))
        }

        val gestures = GestureDetector(this, TapListener())
        root = findViewById(R.id.root)
        // After a long press on the widget the same touch drags it; the detector ignores the rest of that touch.
        root.setOnTouchListener { _, event ->
            if (draggingWidget)
            {
                dragWidget(event)
            }
            gestures.onTouchEvent(event)
        }
        widget = findViewById(R.id.widget)
        // The clock and weather text change the widget's size, and turning the frame changes the screen's;
        // either way the widget is put back at its chosen spot, inside the screen.
        val keepWidgetPlaced = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (!draggingWidget)
            {
                WidgetPlacement.place(widget, root, app.settings.widgetX, app.settings.widgetY)
            }
        }
        widget.addOnLayoutChangeListener(keepWidgetPlaced)
        root.addOnLayoutChangeListener(keepWidgetPlaced)
        orientation = resources.configuration.orientation
    }

    /** The frame was turned between lying and standing: slides laid out for the old shape are dropped. */
    override fun onConfigurationChanged(newConfig: Configuration)
    {
        super.onConfigurationChanged(newConfig)
        if (newConfig.orientation == orientation)
        {
            return
        }
        orientation = newConfig.orientation
        history.clear()
        historyIndex = -1
        if (started)
        {
            show(Direction.NEXT, MAX_SKIPPED_PHOTOS)
        }
    }

    override fun onStart()
    {
        super.onStart()
        hideSystemBars()
        started = true
        decoder = Executors.newSingleThreadExecutor()
        internetUp = false
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
        bindWidget()
        if (app.settings.widgetEnabled && app.settings.weatherEnabled)
        {
            handler.post(weatherRunnable)
        }
        reload()
    }

    private fun onInternetChanged(up: Boolean)
    {
        if (!started || up == internetUp)
        {
            return
        }
        internetUp = up
        bindWidget()
        if (up)
        {
            app.weather.refreshIfStale(app.settings) { bindWidget() }
        }
    }

    private fun bindWidget()
    {
        if (!started || !app.settings.widgetEnabled)
        {
            widget.visibility = View.GONE
            return
        }
        var reading: WeatherService.Reading? = null
        if (internetUp)
        {
            reading = app.weather.current(app.settings)
        }
        widget.bind(app.settings, reading)
        widget.visibility = View.VISIBLE
    }

    private fun isOnWidget(x: Float, y: Float): Boolean
    {
        if (widget.visibility != View.VISIBLE)
        {
            return false
        }
        val left = widget.translationX
        val top = widget.translationY
        return x >= left && x <= left + widget.width && y >= top && y <= top + widget.height
    }

    private fun startWidgetDrag(x: Float, y: Float)
    {
        draggingWidget = true
        grabX = x - widget.translationX
        grabY = y - widget.translationY
        dragFractionX = app.settings.widgetX
        dragFractionY = app.settings.widgetY
        widget.animate().scaleX(DRAG_SCALE).scaleY(DRAG_SCALE).alpha(DRAG_ALPHA).setDuration(OVERLAY_ANIMATION_MILLIS).start()
    }

    private fun dragWidget(event: MotionEvent)
    {
        val margin = WidgetPlacement.SCREEN_MARGIN_PX
        dragFractionX = WidgetPlacement.fraction(event.x - grabX - margin, root.width - 2 * margin, widget.width)
        dragFractionY = WidgetPlacement.fraction(event.y - grabY - margin, root.height - 2 * margin, widget.height)
        WidgetPlacement.place(widget, root, dragFractionX, dragFractionY)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
        {
            app.settings.widgetX = dragFractionX
            app.settings.widgetY = dragFractionY
            endWidgetDrag()
        }
    }

    private fun endWidgetDrag()
    {
        draggingWidget = false
        widget.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(OVERLAY_ANIMATION_MILLIS).start()
    }

    override fun onStop()
    {
        super.onStop()
        started = false
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        if (draggingWidget)
        {
            endWidgetDrag()
        }
        generation++
        handler.removeCallbacksAndMessages(null)
        decoder?.shutdownNow()
        decoder = null
        clearPhoto()
        playlistVersion = -1L
    }

    /** Rescans the card, then starts the playlist from the beginning. */
    private fun reload()
    {
        handler.removeCallbacks(reloadRunnable)
        handler.removeCallbacks(advanceRunnable)
        if (shown == null)
        {
            showMessage(getString(R.string.slideshow_loading))
        }
        val token = generation
        decoder?.execute {
            app.library.refresh()
            handler.post { onLibraryReloaded(token) }
        }
    }

    private fun onLibraryReloaded(token: Int)
    {
        if (!started || token != generation)
        {
            return
        }
        val snapshot = app.library.snapshot()
        if (!showLibraryProblem(snapshot))
        {
            playlist.reset(snapshot.names, app.settings.randomOrder)
            playlistVersion = snapshot.version
            show(Direction.NEXT, MAX_SKIPPED_PHOTOS)
        }
    }

    /** Shows a message and schedules a re-check when the library cannot be played. Returns true if so. */
    private fun showLibraryProblem(snapshot: PhotoLibrary.Snapshot): Boolean
    {
        val message = when
        {
            snapshot.status == PhotoLibrary.Status.NO_PERMISSION -> getString(R.string.slideshow_no_permission)
            snapshot.status == PhotoLibrary.Status.NO_CARD -> getString(R.string.slideshow_no_card)
            snapshot.names.isEmpty() -> getString(R.string.slideshow_empty)
            else -> null
        }
        if (message == null)
        {
            return false
        }
        clearPhoto()
        showMessage(message)
        handler.postDelayed(reloadRunnable, PROBLEM_RECHECK_MILLIS)
        return true
    }

    private fun show(direction: Direction, attemptsLeft: Int)
    {
        handler.removeCallbacks(advanceRunnable)
        val snapshot = app.library.snapshot()
        if (showLibraryProblem(snapshot))
        {
            return
        }
        if (snapshot.version != playlistVersion)
        {
            playlist.sync(snapshot.names, app.settings.randomOrder)
            playlistVersion = snapshot.version
            // A deleted name may later be reused by a different upload.
            aspectCache.keys.retainAll(snapshot.names.toSet())
        }

        if (direction == Direction.PREVIOUS)
        {
            if (historyIndex > 0)
            {
                showFromHistory(historyIndex - 1, direction, attemptsLeft)
            }
            else
            {
                scheduleAdvance()
            }
            return
        }
        if (historyIndex < history.size - 1)
        {
            showFromHistory(historyIndex + 1, direction, attemptsLeft)
            return
        }

        val candidates = playlist.peek(LOOKAHEAD_PHOTOS)
        if (candidates.isEmpty())
        {
            reload()
            return
        }
        buildNewSlide(candidates, attemptsLeft)
    }

    private fun photosPerSlideLimit(): Int
    {
        if (!app.settings.collagesEnabled)
        {
            return 1
        }
        return app.settings.maxPhotosPerSlide.coerceIn(AppSettings.MIN_COLLAGE_PHOTOS, Collages.MAX_PHOTOS)
    }

    /** Width / height as displayed (EXIF rotation applied), or null if the file cannot be read. */
    private fun shapeOf(file: File): Float?
    {
        val size = PhotoShape.displayedSize(file) ?: return null
        return size.width.toFloat() / size.height
    }

    /** Picks a layout for the next photos, renders it off the main thread, then shows it. */
    private fun buildNewSlide(candidates: List<String>, attemptsLeft: Int)
    {
        generation++
        val token = generation
        val bounds = windowManager.currentWindowMetrics.bounds
        val maxCount = photosPerSlideLimit()
        val allowFill = app.settings.fillScreen
        decoder?.execute {
            val names = ArrayList<String>()
            val aspects = ArrayList<Float>()
            for (name in candidates)
            {
                val file = app.library.fileFor(name) ?: continue
                val aspect = aspectCache[name] ?: shapeOf(file) ?: continue
                aspectCache[name] = aspect
                names.add(name)
                aspects.add(aspect)
            }

            var slide: Slide? = null
            var bitmap: Bitmap? = null
            // Deleted or unreadable photos are consumed too, so they never block the slideshow.
            val consumed = HashSet(candidates.filter { it !in names })
            if (names.isNotEmpty())
            {
                val screenAspect = bounds.width().toFloat() / bounds.height()
                val choice = Collages.choose(aspects, screenAspect, maxCount, allowFill, Random.Default)
                // The slide keeps only its own photos, listed in cell order.
                val slideNames = choice.photoForCell.map { names[it] }
                slide = Slide(slideNames, Collages.Choice(choice.template, IntArray(slideNames.size) { it }))
                bitmap = render(slide, bounds.width(), bounds.height())
                consumed.addAll(slideNames)
            }
            handler.post { onNewSlide(token, slide, bitmap, consumed, attemptsLeft) }
        }
    }

    private fun onNewSlide(token: Int, slide: Slide?, bitmap: Bitmap?, consumed: Set<String>, attemptsLeft: Int)
    {
        if (!started || token != generation)
        {
            bitmap?.recycle()
            return
        }
        playlist.take(consumed)
        if (slide == null || bitmap == null)
        {
            // Never loop forever over a card full of unreadable files.
            if (attemptsLeft > 0)
            {
                show(Direction.NEXT, attemptsLeft - 1)
            }
            else
            {
                scheduleAdvance()
            }
            return
        }
        history.add(slide)
        if (history.size > MAX_HISTORY)
        {
            history.removeAt(0)
        }
        historyIndex = history.size - 1
        display(bitmap)
    }

    /** Shows an earlier slide again with exactly the same layout; skips it if its photos are gone. */
    private fun showFromHistory(index: Int, direction: Direction, attemptsLeft: Int)
    {
        generation++
        val token = generation
        val slide = history[index]
        val bounds = windowManager.currentWindowMetrics.bounds
        decoder?.execute {
            val bitmap = render(slide, bounds.width(), bounds.height())
            handler.post {
                if (!started || token != generation)
                {
                    bitmap?.recycle()
                    return@post
                }
                historyIndex = index
                if (bitmap != null)
                {
                    display(bitmap)
                }
                else if (attemptsLeft > 0)
                {
                    show(direction, attemptsLeft - 1)
                }
                else
                {
                    scheduleAdvance()
                }
            }
        }
    }

    /** Runs on the decoder thread. Returns null if any photo of the slide can no longer be read. */
    private fun render(slide: Slide, width: Int, height: Int): Bitmap?
    {
        val files = slide.names.map { app.library.fileFor(it) ?: return null }
        return SlideRenderer.render(slide, files, width, height)
    }

    private fun display(bitmap: Bitmap)
    {
        messageView.visibility = View.GONE
        crossfadeTo(bitmap)
        scheduleAdvance()
    }

    private fun scheduleAdvance()
    {
        handler.removeCallbacks(advanceRunnable)
        handler.postDelayed(advanceRunnable, app.settings.intervalSeconds * 1000L)
    }

    private fun showOverlay()
    {
        overlay.alpha = 0f
        controls.scaleX = CONTROLS_START_SCALE
        controls.scaleY = CONTROLS_START_SCALE
        overlay.visibility = View.VISIBLE
        overlay.animate().alpha(1f).setDuration(OVERLAY_ANIMATION_MILLIS).start()
        controls.animate().scaleX(1f).scaleY(1f).setDuration(OVERLAY_ANIMATION_MILLIS).start()
        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, OVERLAY_TIMEOUT_MILLIS)
    }

    private fun hideOverlay()
    {
        handler.removeCallbacks(hideOverlayRunnable)
        if (overlay.visibility != View.VISIBLE)
        {
            return
        }
        overlay.animate().alpha(0f).setDuration(OVERLAY_ANIMATION_MILLIS).withEndAction { overlay.visibility = View.GONE }.start()
    }

    private fun showMessage(text: String)
    {
        messageView.text = text
        messageView.visibility = View.VISIBLE
    }

    private fun clearPhoto()
    {
        finishCrossfade()
        photoViews[frontIndex].setImageDrawable(null)
        shown?.recycle()
        shown = null
    }

    /** Fades the new photo in over the old one. Only two screen-sized bitmaps exist during the fade. */
    private fun crossfadeTo(bitmap: Bitmap)
    {
        finishCrossfade()
        val outgoing = photoViews[frontIndex]
        frontIndex = 1 - frontIndex
        val incoming = photoViews[frontIndex]
        incoming.setImageBitmap(bitmap)
        incoming.alpha = 0f
        fadingOut = shown
        shown = bitmap
        incoming.animate().alpha(1f).setDuration(CROSSFADE_MILLIS).start()
        outgoing.animate().alpha(0f).setDuration(CROSSFADE_MILLIS).withEndAction { finishCrossfade() }.start()
    }

    private fun finishCrossfade()
    {
        for (view in photoViews)
        {
            view.animate().cancel()
        }
        val outgoing = photoViews[1 - frontIndex]
        photoViews[frontIndex].alpha = 1f
        outgoing.alpha = 0f
        outgoing.setImageDrawable(null)
        fadingOut?.recycle()
        fadingOut = null
    }

    private fun hideSystemBars()
    {
        val controller = window.insetsController ?: return
        controller.hide(WindowInsets.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    /** Swipe left: next photo. Swipe right: previous photo. Tap anywhere: controls. */
    private inner class TapListener : GestureDetector.SimpleOnGestureListener()
    {
        override fun onDown(e: MotionEvent): Boolean
        {
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean
        {
            if (e1 == null)
            {
                return false
            }
            val dx = e2.x - e1.x
            val dy = e2.y - e1.y
            val isHorizontalSwipe = abs(dx) > abs(dy) && abs(dx) > minSwipeDistance && abs(velocityX) > minSwipeVelocity
            if (!isHorizontalSwipe)
            {
                return false
            }
            if (dx < 0)
            {
                show(Direction.NEXT, MAX_SKIPPED_PHOTOS)
            }
            else
            {
                show(Direction.PREVIOUS, MAX_SKIPPED_PHOTOS)
            }
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean
        {
            showOverlay()
            return true
        }

        override fun onLongPress(e: MotionEvent)
        {
            if (isOnWidget(e.x, e.y))
            {
                startWidgetDrag(e.x, e.y)
            }
        }
    }

    companion object
    {
        private const val MAX_SKIPPED_PHOTOS = 20
        /** How many upcoming photos are considered for a slide, so a photo can be paired with one of its shape. */
        private const val LOOKAHEAD_PHOTOS = 8
        private const val MAX_HISTORY = 30
        private const val PROBLEM_RECHECK_MILLIS = 30_000L
        private const val OVERLAY_TIMEOUT_MILLIS = 10_000L
        private const val OVERLAY_ANIMATION_MILLIS = 160L
        private const val CONTROLS_START_SCALE = 0.9f
        private const val CROSSFADE_MILLIS = 900L
        private const val MIN_SWIPE_DP = 80f
        private const val WEATHER_CHECK_MILLIS = 10L * 60L * 1000L
        private const val DRAG_SCALE = 1.06f
        private const val DRAG_ALPHA = 0.85f
    }
}

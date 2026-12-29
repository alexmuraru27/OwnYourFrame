package io.github.alexmuraru27.ownyourframe.slideshow

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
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
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import io.github.alexmuraru27.ownyourframe.Navigation
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.image.BitmapLoader
import io.github.alexmuraru27.ownyourframe.settings.SettingsActivity
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Fullscreen slideshow of the photos at the SD-card root.
 * Memory: at most one displayed bitmap plus one being decoded, both at screen size.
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
    private lateinit var pausedBadge: View
    private lateinit var pauseButton: Button

    private val handler = Handler(Looper.getMainLooper())
    private val playlist = Playlist()
    private var decoder: ExecutorService? = null
    private var playlistVersion = -1L
    private var frontIndex = 0
    private var shown: Bitmap? = null
    private var fadingOut: Bitmap? = null
    private var paused = false
    private var started = false
    private var generation = 0

    private val advanceRunnable = Runnable { show(Direction.NEXT, MAX_SKIPPED_PHOTOS) }
    private val reloadRunnable = Runnable { reload() }
    private val hideOverlayRunnable = Runnable { overlay.visibility = View.GONE }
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
        pausedBadge = findViewById(R.id.paused_badge)
        pauseButton = findViewById(R.id.pause_button)

        pauseButton.setOnClickListener { togglePause() }
        findViewById<Button>(R.id.settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.exit_button).setOnClickListener { Navigation.exitToFrameo(this) }

        val gestures = GestureDetector(this, TapListener())
        findViewById<View>(R.id.root).setOnTouchListener { _, event -> gestures.onTouchEvent(event) }
    }

    override fun onStart()
    {
        super.onStart()
        hideSystemBars()
        started = true
        decoder = Executors.newSingleThreadExecutor()
        reload()
    }

    override fun onStop()
    {
        super.onStop()
        started = false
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
        }

        val name = nextName(direction)
        if (name == null)
        {
            reload()
            return
        }

        generation++
        val token = generation
        val bounds = windowManager.currentWindowMetrics.bounds
        decoder?.execute {
            val file = app.library.fileFor(name)
            var bitmap: Bitmap? = null
            if (file != null)
            {
                bitmap = BitmapLoader.decodeToFit(file, bounds.width(), bounds.height(), software = false)
            }
            handler.post { onDecoded(token, bitmap, direction, attemptsLeft) }
        }
    }

    private fun nextName(direction: Direction): String?
    {
        if (direction == Direction.PREVIOUS)
        {
            return playlist.previous()
        }
        return playlist.next()
    }

    private fun onDecoded(token: Int, bitmap: Bitmap?, direction: Direction, attemptsLeft: Int)
    {
        if (!started || token != generation)
        {
            bitmap?.recycle()
            return
        }
        if (bitmap == null)
        {
            // Deleted or unreadable photo: skip it, but never loop forever over a card full of bad files.
            if (attemptsLeft > 0)
            {
                show(direction, attemptsLeft - 1)
            }
            else
            {
                scheduleAdvance()
            }
            return
        }

        messageView.visibility = View.GONE
        crossfadeTo(bitmap)
        scheduleAdvance()
    }

    private fun scheduleAdvance()
    {
        handler.removeCallbacks(advanceRunnable)
        if (!paused)
        {
            handler.postDelayed(advanceRunnable, app.settings.intervalSeconds * 1000L)
        }
    }

    private fun togglePause()
    {
        paused = !paused
        if (paused)
        {
            handler.removeCallbacks(advanceRunnable)
            pausedBadge.visibility = View.VISIBLE
            pauseButton.setText(R.string.slideshow_resume)
        }
        else
        {
            pausedBadge.visibility = View.GONE
            pauseButton.setText(R.string.slideshow_pause)
            scheduleAdvance()
        }
        showOverlay()
    }

    private fun showOverlay()
    {
        overlay.visibility = View.VISIBLE
        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, OVERLAY_TIMEOUT_MILLIS)
    }

    private fun toggleOverlay()
    {
        if (overlay.visibility == View.VISIBLE)
        {
            overlay.visibility = View.GONE
            handler.removeCallbacks(hideOverlayRunnable)
        }
        else
        {
            showOverlay()
        }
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

    /**
     * Swipe left: next photo. Swipe right: previous photo.
     * Tap left third: previous photo. Tap right third: next photo. Tap middle: controls.
     */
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
            val width = photoViews[frontIndex].width
            if (e.x < width / 3f)
            {
                show(Direction.PREVIOUS, MAX_SKIPPED_PHOTOS)
            }
            else if (e.x > width * 2f / 3f)
            {
                show(Direction.NEXT, MAX_SKIPPED_PHOTOS)
            }
            else
            {
                toggleOverlay()
            }
            return true
        }
    }

    companion object
    {
        private const val MAX_SKIPPED_PHOTOS = 20
        private const val PROBLEM_RECHECK_MILLIS = 30_000L
        private const val OVERLAY_TIMEOUT_MILLIS = 10_000L
        private const val CROSSFADE_MILLIS = 900L
        private const val MIN_SWIPE_DP = 80f
    }
}

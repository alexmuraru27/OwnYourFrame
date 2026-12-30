package io.github.alexmuraru27.ownyourframe.settings

import android.app.Activity
import android.app.ActivityManager
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.alexmuraru27.ownyourframe.AppSettings
import io.github.alexmuraru27.ownyourframe.BuildConfig
import io.github.alexmuraru27.ownyourframe.Formats
import io.github.alexmuraru27.ownyourframe.Navigation
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.display.Brightness
import io.github.alexmuraru27.ownyourframe.display.SleepSchedule
import io.github.alexmuraru27.ownyourframe.slideshow.Collages
import io.github.alexmuraru27.ownyourframe.slideshow.SlideshowActivity
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.web.ServerStatus
import io.github.alexmuraru27.ownyourframe.web.WebServerService
import io.github.alexmuraru27.ownyourframe.web.WifiAddress

/**
 * Touchscreen maintenance menu, organised like Android's settings: a top-level list of pages, each opening its own
 * screen. The title-bar arrow walks back up the tree.
 */
class SettingsActivity : Activity()
{
    private class Page(val rowId: Int, val pageId: Int, val iconRes: Int, val titleRes: Int)

    private val pages = listOf(
        Page(R.id.row_web, R.id.page_web, R.drawable.ic_photo_library, R.string.section_web),
        Page(R.id.row_network, R.id.page_network, R.drawable.ic_wifi, R.string.section_network),
        Page(R.id.row_slideshow, R.id.page_slideshow, R.drawable.ic_slideshow, R.string.section_slideshow),
        Page(R.id.row_display, R.id.page_display, R.drawable.ic_brightness, R.string.section_display),
        Page(R.id.row_widgets, R.id.page_widgets, R.drawable.ic_widgets, R.string.section_widgets),
        Page(R.id.row_storage, R.id.page_storage, R.drawable.ic_sd_card, R.string.section_storage),
        Page(R.id.row_maintenance, R.id.page_maintenance, R.drawable.ic_build, R.string.section_maintenance),
        Page(R.id.row_device, R.id.page_device, R.drawable.ic_info, R.string.section_device)
    )

    private lateinit var app: OwnYourFrameApp
    private lateinit var scroll: ScrollView
    private lateinit var rootMenu: View
    private var currentPage: View? = null
    private lateinit var storageStatus: TextView
    private lateinit var storageGrant: Button
    private lateinit var networkWifiState: TextView
    private lateinit var networkInternetState: TextView
    private lateinit var webEnabled: Switch
    private lateinit var webUnavailable: View
    private lateinit var webUnavailableText: TextView
    private lateinit var webOpenWifi: View
    private lateinit var webAddress: TextView
    private lateinit var webCredentials: TextView
    private lateinit var webQrGroup: View
    private lateinit var webQr: ImageView
    private lateinit var deviceInfo: TextView
    private lateinit var brightnessBar: SeekBar
    private lateinit var brightnessHint: View
    private lateinit var brightnessGrant: View
    private lateinit var sleepSwitch: Switch
    private lateinit var sleepAtButton: Button
    private lateinit var wakeAtButton: Button
    private var resumed = false
    private var openedDirectly = false

    private val statusListener = Runnable { refreshWebSection() }
    private val networkCallback = object : ConnectivityManager.NetworkCallback()
    {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities)
        {
            runOnUiThread { refreshNetworkSection() }
        }

        override fun onLost(network: Network)
        {
            runOnUiThread { refreshNetworkSection() }
        }
    }
    private val rotateQuickLogin = Runnable { showNewQuickLoginCode() }
    private val quickLoginUsed = Runnable { runOnUiThread { showNewQuickLoginCode() } }

    override fun onCreate(savedInstanceState: Bundle?)
    {
        super.onCreate(savedInstanceState)
        app = OwnYourFrameApp.from(this)
        setContentView(R.layout.activity_settings)
        actionBar?.setDisplayHomeAsUpEnabled(true)

        scroll = findViewById(R.id.settings_scroll)
        rootMenu = findViewById(R.id.root_menu)
        setUpTree()
        storageStatus = findViewById(R.id.storage_status)
        storageGrant = findViewById(R.id.storage_grant)
        networkWifiState = findViewById(R.id.network_wifi_state)
        networkInternetState = findViewById(R.id.network_internet_state)
        webEnabled = findViewById(R.id.web_enabled)
        webUnavailable = findViewById(R.id.web_unavailable)
        webUnavailableText = findViewById(R.id.web_unavailable_text)
        webOpenWifi = findViewById(R.id.web_open_wifi)
        webAddress = findViewById(R.id.web_address)
        webCredentials = findViewById(R.id.web_credentials)
        webQrGroup = findViewById(R.id.web_qr_group)
        webQr = findViewById(R.id.web_qr)
        deviceInfo = findViewById(R.id.device_info)

        storageGrant.setOnClickListener { openAllFilesAccess() }
        findViewById<Button>(R.id.storage_rescan).setOnClickListener { rescan() }
        setUpSlideshowControls()
        setUpDisplayControls()
        WidgetsPage(this, app) { summary -> setSummary(R.id.row_widgets, summary) }
        findViewById<Button>(R.id.network_wifi).setOnClickListener { Navigation.openWifi(this) }
        webOpenWifi.setOnClickListener { Navigation.openWifi(this) }
        webEnabled.setOnClickListener { onWebSwitchClicked() }
        findViewById<Button>(R.id.web_set_credentials).setOnClickListener {
            CredentialsDialog(this, app.credentials.username) { onCredentialsSaved() }.show()
        }
        findViewById<Button>(R.id.maintenance_android_settings).setOnClickListener { Navigation.openAndroidSettings(this) }
        findViewById<Button>(R.id.maintenance_developer_options).setOnClickListener {
            Navigation.openDeveloperOptions(this, getString(R.string.maintenance_developer_failed))
        }
        setSummary(R.id.row_maintenance, getString(R.string.maintenance_summary))
        if (intent.getBooleanExtra(EXTRA_OPEN_PHOTOS, false))
        {
            openedDirectly = true
            openPage(pages.first { it.pageId == R.id.page_web })
        }
    }

    private fun setUpTree()
    {
        for (page in pages)
        {
            val row = findViewById<View>(page.rowId)
            row.findViewById<ImageView>(R.id.row_icon).setImageResource(page.iconRes)
            row.findViewById<TextView>(R.id.row_title).setText(page.titleRes)
            row.setOnClickListener { openPage(page) }
        }
    }

    private fun openPage(page: Page)
    {
        val view = findViewById<View>(page.pageId)
        rootMenu.visibility = View.GONE
        view.visibility = View.VISIBLE
        currentPage = view
        setTitle(page.titleRes)
        scroll.scrollTo(0, 0)
        refreshQuickLogin()
    }

    /** Returns to the top-level list. Returns false when already there, or when the page was opened directly. */
    private fun closePage(): Boolean
    {
        if (openedDirectly)
        {
            // Opened from the slideshow's Manage photos button: going back returns to the slideshow.
            return false
        }
        val view = currentPage ?: return false
        view.visibility = View.GONE
        rootMenu.visibility = View.VISIBLE
        currentPage = null
        setTitle(R.string.settings_title)
        refreshQuickLogin()
        return true
    }

    private fun setSummary(rowId: Int, text: CharSequence)
    {
        findViewById<View>(rowId).findViewById<TextView>(R.id.row_summary).text = text
    }

    override fun onResume()
    {
        super.onResume()
        resumed = true
        ServerStatus.addListener(statusListener)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
        app.quickLogin.onUsed = quickLoginUsed
        rescan()
        refreshNetworkSection()
        refreshWebSection()
        refreshDeviceInfo()
        refreshDisplaySection()
    }

    override fun onPause()
    {
        super.onPause()
        resumed = false
        ServerStatus.removeListener(statusListener)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        app.quickLogin.onUsed = null
        hideQuickLogin()
    }

    /** The QR login code exists only while the Manage photos page is on screen and the server is running. */
    private fun refreshQuickLogin()
    {
        val webPageOpen = currentPage?.id == R.id.page_web
        val running = ServerStatus.state == ServerStatus.State.RUNNING && ServerStatus.url != null
        if (!webPageOpen || !running || !resumed)
        {
            hideQuickLogin()
            return
        }
        if (webQrGroup.visibility != View.VISIBLE)
        {
            showNewQuickLoginCode()
        }
    }

    private fun showNewQuickLoginCode()
    {
        webQrGroup.removeCallbacks(rotateQuickLogin)
        val url = ServerStatus.url
        if (url == null || currentPage?.id != R.id.page_web || !resumed)
        {
            return
        }
        val code = app.quickLogin.issue()
        val size = webQr.layoutParams.width - webQr.paddingLeft - webQr.paddingRight
        webQr.setImageBitmap(QrCode.render("$url/q?code=$code", size))
        webQrGroup.visibility = View.VISIBLE
        webQrGroup.postDelayed(rotateQuickLogin, QR_ROTATE_MILLIS)
    }

    private fun hideQuickLogin()
    {
        webQrGroup.removeCallbacks(rotateQuickLogin)
        app.quickLogin.cancel()
        webQrGroup.visibility = View.GONE
        webQr.setImageDrawable(null)
    }

    /** The title-bar arrow goes up one level, then back to the slideshow; the frame has no navigation bar. */
    override fun onNavigateUp(): Boolean
    {
        if (closePage())
        {
            return true
        }
        if (isTaskRoot)
        {
            // Opened from the web server notification: there is no slideshow underneath yet.
            startActivity(Intent(this, SlideshowActivity::class.java))
        }
        finish()
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed()
    {
        if (!closePage())
        {
            super.onBackPressed()
        }
    }

    private fun setUpSlideshowControls()
    {
        val choices = AppSettings.INTERVAL_CHOICES_SECONDS
        val labels = choices.map { intervalLabel(it) }
        val spinner = findViewById<Spinner>(R.id.slideshow_interval)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val selected = choices.indexOf(app.settings.intervalSeconds)
        if (selected >= 0)
        {
            spinner.setSelection(selected)
        }
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener
        {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long)
            {
                app.settings.intervalSeconds = choices[position]
                refreshSlideshowSummary()
            }

            override fun onNothingSelected(parent: AdapterView<*>?)
            {
            }
        }

        val fill = findViewById<Switch>(R.id.slideshow_fill)
        fill.isChecked = app.settings.fillScreen
        fill.setOnCheckedChangeListener { _, checked -> app.settings.fillScreen = checked }

        val random = findViewById<Switch>(R.id.slideshow_random)
        random.isChecked = app.settings.randomOrder
        random.setOnCheckedChangeListener { _, checked ->
            app.settings.randomOrder = checked
            refreshSlideshowSummary()
        }

        val collages = findViewById<Switch>(R.id.slideshow_collages)
        collages.isChecked = app.settings.collagesEnabled
        collages.setOnCheckedChangeListener { _, checked ->
            app.settings.collagesEnabled = checked
            refreshCollageControls()
        }

        val collageSize = findViewById<SeekBar>(R.id.slideshow_collage_size)
        collageSize.min = AppSettings.MIN_COLLAGE_PHOTOS
        collageSize.max = Collages.MAX_PHOTOS
        collageSize.progress = app.settings.maxPhotosPerSlide
        collageSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener
        {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean)
            {
                if (fromUser)
                {
                    app.settings.maxPhotosPerSlide = progress
                    refreshCollageControls()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar)
            {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar)
            {
            }
        })
        refreshCollageControls()
    }

    private fun refreshCollageControls()
    {
        val group = findViewById<View>(R.id.slideshow_collage_size_group)
        group.visibility = if (app.settings.collagesEnabled) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.slideshow_collage_size_label).text =
            getString(R.string.slideshow_collage_size, app.settings.maxPhotosPerSlide)
        refreshSlideshowSummary()
    }

    private fun refreshSlideshowSummary()
    {
        val interval = intervalLabel(app.settings.intervalSeconds)
        var order = getString(R.string.slideshow_order_in_order)
        if (app.settings.randomOrder)
        {
            order = getString(R.string.slideshow_order_shuffled)
        }
        var layout = getString(R.string.slideshow_summary_single)
        if (app.settings.collagesEnabled)
        {
            layout = getString(R.string.slideshow_summary_collages, app.settings.maxPhotosPerSlide)
        }
        setSummary(R.id.row_slideshow, getString(R.string.slideshow_summary, interval, order, layout))
    }

    private fun setUpDisplayControls()
    {
        brightnessBar = findViewById(R.id.display_brightness)
        brightnessHint = findViewById(R.id.display_brightness_hint)
        brightnessGrant = findViewById(R.id.display_brightness_grant)
        sleepSwitch = findViewById(R.id.display_sleep_enabled)
        sleepAtButton = findViewById(R.id.display_sleep_at)
        wakeAtButton = findViewById(R.id.display_wake_at)

        brightnessBar.min = Brightness.MIN
        brightnessBar.max = Brightness.MAX
        brightnessBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener
        {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean)
            {
                if (fromUser)
                {
                    Brightness.set(this@SettingsActivity, progress)
                    refreshDisplaySummary()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar)
            {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar)
            {
            }
        })
        brightnessGrant.setOnClickListener {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
            Navigation.open(this, intent, getString(R.string.display_brightness_needs_permission))
        }

        sleepSwitch.setOnClickListener { onSleepSwitchClicked() }
        sleepAtButton.setOnClickListener {
            pickTime(app.settings.sleepAtMinute) { minute -> app.settings.sleepAtMinute = minute }
        }
        wakeAtButton.setOnClickListener {
            pickTime(app.settings.wakeAtMinute) { minute -> app.settings.wakeAtMinute = minute }
        }
        findViewById<Button>(R.id.display_date_time).setOnClickListener {
            Navigation.open(this, Intent(Settings.ACTION_DATE_SETTINGS), getString(R.string.display_date_time_failed))
        }
    }

    private fun onSleepSwitchClicked()
    {
        if (!sleepSwitch.isChecked)
        {
            // The permission stays granted, so turning sleep mode on again needs no prompt; uninstall.ps1 removes it.
            app.settings.sleepEnabled = false
            SleepSchedule.apply(this)
            refreshDisplaySection()
            return
        }
        if (SleepSchedule.isAdminActive(this))
        {
            enableSleep()
            return
        }
        // Only when install.ps1 did not grant it: Android asks the user once; the result arrives in onActivityResult.
        sleepSwitch.isChecked = false
        val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, SleepSchedule.adminComponent(this))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.sleep_admin_explanation))
        startActivityForResult(request, REQUEST_SLEEP_ADMIN)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?)
    {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SLEEP_ADMIN && SleepSchedule.isAdminActive(this))
        {
            enableSleep()
        }
    }

    private fun enableSleep()
    {
        app.settings.sleepEnabled = true
        SleepSchedule.apply(this)
        refreshDisplaySection()
    }

    private fun pickTime(currentMinute: Int, onPicked: (Int) -> Unit)
    {
        val listener = TimePickerDialog.OnTimeSetListener { _, hour, minute ->
            onPicked(hour * 60 + minute)
            SleepSchedule.apply(this)
            refreshDisplaySection()
        }
        TimePickerDialog(this, listener, currentMinute / 60, currentMinute % 60, true).show()
    }

    private fun refreshDisplaySection()
    {
        val canChangeBrightness = Brightness.canChange(this)
        brightnessBar.isEnabled = canChangeBrightness
        brightnessBar.progress = Brightness.current(this)
        brightnessHint.visibility = if (canChangeBrightness) View.GONE else View.VISIBLE
        brightnessGrant.visibility = if (canChangeBrightness) View.GONE else View.VISIBLE

        sleepSwitch.isChecked = app.settings.sleepEnabled && SleepSchedule.isAdminActive(this)
        sleepAtButton.text = SleepSchedule.formatMinute(app.settings.sleepAtMinute)
        wakeAtButton.text = SleepSchedule.formatMinute(app.settings.wakeAtMinute)
        refreshDisplaySummary()
    }

    private fun refreshDisplaySummary()
    {
        val percent = Brightness.current(this) * 100 / Brightness.MAX
        if (sleepSwitch.isChecked)
        {
            val sleepAt = SleepSchedule.formatMinute(app.settings.sleepAtMinute)
            val wakeAt = SleepSchedule.formatMinute(app.settings.wakeAtMinute)
            setSummary(R.id.row_display, getString(R.string.display_summary_sleep_on, percent, sleepAt, wakeAt))
        }
        else
        {
            setSummary(R.id.row_display, getString(R.string.display_summary_sleep_off, percent))
        }
    }

    private fun intervalLabel(seconds: Int): String
    {
        if (seconds < 60)
        {
            return "$seconds seconds"
        }
        val minutes = seconds / 60
        if (minutes == 1)
        {
            return "1 minute"
        }
        return "$minutes minutes"
    }

    private fun rescan()
    {
        app.io.execute {
            app.library.refresh()
            runOnUiThread { refreshStorageSection() }
        }
    }

    private fun refreshStorageSection()
    {
        val hasPermission = Environment.isExternalStorageManager()
        storageGrant.visibility = if (hasPermission) View.GONE else View.VISIBLE

        val snapshot = app.library.snapshot()
        val root = snapshot.root
        storageStatus.text = when
        {
            snapshot.status == PhotoLibrary.Status.NO_PERMISSION -> getString(R.string.storage_no_permission)
            snapshot.status == PhotoLibrary.Status.NO_CARD || root == null -> getString(R.string.storage_no_card)
            else -> getString(R.string.storage_ready, root.path, snapshot.names.size, Formats.bytes(root.usableSpace))
        }
        if (snapshot.status == PhotoLibrary.Status.READY && root != null)
        {
            setSummary(R.id.row_storage, getString(R.string.storage_summary, snapshot.names.size, Formats.bytes(root.usableSpace)))
        }
        else
        {
            setSummary(R.id.row_storage, storageStatus.text.toString())
        }
    }

    private fun openAllFilesAccess()
    {
        val forThisApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        try
        {
            startActivity(forThisApp)
        }
        catch (e: ActivityNotFoundException)
        {
            Navigation.open(this, Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), getString(R.string.storage_grant_failed))
        }
    }

    private fun refreshNetworkSection()
    {
        val wifiUp = WifiAddress.current(this) != null
        val internetUp = hasInternet()
        networkWifiState.text = status(wifiUp, R.string.network_connected, R.string.network_not_connected)
        networkInternetState.text = status(internetUp, R.string.network_internet_ok, R.string.network_internet_none)
        if (!wifiUp)
        {
            setSummary(R.id.row_network, dotted(getString(R.string.network_summary_disconnected), R.color.status_bad))
        }
        else if (!internetUp)
        {
            setSummary(R.id.row_network, dotted(getString(R.string.network_summary_no_internet), R.color.status_warn))
        }
        else
        {
            setSummary(R.id.row_network, dotted(getString(R.string.network_summary_ok), R.color.status_ok))
        }
    }

    /** True when Android has confirmed the current network reaches the Internet. */
    private fun hasInternet(): Boolean
    {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun status(ok: Boolean, okText: Int, badText: Int): CharSequence
    {
        if (ok)
        {
            return dotted(getString(okText), R.color.status_ok)
        }
        return dotted(getString(badText), R.color.status_bad)
    }

    /** [text] after a coloured status dot. */
    private fun dotted(text: String, colorRes: Int): CharSequence
    {
        val result = SpannableString("●  $text")
        result.setSpan(ForegroundColorSpan(getColor(colorRes)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return result
    }

    private fun onWebSwitchClicked()
    {
        if (webEnabled.isChecked && !app.credentials.isSet)
        {
            webEnabled.isChecked = false
            Toast.makeText(this, R.string.web_needs_credentials, Toast.LENGTH_LONG).show()
            return
        }
        app.settings.webServerEnabled = webEnabled.isChecked
        WebServerService.sync(this)
        refreshWebSection()
    }

    private fun onCredentialsSaved()
    {
        Toast.makeText(this, R.string.credentials_saved, Toast.LENGTH_LONG).show()
        WebServerService.sync(this)
        refreshWebSection()
    }

    /** The Manage photos page: the QR code and address when it can be used, otherwise why not. */
    private fun refreshWebSection()
    {
        webEnabled.isChecked = app.settings.webServerEnabled

        val username = app.credentials.username
        if (username == null || !app.credentials.isSet)
        {
            webCredentials.text = getString(R.string.web_credentials_not_set)
        }
        else
        {
            webCredentials.text = getString(R.string.web_credentials_set, username)
        }

        val url = ServerStatus.url
        if (ServerStatus.state == ServerStatus.State.RUNNING && url != null)
        {
            webAddress.text = url
            webUnavailable.visibility = View.GONE
            setSummary(R.id.row_web, getString(R.string.web_summary_running, url.removePrefix("http://")))
        }
        else
        {
            showWebUnavailable()
        }
        refreshNetworkSection()
        refreshQuickLogin()
    }

    private fun showWebUnavailable()
    {
        webUnavailable.visibility = View.VISIBLE
        webOpenWifi.visibility = View.GONE
        if (!app.settings.webServerEnabled)
        {
            webUnavailableText.setText(R.string.web_off)
            setSummary(R.id.row_web, getString(R.string.web_summary_off))
        }
        else if (ServerStatus.state == ServerStatus.State.WAITING_FOR_WIFI)
        {
            webUnavailableText.setText(R.string.web_needs_wifi)
            webOpenWifi.visibility = View.VISIBLE
            setSummary(R.id.row_web, getString(R.string.web_summary_needs_wifi))
        }
        else if (ServerStatus.state == ServerStatus.State.ERROR)
        {
            webUnavailableText.text = getString(R.string.web_error, ServerStatus.error ?: "")
            setSummary(R.id.row_web, getString(R.string.web_summary_error))
        }
        else
        {
            webUnavailableText.setText(R.string.web_starting)
            setSummary(R.id.row_web, getString(R.string.web_starting))
        }
    }

    private fun refreshDeviceInfo()
    {
        val activityManager = getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        deviceInfo.text = buildString {
            append("Model: ").append(Build.MODEL).append('\n')
            append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Firmware: ").append(Build.DISPLAY).append('\n')
            append("OwnYourFrame: ").append(BuildConfig.VERSION_NAME).append('\n')
            append("RAM available: ").append(Formats.bytes(memory.availMem)).append('\n')
            append("App memory limit: ").append(activityManager.memoryClass).append(" MB")
        }
        setSummary(R.id.row_device, getString(R.string.device_summary, Build.MODEL, Build.VERSION.RELEASE))
    }

    companion object
    {
        private const val REQUEST_SLEEP_ADMIN = 1
        /** Opens straight on the Manage photos page (the slideshow menu's shortcut). */
        const val EXTRA_OPEN_PHOTOS = "open_photos"
        // Well inside QuickLogin.VALID_MILLIS, so the code on screen always still works.
        private const val QR_ROTATE_MILLIS = 4L * 60L * 1000L
    }
}

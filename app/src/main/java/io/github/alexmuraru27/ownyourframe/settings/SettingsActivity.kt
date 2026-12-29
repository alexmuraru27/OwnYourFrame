package io.github.alexmuraru27.ownyourframe.settings

import android.app.Activity
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.ScrollView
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
import io.github.alexmuraru27.ownyourframe.slideshow.SlideshowActivity
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.web.ServerStatus
import io.github.alexmuraru27.ownyourframe.web.WebApp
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
        Page(R.id.row_network, R.id.page_network, R.drawable.ic_wifi, R.string.section_network),
        Page(R.id.row_web, R.id.page_web, R.drawable.ic_public, R.string.section_web),
        Page(R.id.row_slideshow, R.id.page_slideshow, R.drawable.ic_slideshow, R.string.section_slideshow),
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
    private lateinit var networkStatus: TextView
    private lateinit var networkAddress: TextView
    private lateinit var webEnabled: Switch
    private lateinit var webStatus: TextView
    private lateinit var webCredentials: TextView
    private lateinit var deviceInfo: TextView

    private val statusListener = Runnable { refreshWebSection() }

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
        networkStatus = findViewById(R.id.network_status)
        networkAddress = findViewById(R.id.network_address)
        webEnabled = findViewById(R.id.web_enabled)
        webStatus = findViewById(R.id.web_status)
        webCredentials = findViewById(R.id.web_credentials)
        deviceInfo = findViewById(R.id.device_info)

        storageGrant.setOnClickListener { openAllFilesAccess() }
        findViewById<Button>(R.id.storage_rescan).setOnClickListener { rescan() }
        setUpSlideshowControls()
        findViewById<Button>(R.id.network_wifi).setOnClickListener { Navigation.openWifi(this) }
        webEnabled.setOnClickListener { onWebSwitchClicked() }
        findViewById<Button>(R.id.web_set_credentials).setOnClickListener {
            CredentialsDialog(this, app.credentials.username) { onCredentialsSaved() }.show()
        }
        findViewById<Button>(R.id.maintenance_android_settings).setOnClickListener { Navigation.openAndroidSettings(this) }
        findViewById<Button>(R.id.maintenance_developer_options).setOnClickListener {
            Navigation.openDeveloperOptions(this, getString(R.string.maintenance_developer_failed))
        }
        findViewById<Button>(R.id.maintenance_exit).setOnClickListener { Navigation.exitToFrameo(this) }
        setSummary(R.id.row_maintenance, getString(R.string.maintenance_summary))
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
    }

    /** Returns to the top-level list. Returns false when already there. */
    private fun closePage(): Boolean
    {
        val view = currentPage ?: return false
        view.visibility = View.GONE
        rootMenu.visibility = View.VISIBLE
        currentPage = null
        setTitle(R.string.settings_title)
        return true
    }

    private fun setSummary(rowId: Int, text: String)
    {
        findViewById<View>(rowId).findViewById<TextView>(R.id.row_summary).text = text
    }

    override fun onResume()
    {
        super.onResume()
        ServerStatus.addListener(statusListener)
        rescan()
        refreshNetworkSection()
        refreshWebSection()
        refreshDeviceInfo()
    }

    override fun onPause()
    {
        super.onPause()
        ServerStatus.removeListener(statusListener)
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

        val random = findViewById<Switch>(R.id.slideshow_random)
        random.isChecked = app.settings.randomOrder
        random.setOnCheckedChangeListener { _, checked ->
            app.settings.randomOrder = checked
            refreshSlideshowSummary()
        }
        refreshSlideshowSummary()
    }

    private fun refreshSlideshowSummary()
    {
        val interval = intervalLabel(app.settings.intervalSeconds)
        if (app.settings.randomOrder)
        {
            setSummary(R.id.row_slideshow, getString(R.string.slideshow_summary_random, interval))
        }
        else
        {
            setSummary(R.id.row_slideshow, getString(R.string.slideshow_summary_ordered, interval))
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
        val wifi = WifiAddress.current(this)
        if (wifi == null)
        {
            networkAddress.text = getString(R.string.network_no_address)
            networkStatus.text = getString(R.string.network_disconnected)
            setSummary(R.id.row_network, getString(R.string.network_summary_disconnected))
            return
        }
        networkAddress.text = wifi.url(WebApp.PORT)
        setSummary(R.id.row_network, wifi.url(WebApp.PORT))
        networkStatus.text = getString(R.string.network_connected, wifi.hostAddress, WebApp.PORT)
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

        webStatus.text = when (ServerStatus.state)
        {
            ServerStatus.State.STOPPED -> getString(R.string.web_status_stopped)
            ServerStatus.State.WAITING_FOR_WIFI -> getString(R.string.web_status_waiting)
            ServerStatus.State.RUNNING -> getString(R.string.web_status_running, ServerStatus.url ?: "")
            ServerStatus.State.ERROR -> getString(R.string.web_status_error, ServerStatus.error ?: "")
        }
        setSummary(R.id.row_web, webStatus.text.toString())
        refreshNetworkSection()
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
}

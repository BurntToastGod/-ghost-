package com.ghost.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.PopupMenu
import android.content.ClipData
import android.content.ClipboardManager
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

class MainActivity : AppCompatActivity() {
    private lateinit var geckoView: GeckoView
    private lateinit var popupContainer: View
    private lateinit var popupView: GeckoView
    private lateinit var popupTitle: TextView
    private var popupSession: GeckoSession? = null
    private var popupCanGoBack = false
    private var loadedStartUrl: String? = null
    private var lastKnownUrl: String? = null
    private var contentRecoveryAttempts = 0
    private var loadedGuiHackMode: StartPageSettings.GuiHackMode? = null
    private lateinit var runtime: org.mozilla.geckoview.GeckoRuntime
    private var session: GeckoSession? = null
    private var extensionPort: WebExtension.Port? = null
    private var mediaService: GhostMediaService? = null
    private var serviceBound = false
    private var serviceRunning = false
    private var startAfterNotificationPermission = false
    private var bluetoothPermissionAttempted = false
    private var notificationPermissionAttempted = false
    private var pendingBrowserDataAction: String? = null

    private val requestBluetooth =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            if (startAfterNotificationPermission) startMediaService()
        }

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            if (startAfterNotificationPermission) {
                startAfterNotificationPermission = false
                startMediaService()
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? GhostMediaService.LocalBinder ?: return
            mediaService = binder.getService()
            mediaService?.setStoppedListener(::onMediaServiceStopped)
            updateServiceCommandListener()
            serviceBound = true
            serviceRunning = true
            updateServiceControls()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mediaService?.setCommandListener(null)
            mediaService?.setStoppedListener(null)
            mediaService = null
            serviceBound = false
            serviceRunning = false
            StartPageSettings.setServiceRunning(this@MainActivity, false)
            updateServiceControls()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        // targetSdk 35 draws edge-to-edge; keep content clear of the status and navigation bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        showLastCrashIfAny()

        geckoView = findViewById(R.id.gecko_view)
        popupContainer = findViewById(R.id.popup_container)
        popupView = findViewById(R.id.popup_view)
        popupTitle = findViewById(R.id.popup_title)
        findViewById<Button>(R.id.popup_close).setOnClickListener { closePopup() }
        findViewById<Button>(R.id.service_toggle).setOnClickListener {
            if (serviceRunning) stopMediaService() else startMediaService()
        }
        findViewById<View>(R.id.refresh).setOnClickListener { session?.reload() }
        findViewById<View>(R.id.open_settings).setOnClickListener {
            startActivity(Intent(this, StartPageActivity::class.java))
        }
        serviceRunning = StartPageSettings.serviceWasRunning(this)
        updateServiceControls()
        runtime = (application as GhostApplication).geckoRuntime
        loadExtensionAndSession()

        if (serviceRunning) startMediaService()
        handleBrowserDataAction(intent.action)
    }

    private fun startMediaService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !bluetoothPermissionAttempted &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            bluetoothPermissionAttempted = true
            startAfterNotificationPermission = true
            requestBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationPermissionAttempted &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionAttempted = true
            startAfterNotificationPermission = true
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        try {
            val serviceIntent = Intent(this, GhostMediaService::class.java)
                .setAction(GhostMediaService.ACTION_START)
            ContextCompat.startForegroundService(this, serviceIntent)
            if (!serviceBound) {
                serviceBound = bindService(
                    Intent(this, GhostMediaService::class.java)
                        .setAction(GhostMediaService.ACTION_LOCAL_BIND),
                    serviceConnection,
                    Context.BIND_AUTO_CREATE
                )
            }
            serviceRunning = true
            StartPageSettings.setServiceRunning(this, true)
            updateServiceControls()
        } catch (e: Exception) {
            Log.e(TAG, "Could not start media service", e)
            serviceRunning = false
            StartPageSettings.setServiceRunning(this, false)
            updateServiceControls()
            Toast.makeText(this, "Could not start media service", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopMediaService() {
        mediaService?.setStoppedListener(null)
        try {
            startService(
                Intent(this, GhostMediaService::class.java)
                    .setAction(GhostMediaService.ACTION_STOP)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Could not stop media service", e)
            Toast.makeText(this, "Could not stop media service", Toast.LENGTH_LONG).show()
            return
        }
        if (serviceBound) {
            mediaService?.setCommandListener(null)
            unbindService(serviceConnection)
            serviceBound = false
        }
        mediaService = null
        serviceRunning = false
        StartPageSettings.setServiceRunning(this, false)
        updateServiceControls()
    }

    private fun onMediaServiceStopped() {
        mediaService?.setCommandListener(null)
        mediaService?.setStoppedListener(null)
        if (serviceBound) {
            unbindService(serviceConnection)
            serviceBound = false
        }
        mediaService = null
        serviceRunning = false
        StartPageSettings.setServiceRunning(this, false)
        updateServiceControls()
    }

    private fun updateServiceControls() {
        if (findViewById<View>(R.id.service_status) == null) return
        findViewById<TextView>(R.id.service_status).setText(
            if (serviceRunning) R.string.service_running else R.string.service_not_running
        )
        findViewById<Button>(R.id.service_toggle).setText(
            if (serviceRunning) R.string.stop else R.string.start
        )
        findViewById<View>(R.id.refresh).visibility =
            if (serviceRunning) View.VISIBLE else View.GONE
    }

    private fun updateServiceCommandListener() {
        val enabled = StartPageSettings.takePlayerControl(this) &&
            StartPageSettings.androidAuto(this)
        mediaService?.setCommandListener(if (enabled) ::sendCommand else null)
        mediaService?.applySettings()
    }

    private fun showLastCrashIfAny() {
        val file = GhostApplication.crashFile(this)
        if (!file.exists()) return
        val trace = file.readText()
        file.delete()
        AlertDialog.Builder(this)
            .setTitle("Spotifuck crashed last time")
            .setMessage(trace.take(4000))
            .setPositiveButton("Copy") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Ghost crash", trace))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun loadExtensionAndSession() {
        runtime.webExtensionController
            .ensureBuiltIn(
                EXTENSION_URI,
                EXTENSION_ID
            )
            .accept(
                { extension ->
                    extension?.setMessageDelegate(messageDelegate, NATIVE_APP)
                    runOnUiThread { createSession() }
                },
                { error ->
                    Log.e(TAG, "Extension installation failed", error)
                    runOnUiThread { createSession() }
                }
            )
    }

    private fun sessionSettings() = GeckoSessionSettings.Builder()
        .usePrivateMode(false)
        .viewportMode(
            if (StartPageSettings.guiHackMode(this) == StartPageSettings.GuiHackMode.WIDE_WINDOW) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
        )
        .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
        .build()

    private fun createSession() {
        createSession(startUrl())
    }

    private fun createSession(initialUrl: String) {
        if (session != null) return
        loadedStartUrl = startUrl()
        lastKnownUrl = initialUrl
        loadedGuiHackMode = StartPageSettings.guiHackMode(this)
        session = GeckoSession(sessionSettings()).apply {
            permissionDelegate = sitePermissions
            navigationDelegate = navigation
            contentDelegate = contentDelegate
            open(runtime)
            geckoView.setSession(this)
            loadUri(initialUrl)
        }
    }

    private fun startUrl(): String {
        val candidate = intent.getStringExtra(EXTRA_START_URL)
            ?: StartPageSettings.get(this)
        return StartPageSettings.normalize(candidate) ?: StartPageSettings.DEFAULT_URL
    }

    // Permit DRM and persistent site storage, but keep autoplay disabled.
    private val sitePermissions = object : GeckoSession.PermissionDelegate {
        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission
        ): GeckoResult<Int> {
            val allowed = when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> true
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> false
                else -> false
            }
            return GeckoResult.fromValue(
                if (allowed) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
            )
        }
    }

    private var canGoBack = false

    private val navigation = object : GeckoSession.NavigationDelegate {
        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            this@MainActivity.canGoBack = canGoBack
        }

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean
        ) {
            if (session === this@MainActivity.session && !url.isNullOrBlank()) {
                lastKnownUrl = url
            }
        }

        // Sign-in pop-ups need a real second window so authentication can
        // return to the wrapped site and close itself.
        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            return GeckoResult.fromValue(openPopup(uri))
        }
    }

    private val contentDelegate = object : GeckoSession.ContentDelegate {
        override fun onCrash(session: GeckoSession) = recoverContentSession(session, "crashed")

        override fun onKill(session: GeckoSession) = recoverContentSession(session, "was stopped")

        override fun onFirstComposite(session: GeckoSession) {
            if (session === this@MainActivity.session) contentRecoveryAttempts = 0
        }
    }

    private fun recoverContentSession(crashedSession: GeckoSession, reason: String) {
        if (crashedSession !== session) return
        val restoreUrl = lastKnownUrl ?: startUrl()
        Log.w(TAG, "Gecko content process $reason; restoring ${Uri.parse(restoreUrl).host}")
        if (contentRecoveryAttempts >= MAX_CONTENT_RECOVERY_ATTEMPTS) {
            AlertDialog.Builder(this)
                .setTitle("Web player stopped")
                .setMessage("The browser process stopped repeatedly, possibly because the device is low on memory. Close other apps, then retry.")
                .setPositiveButton("Retry") { _, _ ->
                    contentRecoveryAttempts = 0
                    recoverContentSession(crashedSession, reason)
                }
                .setNegativeButton("Close", null)
                .show()
            return
        }
        contentRecoveryAttempts++
        try {
            crashedSession.open(runtime)
            geckoView.setSession(crashedSession)
            crashedSession.loadUri(restoreUrl)
            Toast.makeText(this, "Web page $reason; reloading", Toast.LENGTH_LONG).show()
        } catch (error: RuntimeException) {
            Log.e(TAG, "Could not recover Gecko session", error)
            geckoView.releaseSession()
            this.session = null
            createSession(restoreUrl)
        }
    }

    private fun openPopup(uri: String): GeckoSession {
        popupSession?.let { closePopup() }
        val popup = GeckoSession(sessionSettings())
        popup.permissionDelegate = sitePermissions
        popup.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                popupCanGoBack = canGoBack
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                popupTitle.text = url?.let { Uri.parse(it).host } ?: ""
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                session.loadUri(uri)
                return null
            }
        }
        popup.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                runOnUiThread { closePopup() }
            }

            override fun onCrash(session: GeckoSession) {
                runOnUiThread { dismissCrashedPopup(session) }
            }

            override fun onKill(session: GeckoSession) {
                runOnUiThread { dismissCrashedPopup(session) }
            }
        }
        popupSession = popup
        popupCanGoBack = false
        popupTitle.text = Uri.parse(uri).host ?: ""
        popupView.setSession(popup)
        popupContainer.visibility = View.VISIBLE
        return popup
    }

    private fun closePopup() {
        val popup = popupSession ?: return
        popupSession = null
        popupContainer.visibility = View.GONE
        popupView.releaseSession()
        popup.close()
    }

    private fun dismissCrashedPopup(crashedSession: GeckoSession) {
        if (crashedSession !== popupSession) return
        popupSession = null
        popupContainer.visibility = View.GONE
        popupView.releaseSession()
        Toast.makeText(this, "Sign-in window was stopped; reopen it to continue", Toast.LENGTH_LONG).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            popupSession != null && popupCanGoBack -> popupSession?.goBack()
            popupSession != null -> closePopup()
            canGoBack -> session?.goBack()
            else -> super.onBackPressed()
        }
    }

    private fun showGhostMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menuInflater.inflate(R.menu.ghost_menu, menu)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menu_reload -> session?.reload()
                    R.id.menu_app_settings ->
                        startActivity(Intent(this@MainActivity, StartPageActivity::class.java))
                    R.id.menu_exit -> finish()
                }
                true
            }
            show()
        }
    }

    private fun openPage(url: String) {
        closePopup()
        session?.loadUri(url)
    }

    override fun onResume() {
        super.onResume()
        applyAppearanceSettings()
        updateServiceCommandListener()
        mediaService?.noteActivity()
        // Reload if the start page was changed in Settings.
        val current = session ?: return
        val start = startUrl()
        val guiMode = StartPageSettings.guiHackMode(this)
        if (guiMode != loadedGuiHackMode) {
            closePopup()
            geckoView.releaseSession()
            current.close()
            session = null
            createSession()
        } else if (start != loadedStartUrl) {
            loadedStartUrl = start
            closePopup()
            current.loadUri(start)
        }
        sendExtensionSettings()
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        mediaService?.noteActivity()
        return super.dispatchTouchEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when (intent.action) {
            ACTION_CLEAR_CACHE, ACTION_CLEAR_BROWSER_DATA -> handleBrowserDataAction(intent.action)
        }
    }

    private fun handleBrowserDataAction(action: String?) {
        if (action != ACTION_CLEAR_CACHE && action != ACTION_CLEAR_BROWSER_DATA) return
        val port = extensionPort
        if (port == null) {
            pendingBrowserDataAction = action
            return
        }
        port.postMessage(
            JSONObject()
                .put("type", if (action == ACTION_CLEAR_CACHE) "CLEAR_CACHE" else "CLEAR_BROWSER_DATA")
        )
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            extensionPort = port
            port.setDelegate(portDelegate)
            sendExtensionSettings()
            pendingBrowserDataAction?.let { action ->
                pendingBrowserDataAction = null
                handleBrowserDataAction(action)
            }
        }

        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? = null
    }

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            if (message !is JSONObject) return
            when (message.optString("type")) {
                "MEDIA_STATE" -> {
                    val payload = message.optJSONObject("payload") ?: return
                    mediaService?.updatePlaybackState(
                        title = payload.optString("track", "Unknown"),
                        artist = payload.optString("artist", "Unknown"),
                        artwork = payload.optString("artwork").takeIf { it.isNotBlank() },
                        isPlaying = payload.optBoolean("isPlaying", false),
                        position = payload.optLong("position", 0L)
                    )
                }
                "CLEAR_DATA_RESULT" -> Toast.makeText(
                    this@MainActivity,
                    if (message.optBoolean("success")) "Browser data cleared" else "Could not clear browser data",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            if (extensionPort === port) extensionPort = null
        }
    }

    private fun sendCommand(command: String) {
        if (!StartPageSettings.takePlayerControl(this)) return
        extensionPort?.postMessage(JSONObject().put("type", command))
    }

    private fun sendExtensionSettings() {
        extensionPort?.postMessage(
            JSONObject()
                .put("type", "SETTINGS")
                .put(
                    "guiHackMode",
                    StartPageSettings.guiHackMode(this).name
                )
                .put("forceEnglish", StartPageSettings.forceEnglish(this))
                .put("autoCloseNowPlaying", StartPageSettings.autoCloseNowPlaying(this))
        )
    }

    private fun applyAppearanceSettings() {
        requestedOrientation = if (StartPageSettings.forcePortrait(this)) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val fullscreen = StartPageSettings.fullscreenMode(this) ==
            StartPageSettings.FullscreenMode.ENABLED
        if (fullscreen) {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
        val background = if (StartPageSettings.amoledTheme(this)) 0xFF000000.toInt() else 0xFF121212.toInt()
        findViewById<View>(R.id.top_bar).setBackgroundColor(background)
        findViewById<View>(R.id.main_root).setBackgroundColor(background)
    }

    override fun onDestroy() {
        mediaService?.setCommandListener(null)
        mediaService?.setStoppedListener(null)
        if (serviceBound) unbindService(serviceConnection)
        extensionPort?.disconnect()
        extensionPort = null
        closePopup()
        session?.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_URL = "com.ghost.app.START_URL"
        const val ACTION_CLEAR_CACHE = "com.ghost.app.CLEAR_CACHE"
        const val ACTION_CLEAR_BROWSER_DATA = "com.ghost.app.CLEAR_BROWSER_DATA"
        private const val EXTENSION_URI = "resource://android/assets/extension/"
        private const val EXTENSION_ID = "ghost-bridge@example.com"
        private const val NATIVE_APP = "ghost"
        private const val TAG = "Ghost"
        private const val MAX_CONTENT_RECOVERY_ATTEMPTS = 2
    }
}

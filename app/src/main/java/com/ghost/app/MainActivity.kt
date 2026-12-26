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
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.Toolbar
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
    private lateinit var loadingOverlay: View
    private lateinit var errorOverlay: View
    private lateinit var errorMessage: TextView
    private lateinit var popupContainer: View
    private lateinit var popupView: GeckoView
    private lateinit var popupTitle: TextView
    private var popupSession: GeckoSession? = null
    private var popupCanGoBack = false
    private var loadedStartUrl: String? = null
    private lateinit var runtime: org.mozilla.geckoview.GeckoRuntime
    private var session: GeckoSession? = null
    private var extensionPort: WebExtension.Port? = null
    private var mediaService: GhostMediaService? = null
    private var serviceBound = false

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                bindMediaService()
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? GhostMediaService.LocalBinder ?: return
            mediaService = binder.getService()
            mediaService?.setCommandListener(::sendCommand)
            serviceBound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mediaService?.setCommandListener(null)
            mediaService = null
            serviceBound = false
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
        loadingOverlay = findViewById(R.id.loading_overlay)
        errorOverlay = findViewById(R.id.error_overlay)
        errorMessage = findViewById(R.id.error_message)
        findViewById<Button>(R.id.retry_button).setOnClickListener {
            errorOverlay.visibility = View.GONE
            loadingOverlay.visibility = View.VISIBLE
            if (session != null) {
                session?.reload()
            } else {
                loadExtensionAndSession()
            }
        }
        popupContainer = findViewById(R.id.popup_container)
        popupView = findViewById(R.id.popup_view)
        popupTitle = findViewById(R.id.popup_title)
        findViewById<Button>(R.id.popup_close).setOnClickListener { closePopup() }
        val topBar = findViewById<Toolbar>(R.id.top_bar)
        topBar.setNavigationOnClickListener { showGhostMenu(it) }
        runtime = (application as GhostApplication).geckoRuntime
        loadExtensionAndSession()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            bindMediaService()
        }
    }

    private fun bindMediaService() {
        // Media controls are optional; never let them take the app down.
        try {
            val serviceIntent = Intent(this, GhostMediaService::class.java)
            ContextCompat.startForegroundService(this, serviceIntent)
            serviceBound = bindService(
                Intent(this, GhostMediaService::class.java)
                    .setAction(GhostMediaService.ACTION_LOCAL_BIND),
                serviceConnection,
                Context.BIND_AUTO_CREATE
            )
        } catch (e: Exception) {
            Log.e(TAG, "Could not start media service", e)
        }
    }

    private fun showLastCrashIfAny() {
        val file = GhostApplication.crashFile(this)
        if (!file.exists()) return
        val trace = file.readText()
        file.delete()
        AlertDialog.Builder(this)
            .setTitle("Ghost crashed last time")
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
        .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
        .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
        .build()

    private fun createSession() {
        if (session != null) return
        val start = startUrl()
        loadedStartUrl = start
        showLoading()
        session = GeckoSession(sessionSettings()).apply {
            permissionDelegate = sitePermissions
            navigationDelegate = navigation
            open(runtime)
            geckoView.setSession(this)
            loadUri(start)
        }
    }

    private fun showLoading() {
        if (!::loadingOverlay.isInitialized) return
        runOnUiThread {
            errorOverlay.visibility = View.GONE
            loadingOverlay.visibility = View.VISIBLE
            loadingOverlay.postDelayed({
                if (loadingOverlay.visibility == View.VISIBLE) showLoadError()
            }, 20_000L)
        }
    }

    private fun hideLoading() {
        if (!::loadingOverlay.isInitialized) return
        runOnUiThread { loadingOverlay.visibility = View.GONE }
    }

    private fun showLoadError() {
        if (!::errorOverlay.isInitialized) return
        runOnUiThread {
            loadingOverlay.visibility = View.GONE
            errorOverlay.visibility = View.VISIBLE
        }
    }

    private fun startUrl(): String {
        val candidate = intent.getStringExtra(EXTRA_START_URL)
            ?: StartPageSettings.get(this)
        return StartPageSettings.normalize(candidate) ?: StartPageSettings.DEFAULT_URL
    }

    // Generic web media wrappers need DRM and audible autoplay to play media.
    private val sitePermissions = object : GeckoSession.PermissionDelegate {
        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission
        ): GeckoResult<Int> {
            val allowed = when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> true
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
            val location = url ?: return
            runOnUiThread {
                hideLoading()
                errorOverlay.visibility = View.GONE
            }
        }

        // Sign-in pop-ups need a real second window so authentication can
        // return to the wrapped site and close itself.
        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            return GeckoResult.fromValue(openPopup(uri))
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
                val host = url?.let { Uri.parse(it).host?.lowercase() }
                if (host != null && host != "accounts.spotify.com" &&
                    (host == "open.spotify.com" || host.endsWith(".spotify.com"))
                ) {
                    runOnUiThread {
                        closePopup()
                        showLoading()
                        this@MainActivity.session?.loadUri(url)
                    }
                }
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
                    R.id.menu_reload -> {
                        showLoading()
                        session?.reload()
                    }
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
        showLoading()
        session?.loadUri(url)
    }

    override fun onResume() {
        super.onResume()
        // Reload if the start page was changed in Settings.
        val current = session ?: return
        val start = startUrl()
        if (start != loadedStartUrl) {
            loadedStartUrl = start
            closePopup()
            showLoading()
            current.loadUri(start)
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            extensionPort = port
            port.setDelegate(portDelegate)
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
            if (message.optString("type") != "MEDIA_STATE") return
            val payload = message.optJSONObject("payload") ?: return
            mediaService?.updatePlaybackState(
                title = payload.optString("track", "Unknown"),
                artist = payload.optString("artist", "Unknown"),
                artwork = payload.optString("artwork").takeIf { it.isNotBlank() },
                isPlaying = payload.optBoolean("isPlaying", false),
                position = payload.optLong("position", 0L)
            )
        }

        override fun onDisconnect(port: WebExtension.Port) {
            if (extensionPort === port) extensionPort = null
        }
    }

    private fun sendCommand(command: String) {
        extensionPort?.postMessage(JSONObject().put("type", command))
    }

    override fun onDestroy() {
        mediaService?.setCommandListener(null)
        if (serviceBound) unbindService(serviceConnection)
        extensionPort?.disconnect()
        extensionPort = null
        closePopup()
        session?.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_URL = "com.ghost.app.START_URL"
        private const val EXTENSION_URI = "resource://android/assets/extension/"
        private const val EXTENSION_ID = "ghost-bridge@example.com"
        private const val NATIVE_APP = "ghost"
        private const val TAG = "Ghost"
    }
}

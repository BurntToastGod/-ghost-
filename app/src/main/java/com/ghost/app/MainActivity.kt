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
import android.widget.EditText
import android.widget.ImageButton
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

class MainActivity : AppCompatActivity() {
    private lateinit var settingsDrawer: View
    private lateinit var menuScrim: View
    private lateinit var startUrlEdit: EditText
    private lateinit var desktopModeSwitch: SwitchCompat
    private lateinit var privateModeSwitch: SwitchCompat
    private lateinit var preferences: SharedPreferences
    private lateinit var geckoView: GeckoView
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

        geckoView = findViewById(R.id.gecko_view)
        preferences = getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        setupSettingsDrawer()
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
        val serviceIntent = Intent(this, GhostMediaService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        serviceBound = bindService(
            serviceIntent.setAction(GhostMediaService.ACTION_LOCAL_BIND),
            serviceConnection,
            Context.BIND_AUTO_CREATE
        )
    }

    private fun setupSettingsDrawer() {
        settingsDrawer = findViewById(R.id.settings_drawer)
        menuScrim = findViewById(R.id.menu_scrim)
        startUrlEdit = findViewById(R.id.start_url)
        desktopModeSwitch = findViewById(R.id.desktop_mode)
        privateModeSwitch = findViewById(R.id.private_mode)

        startUrlEdit.setText(
            preferences.getString(
                KEY_START_URL,
                intent.getStringExtra(EXTRA_START_URL) ?: DEFAULT_START_URL
            )
        )
        desktopModeSwitch.isChecked = preferences.getBoolean(KEY_DESKTOP_MODE, true)
        privateModeSwitch.isChecked = preferences.getBoolean(KEY_PRIVATE_MODE, false)

        findViewById<ImageButton>(R.id.menu_button).setOnClickListener {
            openSettingsDrawer()
        }
        menuScrim.setOnClickListener { closeSettingsDrawer() }
        findViewById<View>(R.id.apply_settings).setOnClickListener {
            applySettings()
        }
    }

    private fun openSettingsDrawer() {
        startUrlEdit.setText(
            preferences.getString(
                KEY_START_URL,
                intent.getStringExtra(EXTRA_START_URL) ?: DEFAULT_START_URL
            )
        )
        desktopModeSwitch.isChecked = preferences.getBoolean(KEY_DESKTOP_MODE, true)
        privateModeSwitch.isChecked = preferences.getBoolean(KEY_PRIVATE_MODE, false)
        menuScrim.visibility = View.VISIBLE
        settingsDrawer.visibility = View.VISIBLE
    }

    private fun closeSettingsDrawer() {
        settingsDrawer.visibility = View.GONE
        menuScrim.visibility = View.GONE
    }

    private fun applySettings() {
        val candidate = startUrlEdit.text.toString().trim()
        val normalizedUrl = normalizeStartUrl(candidate)

        preferences.edit()
            .putString(KEY_START_URL, normalizedUrl)
            .putBoolean(KEY_DESKTOP_MODE, desktopModeSwitch.isChecked)
            .putBoolean(KEY_PRIVATE_MODE, privateModeSwitch.isChecked)
            .apply()

        startUrlEdit.setText(normalizedUrl)
        closeSettingsDrawer()
        session?.close()
        createSession()
    }

    private fun loadExtensionAndSession() {
        val extension = WebExtension(
            EXTENSION_ID,
            "resource://android/assets/extension/",
            WebExtension.Flags.ALLOW_CONTENT_MESSAGING
        )
        runtime.webExtensionController
            .ensureBuiltIn(
                extension.id,
                extension.url
            )
            .accept(
                { extension ->
                    extension?.setMessageDelegate(messageDelegate, NATIVE_APP)
                    runOnUiThread { createSession() }
                },
                { error ->
                    Log.e(TAG, "Extension installation failed", error)
                }
            )
    }

    private fun createSession() {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(preferences.getBoolean(KEY_PRIVATE_MODE, false))
            .viewportMode(
                if (preferences.getBoolean(KEY_DESKTOP_MODE, true)) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                }
            )
            .build()

        session = GeckoSession(settings).apply {
            open(runtime)
            geckoView.setSession(this)
            loadUri(startUrl())
        }
    }

    private fun startUrl(): String {
        val candidate = intent.getStringExtra(EXTRA_START_URL) ?: DEFAULT_START_URL
        val preferenceUrl = preferences.getString(KEY_START_URL, candidate)
        return normalizeStartUrl(preferenceUrl ?: candidate)
    }

    private fun normalizeStartUrl(candidate: String): String {
        val uri = Uri.parse(candidate)
        val scheme = uri.scheme
        return if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
            uri.toString()
        } else {
            DEFAULT_START_URL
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
        override fun onPortMessage(message: JSONObject, port: WebExtension.Port) {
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

    override fun onBackPressed() {
        if (settingsDrawer.visibility == View.VISIBLE) {
            closeSettingsDrawer()
            return
        }
        session?.let {
            if (it.canGoBack) {
                it.goBack()
                return
            }
        }
        super.onBackPressed()
    }

    override fun onDestroy() {
        mediaService?.setCommandListener(null)
        if (serviceBound) unbindService(serviceConnection)
        extensionPort?.disconnect()
        extensionPort = null
        session?.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_URL = "com.ghost.app.START_URL"
        private const val DEFAULT_START_URL = "https://example.com"
        private const val PREFERENCES_NAME = "ghost_preferences"
        private const val KEY_START_URL = "start_url"
        private const val KEY_DESKTOP_MODE = "desktop_mode"
        private const val KEY_PRIVATE_MODE = "private_mode"
        private const val EXTENSION_ID = "ghost-bridge@example.com"
        private const val NATIVE_APP = "ghost"
        private const val TAG = "Ghost"
    }
}

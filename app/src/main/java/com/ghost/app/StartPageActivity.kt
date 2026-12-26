package com.ghost.app

import android.content.pm.ActivityInfo
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class StartPageActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private lateinit var customUrl: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
        }
        scroll.addView(content)
        setContentView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        title = getString(R.string.app_settings)
        buildSettings()
        applyOrientation()
    }

    override fun onResume() {
        super.onResume()
        applyOrientation()
    }

    private fun buildSettings() {
        section("Main Screen")
        label("Start page")
        customUrl = EditText(this).apply {
            setSingleLine(true)
            hint = StartPageSettings.DEFAULT_URL
            setText(StartPageSettings.get(this@StartPageActivity))
        }
        content.addView(customUrl, matchWrap())
        action("Save start page") {
            val url = StartPageSettings.normalize(customUrl.text.toString())
            if (url == null) {
                customUrl.error = "Enter a valid HTTP or HTTPS address"
            } else {
                StartPageSettings.set(this, url)
                Toast.makeText(this, "Start page saved", Toast.LENGTH_SHORT).show()
            }
        }
        label("Sign-in and account options are provided by the official Spotify page in the browser.")

        section("Player Settings")
        spinner(
            "AutoPlay Mode",
            listOf("Disabled"),
            0
        )
        toggle("Auto-close \"Now Playing\" view", StartPageSettings.autoCloseNowPlaying(this)) {
            StartPageSettings.setAutoCloseNowPlaying(this, it)
        }
        toggle("Take Player Control", StartPageSettings.takePlayerControl(this)) {
            StartPageSettings.setTakePlayerControl(this, it)
        }

        section("Appearance")
        spinner(
            "GUI Hack Mode",
            listOf("Mobile CSS+JS", "Wide Window", "None"),
            StartPageSettings.guiHackMode(this).ordinal
        ) {
            StartPageSettings.setGuiHackMode(this, StartPageSettings.GuiHackMode.entries[it])
        }
        toggle("Controls + Android Auto", StartPageSettings.androidAuto(this)) {
            StartPageSettings.setAndroidAuto(this, it)
        }
        toggle("Amoled Theme", StartPageSettings.amoledTheme(this)) {
            StartPageSettings.setAmoledTheme(this, it)
        }
        spinner(
            "Full screen mode",
            listOf("Disabled", "Enabled"),
            StartPageSettings.fullscreenMode(this).ordinal
        ) {
            StartPageSettings.setFullscreenMode(this, StartPageSettings.FullscreenMode.entries[it])
        }
        label("Changes to the options above require a manual service restart.")

        section("System Settings")
        disabledToggle(
            "Enable MITM Proxy Mode",
            false,
            "Disabled because HTTPS interception could expose sign-in credentials and private data."
        )
        action("Empty Cache") { requestBrowserDataClear(cacheOnly = true) }
        label("Useful if you notice slowdowns in navigation")
        action("Empty Cache and Login Data") {
            confirmClearLoginData()
        }
        label("Clear all data and log out")
        toggle("Stop service by swiping in recent apps list", StartPageSettings.stopOnRecentSwipe(this)) {
            StartPageSettings.setStopOnRecentSwipe(this, it)
        }
        timerSpinner("Auto Shutdown after inactivity", StartPageSettings.inactivityTimer(this)) {
            StartPageSettings.setInactivityTimer(this, it)
        }
        timerSpinner("Playback Sleep timer", StartPageSettings.sleepTimer(this)) {
            StartPageSettings.setSleepTimer(this, it)
        }
        toggle("Force portrait orientation", StartPageSettings.forcePortrait(this)) {
            StartPageSettings.setForcePortrait(this, it)
            applyOrientation()
        }
        toggle("Force English Browser", StartPageSettings.forceEnglish(this)) {
            StartPageSettings.setForceEnglish(this, it)
        }
        label("Can help with regional language differences; sites may still choose language from your account or region.")

        section("Triggered Actions")
        toggle("Play when Headphones are Plugged in", StartPageSettings.playOnHeadphones(this)) {
            StartPageSettings.setPlayOnHeadphones(this, it)
        }
        toggle("Stop when Headphones are Unplugged", StartPageSettings.stopOnHeadphonesDisconnect(this)) {
            StartPageSettings.setStopOnHeadphonesDisconnect(this, it)
        }
        toggle("Play when Bluetooth is Connected", StartPageSettings.playOnBluetooth(this)) {
            StartPageSettings.setPlayOnBluetooth(this, it)
        }
        toggle("Stop when Bluetooth is Disconnected", StartPageSettings.stopOnBluetoothDisconnect(this)) {
            StartPageSettings.setStopOnBluetoothDisconnect(this, it)
        }
    }

    private fun section(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(24), 0, dp(8))
        }, matchWrap())
    }

    private fun label(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            alpha = 0.75f
            setPadding(0, dp(4), 0, dp(8))
        }, matchWrap())
    }

    private fun toggle(
        text: String,
        checked: Boolean,
        changed: (Boolean) -> Unit
    ) {
        content.addView(SwitchCompat(this).apply {
            this.text = text
            isChecked = checked
            setPadding(0, dp(10), 0, dp(10))
            setOnCheckedChangeListener { _, isChecked -> changed(isChecked) }
        }, matchWrap())
    }

    private fun disabledToggle(text: String, checked: Boolean, explanation: String) {
        content.addView(SwitchCompat(this).apply {
            this.text = text
            isChecked = checked
            isEnabled = false
        }, matchWrap())
        label(explanation)
    }

    private fun spinner(
        title: String,
        choices: List<String>,
        selected: Int,
        changed: ((Int) -> Unit)? = null
    ) {
        label(title)
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@StartPageActivity,
                android.R.layout.simple_spinner_dropdown_item,
                choices
            )
            setSelection(selected.coerceIn(choices.indices))
        }
        if (changed != null) {
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) = changed(position)

                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            }
        }
        content.addView(spinner, matchWrap())
    }

    private fun timerSpinner(
        title: String,
        selected: StartPageSettings.TimerMode,
        changed: (StartPageSettings.TimerMode) -> Unit
    ) {
        spinner(
            title,
            listOf("Disabled", "5 minutes", "10 minutes", "30 minutes", "60 minutes"),
            selected.ordinal
        ) {
            changed(StartPageSettings.TimerMode.entries[it])
        }
    }

    private fun action(text: String, perform: () -> Unit) {
        content.addView(Button(this).apply {
            this.text = text
            setOnClickListener { perform() }
        }, matchWrap())
    }

    private fun requestBrowserDataClear(cacheOnly: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = if (cacheOnly) MainActivity.ACTION_CLEAR_CACHE else MainActivity.ACTION_CLEAR_BROWSER_DATA
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun confirmClearLoginData() {
        AlertDialog.Builder(this)
            .setTitle("Clear cache and login data?")
            .setMessage("This removes cached browser data, cookies, and site storage. You will be signed out.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Clear") { _, _ ->
                requestBrowserDataClear(cacheOnly = false)
            }
            .show()
    }

    private fun applyOrientation() {
        requestedOrientation = if (StartPageSettings.forcePortrait(this)) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

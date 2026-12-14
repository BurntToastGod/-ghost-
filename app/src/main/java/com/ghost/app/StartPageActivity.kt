package com.ghost.app

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class StartPageActivity : AppCompatActivity() {
    private lateinit var group: RadioGroup
    private lateinit var customButton: RadioButton
    private lateinit var customUrl: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_start_page)
        // targetSdk 35 draws edge-to-edge; keep content clear of the status and navigation bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        title = getString(R.string.app_settings)

        group = findViewById(R.id.start_page_group)
        customButton = findViewById(R.id.option_custom)
        customUrl = findViewById(R.id.custom_url)

        val current = StartPageSettings.get(this)
        var matched = false
        StartPageSettings.PRESETS.forEachIndexed { index, (label, url) ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                tag = url
                textSize = 16f
            }
            group.addView(button, index)
            if (url == current) {
                button.isChecked = true
                matched = true
            }
        }
        if (!matched) {
            customButton.isChecked = true
            customUrl.setText(current)
        }
        updateCustomField()
        group.setOnCheckedChangeListener { _, _ -> updateCustomField() }

        findViewById<Button>(R.id.save).setOnClickListener { save() }
        findViewById<Button>(R.id.reset).setOnClickListener {
            StartPageSettings.set(this, StartPageSettings.DEFAULT_URL)
            Toast.makeText(this, R.string.start_page_reset, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun updateCustomField() {
        customUrl.isEnabled = customButton.isChecked
        if (customButton.isChecked) customUrl.requestFocus()
    }

    private fun save() {
        val checked = findViewById<RadioButton>(group.checkedRadioButtonId)
        val url = if (checked == customButton) {
            StartPageSettings.normalize(customUrl.text.toString())
        } else {
            checked?.tag as? String
        }
        if (url == null) {
            customUrl.error = getString(R.string.start_page_invalid)
            return
        }
        StartPageSettings.set(this, url)
        Toast.makeText(this, getString(R.string.start_page_saved, url), Toast.LENGTH_SHORT).show()
        finish()
    }
}

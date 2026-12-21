package com.burnttoastgod.flashlight

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var cameraManager: CameraManager
    private lateinit var statusText: TextView
    private lateinit var detailText: TextView
    private lateinit var capabilityText: TextView
    private lateinit var torchButton: Button
    private lateinit var brightnessSeekBar: SeekBar

    private var cameraId: String? = null
    private var maxTorchStrength = 1
    private var torchOn = false
    private var requestedTorchOn = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) {
                torchOn = enabled
                updateTorchUi()
            }
        }

        override fun onTorchModeUnavailable(id: String) {
            if (id == cameraId) {
                torchOn = false
                updateTorchUi()
                showStatus("Flash unavailable", "Another app or the camera is using the flash.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        statusText = findViewById(R.id.statusText)
        detailText = findViewById(R.id.detailText)
        capabilityText = findViewById(R.id.capabilityText)
        torchButton = findViewById(R.id.torchButton)
        brightnessSeekBar = findViewById(R.id.brightnessSeekBar)

        torchButton.setOnClickListener {
            if (torchOn) turnTorchOff() else requestTorchOn()
        }
        brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser && torchOn && maxTorchStrength > 1) {
                    setTorchStrength(progressToStrength(progress))
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })

        cameraManager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
    }

    private fun findTorchCamera(): Boolean {
        try {
            val candidates = cameraManager.cameraIdList.mapNotNull { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                if (characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                    val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                    id to (facing == CameraCharacteristics.LENS_FACING_BACK)
                } else {
                    null
                }
            }
            cameraId = candidates.firstOrNull { it.second }?.first ?: candidates.firstOrNull()?.first
            if (cameraId == null) {
                showStatus("No flash found", "This device doesn't have a camera flash.")
                setControlsEnabled(false)
                return false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                maxTorchStrength = cameraManager
                    .getCameraCharacteristics(cameraId!!)
                    .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
                    ?.coerceAtLeast(1) ?: 1
            }
            val supportsDimming = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                maxTorchStrength > 1
            brightnessSeekBar.isEnabled = supportsDimming
            capabilityText.text = if (supportsDimming) {
                "Adjust brightness while the flashlight is on"
            } else {
                "This device supports on/off only; brightness control isn't available"
            }
            return true
        } catch (exception: CameraAccessException) {
            showStatus("Can't access the flash", exception.localizedMessage ?: "Try again later.")
            setControlsEnabled(false)
        } catch (exception: SecurityException) {
            showStatus("Can't access the flash", "Check camera permission in your device settings.")
            setControlsEnabled(false)
        }
        return false
    }

    private fun requestTorchOn() {
        requestedTorchOn = true
        if (checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            turnTorchOn()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_REQUEST)
        }
    }

    private fun turnTorchOn() {
        requestedTorchOn = false
        if (cameraId == null && !findTorchCamera()) return
        val id = cameraId ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxTorchStrength > 1) {
                cameraManager.turnOnTorchWithStrengthLevel(id, progressToStrength(brightnessSeekBar.progress))
            } else {
                cameraManager.setTorchMode(id, true)
            }
        } catch (exception: CameraAccessException) {
            showStatus("Couldn't turn on", exception.localizedMessage ?: "The flash is temporarily unavailable.")
        } catch (exception: SecurityException) {
            showStatus("Camera permission needed", "Allow camera access to use the flash.")
        } catch (exception: IllegalArgumentException) {
            showStatus("Brightness unavailable", "This device couldn't apply the selected brightness.")
        }
    }

    private fun turnTorchOff() {
        val id = cameraId ?: return
        requestedTorchOn = false
        try {
            cameraManager.setTorchMode(id, false)
        } catch (exception: CameraAccessException) {
            showStatus("Couldn't turn off", exception.localizedMessage ?: "The flash is temporarily unavailable.")
        } catch (exception: SecurityException) {
            showStatus("Camera permission needed", "Allow camera access to control the flash.")
        }
    }

    private fun setTorchStrength(strength: Int) {
        val id = cameraId ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            cameraManager.turnOnTorchWithStrengthLevel(id, strength)
        } catch (exception: CameraAccessException) {
            showStatus("Couldn't change brightness", exception.localizedMessage ?: "The flash is temporarily unavailable.")
        } catch (exception: SecurityException) {
            showStatus("Camera permission needed", "Allow camera access to adjust brightness.")
        } catch (exception: IllegalArgumentException) {
            showStatus("Brightness unavailable", "This device couldn't apply the selected brightness.")
        }
    }

    private fun progressToStrength(progress: Int): Int {
        if (maxTorchStrength <= 1) return 1
        return 1 + ((progress.coerceIn(0, 100) * (maxTorchStrength - 1)) / 100)
    }

    private fun updateTorchUi() {
        if (torchOn) {
            showStatus("Flashlight is on", "Tap the button to switch it off.")
        } else {
            showStatus("Ready when you are", "Uses your phone's camera flash")
        }
        torchButton.text = if (torchOn) "TURN OFF" else "TURN ON"
        torchButton.contentDescription = if (torchOn) "Turn flashlight off" else "Turn flashlight on"
    }

    private fun showStatus(status: String, detail: String) {
        statusText.text = status
        detailText.text = detail
    }

    private fun setControlsEnabled(enabled: Boolean) {
        torchButton.isEnabled = enabled
        brightnessSeekBar.isEnabled = enabled && maxTorchStrength > 1 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }

    override fun onStop() {
        if (torchOn) turnTorchOff()
        super.onStop()
    }

    override fun onDestroy() {
        cameraManager.unregisterTorchCallback(torchCallback)
        super.onDestroy()
    }

    @Deprecated("Use the permission result API")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && requestedTorchOn) {
                turnTorchOn()
            } else {
                requestedTorchOn = false
                showStatus("Camera permission needed", "Allow camera access to use the flash.")
            }
        }
    }

    private companion object {
        const val CAMERA_PERMISSION_REQUEST = 100
    }
}

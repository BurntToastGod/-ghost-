package com.ghost.app

import android.app.Application
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class GhostApplication : Application() {
    lateinit var geckoRuntime: GeckoRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
        val settings = GeckoRuntimeSettings.Builder()
            .consoleOutput(true)
            .build()
        geckoRuntime = GeckoRuntime.create(this, settings)
    }
}

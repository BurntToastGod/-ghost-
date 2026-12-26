package com.ghost.app

import android.app.Application
import android.content.Context
import android.util.Log
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import java.io.File

class GhostApplication : Application() {

    // Created on first use from MainActivity only. GeckoView starts its own
    // child processes, and each one runs Application.onCreate(); creating the
    // runtime here made those processes start a second Gecko and crash.
    val geckoRuntime: GeckoRuntime by lazy {
        val settings = GeckoRuntimeSettings.Builder()
            .consoleOutput(true)
            .lowMemoryDetection(true)
            .build()
        GeckoRuntime.create(this, settings)
    }

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        NotificationHelper.createChannel(this)
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                crashFile(this).writeText(Log.getStackTraceString(error))
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        fun crashFile(context: Context) = File(context.filesDir, "last_crash.txt")
    }
}

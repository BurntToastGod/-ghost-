package com.ghost.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class MediaCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, GhostMediaService::class.java)
            .setAction(GhostMediaService.ACTION_COMMAND)
            .putExtra(
                GhostMediaService.EXTRA_COMMAND,
                intent.getStringExtra(GhostMediaService.EXTRA_COMMAND)
            )
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}

package com.ghost.app

import android.app.Notification
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.MediaBrowserServiceCompat

class GhostMediaService : MediaBrowserServiceCompat() {
    private val binder = LocalBinder()
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var commandListener: ((String) -> Unit)? = null
    private var stoppedListener: (() -> Unit)? = null
    private var isPlaying = false
    private var currentTitle: String? = null
    private var currentArtist: String? = null
    private val timerHandler = Handler(Looper.getMainLooper())
    private var sleepRunnable: Runnable? = null
    private var inactivityRunnable: Runnable? = null
    private var connectionReceiverRegistered = false

    inner class LocalBinder : Binder() {
        fun getService(): GhostMediaService = this@GhostMediaService
    }

    fun setCommandListener(listener: ((String) -> Unit)?) {
        commandListener = listener
    }

    fun setStoppedListener(listener: (() -> Unit)?) {
        stoppedListener = listener
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        mediaSession = MediaSessionCompat(this, "GhostSession").apply {
            setCallback(mediaCallback)
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = StartPageSettings.androidAuto(this@GhostMediaService)
        }
        sessionToken = mediaSession.sessionToken
        registerConnectionReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                StartPageSettings.setServiceRunning(this, true)
                startForeground(NOTIFICATION_ID, buildNotification())
                scheduleInactivityShutdown()
            }
            ACTION_STOP -> {
                stopService()
                return START_NOT_STICKY
            }
            ACTION_COMMAND -> {
                startForeground(NOTIFICATION_ID, buildNotification(isPlaying = isPlaying))
                handleCommand(intent.getStringExtra(EXTRA_COMMAND))
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return if (intent?.action == ACTION_LOCAL_BIND) binder else super.onBind(intent)
    }

    private val mediaCallback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            handleCommand(COMMAND_PLAY)
        }

        override fun onPause() {
            handleCommand(COMMAND_PAUSE)
        }

        override fun onSkipToNext() {
            handleCommand(COMMAND_NEXT)
        }

        override fun onSkipToPrevious() {
            handleCommand(COMMAND_PREVIOUS)
        }

        override fun onSeekTo(pos: Long) {
            Log.d(TAG, "Seeking is not supported by the active web media element")
        }
    }

    fun updatePlaybackState(
        title: String,
        artist: String,
        artwork: String?,
        isPlaying: Boolean,
        position: Long
    ) {
        val wasPlaying = this.isPlaying
        this.isPlaying = isPlaying
        currentTitle = title
        currentArtist = artist
        mediaSession.isActive = StartPageSettings.androidAuto(this)

        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ART_URI, artwork)
                .build()
        )

        val state = if (isPlaying) {
            PlaybackStateCompat.STATE_PLAYING
        } else {
            PlaybackStateCompat.STATE_PAUSED
        }
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setState(state, position, 1.0f)
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                )
                .build()
        )
        startForeground(NOTIFICATION_ID, buildNotification(title, artist, isPlaying))
        if (wasPlaying != isPlaying) {
            updateSleepTimer(isPlaying)
            scheduleInactivityShutdown()
        }
    }

    fun applySettings() {
        mediaSession.isActive = StartPageSettings.androidAuto(this)
        startForeground(NOTIFICATION_ID, buildNotification(isPlaying = isPlaying))
        scheduleInactivityShutdown()
        updateSleepTimer(isPlaying)
    }

    private fun handleCommand(command: String?) {
        val action = command ?: return
        when (action) {
            COMMAND_PLAY_PAUSE -> {
                isPlaying = !isPlaying
                if (isPlaying) requestAudioFocus() else abandonAudioFocus()
                updateLocalPlaybackState()
                updateSleepTimer(isPlaying)
                scheduleInactivityShutdown()
                commandListener?.invoke(action)
            }
            COMMAND_PLAY -> {
                isPlaying = true
                requestAudioFocus()
                updateLocalPlaybackState()
                updateSleepTimer(true)
                scheduleInactivityShutdown()
                commandListener?.invoke(action)
            }
            COMMAND_PAUSE -> {
                isPlaying = false
                abandonAudioFocus()
                updateLocalPlaybackState()
                updateSleepTimer(false)
                scheduleInactivityShutdown()
                commandListener?.invoke(action)
            }
            COMMAND_NEXT, COMMAND_PREVIOUS -> commandListener?.invoke(action)
        }
    }

    private fun updateLocalPlaybackState() {
        val state = if (isPlaying) {
            PlaybackStateCompat.STATE_PLAYING
        } else {
            PlaybackStateCompat.STATE_PAUSED
        }
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                )
                .build()
        )
        startForeground(NOTIFICATION_ID, buildNotification(isPlaying = isPlaying))
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                { focusChange ->
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS) handleCommand(COMMAND_PLAY_PAUSE)
                },
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
            return
        }

        if (audioFocusRequest == null) {
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener { focusChange ->
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS && isPlaying) {
                        handleCommand(COMMAND_PLAY_PAUSE)
                    }
                }
                .build()
        }
        audioFocusRequest?.let(audioManager::requestAudioFocus)
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let(audioManager::abandonAudioFocusRequest)
        }
    }

    private fun buildNotification(
        title: String = currentTitle ?: getString(R.string.app_name),
        artist: String = currentArtist ?: getString(R.string.media_ready),
        isPlaying: Boolean = false
    ): Notification {
        val activityIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val playPauseIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }

        val builder = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText(getString(R.string.this_phone))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
        if (StartPageSettings.androidAuto(this)) {
            builder
                .addAction(
                    android.R.drawable.ic_media_previous,
                    getString(R.string.previous),
                    commandPendingIntent(COMMAND_PREVIOUS, 2)
                )
                .addAction(
                    playPauseIcon,
                    if (isPlaying) getString(R.string.pause) else getString(R.string.play),
                    commandPendingIntent(if (isPlaying) COMMAND_PAUSE else COMMAND_PLAY, 1)
                )
                .addAction(
                    android.R.drawable.ic_media_next,
                    getString(R.string.next),
                    commandPendingIntent(COMMAND_NEXT, 3)
                )
                .setStyle(
                    androidx.media.app.NotificationCompat.MediaStyle()
                        .setMediaSession(mediaSession.sessionToken)
                        .setShowActionsInCompactView(0, 1, 2)
                )
        }
        return builder.build()
    }

    private fun commandPendingIntent(command: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MediaCommandReceiver::class.java)
            .putExtra(EXTRA_COMMAND, command)
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot = BrowserRoot("root", null)

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        result.sendResult(mutableListOf())
    }

    override fun onDestroy() {
        commandListener = null
        stoppedListener = null
        timerHandler.removeCallbacksAndMessages(null)
        if (connectionReceiverRegistered) {
            unregisterReceiver(connectionReceiver)
            connectionReceiverRegistered = false
        }
        StartPageSettings.setServiceRunning(this, false)
        abandonAudioFocus()
        mediaSession.isActive = false
        mediaSession.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (StartPageSettings.stopOnRecentSwipe(this)) stopService()
        super.onTaskRemoved(rootIntent)
    }

    fun noteActivity() {
        scheduleInactivityShutdown()
    }

    private fun stopService() {
        isPlaying = false
        abandonAudioFocus()
        mediaSession.isActive = false
        updateSleepTimer(false)
        StartPageSettings.setServiceRunning(this, false)
        stoppedListener?.invoke()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun scheduleInactivityShutdown() {
        inactivityRunnable?.let(timerHandler::removeCallbacks)
        inactivityRunnable = null
        if (isPlaying) return
        val minutes = StartPageSettings.inactivityTimer(this).minutes
        if (minutes == 0) return
        val runnable = Runnable { stopService() }
        inactivityRunnable = runnable
        timerHandler.postDelayed(runnable, minutes * 60_000L)
    }

    private fun updateSleepTimer(playing: Boolean) {
        sleepRunnable?.let(timerHandler::removeCallbacks)
        sleepRunnable = null
        val minutes = StartPageSettings.sleepTimer(this).minutes
        if (!playing || minutes == 0) return
        val runnable = Runnable { handleCommand(COMMAND_PAUSE) }
        sleepRunnable = runnable
        timerHandler.postDelayed(runnable, minutes * 60_000L)
    }

    private fun registerConnectionReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        try {
            ContextCompat.registerReceiver(this, connectionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            connectionReceiverRegistered = true
        } catch (error: SecurityException) {
            Log.w(TAG, "Bluetooth connection triggers are unavailable without Bluetooth permission", error)
        }
    }

    private val connectionReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_HEADSET_PLUG -> when (intent.getIntExtra("state", -1)) {
                    1 -> if (StartPageSettings.playOnHeadphones(context)) handleCommand(COMMAND_PLAY)
                    0 -> if (StartPageSettings.stopOnHeadphonesDisconnect(context)) {
                        handleCommand(COMMAND_PAUSE)
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED ->
                    if (StartPageSettings.playOnBluetooth(context)) handleCommand(COMMAND_PLAY)
                BluetoothDevice.ACTION_ACL_DISCONNECTED ->
                    if (StartPageSettings.stopOnBluetoothDisconnect(context)) {
                        handleCommand(COMMAND_PAUSE)
                    }
            }
        }
    }

    companion object {
        const val ACTION_LOCAL_BIND = "com.ghost.app.LOCAL_BIND"
        const val ACTION_COMMAND = "com.ghost.app.MEDIA_COMMAND"
        const val ACTION_START = "com.ghost.app.MEDIA_START"
        const val ACTION_STOP = "com.ghost.app.MEDIA_STOP"
        const val EXTRA_COMMAND = "command"
        const val NOTIFICATION_ID = 1

        private const val COMMAND_PLAY_PAUSE = "PLAY_PAUSE"
        private const val COMMAND_PLAY = "PLAY"
        private const val COMMAND_PAUSE = "PAUSE"
        private const val COMMAND_NEXT = "NEXT"
        private const val COMMAND_PREVIOUS = "PREV"
        private const val TAG = "GhostMediaService"
    }
}

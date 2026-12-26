package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object MediaControlBus {
    @Volatile
    var onCommand: ((String) -> Unit)? = null
}

/**
 * Foreground media service powering Vortex's Android notification bar & lock-screen player.
 * Shows live video title, publisher/channel, thumbnail artwork, elapsed/total duration seek bar,
 * and instant Play/Pause, Rewind 10s, Forward 10s, Seek, and Close controls.
 *
 * Intentionally does NOT request competing AudioFocus inside the service: Chromium/WebView
 * runs in the same process and manages system AudioFocus natively (phone calls, other apps).
 * Requesting focus here previously caused the service to pause its own WebView playback.
 */
class MediaPlaybackService : Service() {

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private var artworkJob: Job? = null

    private var isForegroundStarted: Boolean = false
    private var currentTitle: String = "Background Audio"
    private var currentArtist: String = "YouTube"
    private var currentHost: String = "Vortex"
    private var isPlaying: Boolean = false
    private var durationSec: Long = 0L
    private var positionSec: Long = 0L
    private var currentThumbnailUrl: String = ""
    private var currentArtwork: Bitmap? = null
    @Volatile
    private var lastExplicitPlayMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        notificationManager = getSystemService(NotificationManager::class.java)

        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vortex::MediaWakeLock")
            .apply { setReferenceCounted(false) }

        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifiLock = wifiManager?.createWifiLock(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            },
            "Vortex::MediaWifiLock"
        )?.apply { setReferenceCounted(false) }

        val sessionActivityPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSessionCompat(this, "VortexMediaSession").apply {
            setSessionActivity(sessionActivityPi)
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    handleCommand("play")
                }

                override fun onPause() {
                    handleCommand("pause")
                }

                override fun onFastForward() {
                    handleCommand("fwd")
                }

                override fun onRewind() {
                    handleCommand("rew")
                }

                override fun onSeekTo(pos: Long) {
                    val targetSec = (pos / 1000L).coerceAtLeast(0L)
                    positionSec = if (durationSec > 0L) targetSec.coerceAtMost(durationSec) else targetSec
                    MediaControlBus.onCommand?.invoke("seek:$positionSec")
                    pushSessionAndNotification()
                }

                override fun onStop() {
                    MediaControlBus.onCommand?.invoke("pause")
                    stopPlaybackService()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val incomingTitle = intent.getStringExtra(EXTRA_TITLE)?.trim().orEmpty()
                val incomingArtist = intent.getStringExtra(EXTRA_ARTIST)?.trim().orEmpty()
                val incomingHost = intent.getStringExtra(EXTRA_HOST)?.trim().orEmpty()
                val incomingThumb = intent.getStringExtra(EXTRA_THUMBNAIL_URL)?.trim().orEmpty()

                if (incomingTitle.isNotEmpty()) currentTitle = incomingTitle
                if (incomingHost.isNotEmpty()) currentHost = incomingHost
                currentArtist = incomingArtist.ifEmpty { cleanSourceName(currentHost) }
                val incomingIsPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val now = System.currentTimeMillis()
                // Ignore transient pause flicker right after the user tapped Play while WebView resumes
                isPlaying = if (!incomingIsPlaying && (now - lastExplicitPlayMs) < 2200L) {
                    true
                } else {
                    incomingIsPlaying
                }
                durationSec = intent.getLongExtra(EXTRA_DURATION_SEC, 0L).coerceAtLeast(0L)
                positionSec = intent.getLongExtra(EXTRA_POSITION_SEC, 0L).coerceAtLeast(0L)
                if (durationSec > 0L && positionSec > durationSec) {
                    positionSec = durationSec
                }

                updateWakeLock()
                maybeLoadArtwork(incomingThumb)
                pushSessionAndNotification()
            }
            ACTION_PLAY -> handleCommand("play")
            ACTION_PAUSE -> handleCommand("pause")
            ACTION_TOGGLE -> handleCommand("toggle")
            ACTION_REWIND -> handleCommand("rew")
            ACTION_FORWARD -> handleCommand("fwd")
            ACTION_SEEK -> {
                val posMs = intent.getLongExtra(EXTRA_SEEK_POS_MS, -1L)
                if (posMs >= 0L) {
                    val targetSec = posMs / 1000L
                    positionSec = if (durationSec > 0L) targetSec.coerceAtMost(durationSec) else targetSec
                    MediaControlBus.onCommand?.invoke("seek:$positionSec")
                    pushSessionAndNotification()
                }
            }
            ACTION_STOP -> {
                MediaControlBus.onCommand?.invoke("pause")
                stopPlaybackService()
            }
        }
        return START_NOT_STICKY
    }

    private fun handleCommand(cmd: String) {
        when (cmd) {
            "play" -> {
                isPlaying = true
                lastExplicitPlayMs = System.currentTimeMillis()
            }
            "pause" -> {
                isPlaying = false
                lastExplicitPlayMs = 0L
            }
            "toggle" -> {
                isPlaying = !isPlaying
                lastExplicitPlayMs = if (isPlaying) System.currentTimeMillis() else 0L
            }
            "rew" -> positionSec = (positionSec - 10L).coerceAtLeast(0L)
            "fwd" -> positionSec = if (durationSec > 0L) {
                (positionSec + 10L).coerceAtMost(durationSec)
            } else {
                positionSec + 10L
            }
        }
        updateWakeLock()
        MediaControlBus.onCommand?.invoke(cmd)
        pushSessionAndNotification()
    }

    private fun updateWakeLock() {
        if (isPlaying) {
            if (wakeLock?.isHeld == false) {
                runCatching { wakeLock?.acquire(4 * 60 * 60 * 1000L) }
            }
            if (wifiLock?.isHeld == false) {
                runCatching { wifiLock?.acquire() }
            }
        } else {
            if (wakeLock?.isHeld == true) {
                runCatching { wakeLock?.release() }
            }
            if (wifiLock?.isHeld == true) {
                runCatching { wifiLock?.release() }
            }
        }
    }

    private fun maybeLoadArtwork(url: String) {
        if (url == currentThumbnailUrl) return
        currentThumbnailUrl = url
        artworkJob?.cancel()
        if (url.isBlank() || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            currentArtwork = null
            return
        }
        artworkJob = serviceScope.launch {
            val bitmap = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "VortexBrowser/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }.getOrNull()

            if (bitmap != null && currentThumbnailUrl == url) {
                currentArtwork = bitmap
                ContextCompat.getMainExecutor(this@MediaPlaybackService).execute {
                    if (isForegroundStarted) {
                        pushSessionAndNotification()
                    }
                }
            }
        }
    }

    private fun pushSessionAndNotification() {
        updateMediaSession()
        val notification = buildNotification()
        if (!isForegroundStarted) {
            isForegroundStarted = true
            runCatching {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else {
                        0
                    }
                )
            }.onFailure {
                isForegroundStarted = false
                runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
            }
        } else {
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun updateMediaSession() {
        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val speed = if (isPlaying) 1f else 0f
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_REWIND or
            PlaybackStateCompat.ACTION_FAST_FORWARD or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP

        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, positionSec * 1000L, speed, SystemClock.elapsedRealtime())
                .build()
        )

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, cleanSourceName(currentHost))
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationSec * 1000L)

        currentArtwork?.let { bmp ->
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bmp)
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, bmp)
        }

        mediaSession.setMetadata(metaBuilder.build())
        if (!mediaSession.isActive) mediaSession.isActive = true
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val rewindPi = serviceIntent(ACTION_REWIND, 1)
        val togglePi = serviceIntent(if (isPlaying) ACTION_PAUSE else ACTION_PLAY, 2)
        val forwardPi = serviceIntent(ACTION_FORWARD, 3)
        val stopPi = serviceIntent(ACTION_STOP, 4)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_notification)
            .setContentTitle(currentTitle)
            .setContentText(currentArtist)
            .setSubText(cleanSourceName(currentHost))
            .setContentIntent(openAppIntent)
            .setDeleteIntent(stopPi)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(android.R.drawable.ic_media_rew, "Rewind 10s", rewindPi)
            .addAction(playPauseIcon, playPauseLabel, togglePi)
            .addAction(android.R.drawable.ic_media_ff, "Forward 10s", forwardPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", stopPi)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        currentArtwork?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun serviceIntent(action: String, code: Int): PendingIntent {
        val intent = Intent(this, MediaPlaybackService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            code,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun cleanSourceName(rawHost: String): String {
        val h = rawHost.lowercase().removePrefix("m.").removePrefix("www.")
        return when {
            h.contains("youtube.com") || h.contains("youtu.be") -> "YouTube • Ad-Free"
            h.isBlank() -> "Vortex"
            else -> h
        }
    }

    private fun stopPlaybackService() {
        isPlaying = false
        isForegroundStarted = false
        artworkJob?.cancel()
        if (wakeLock?.isHeld == true) runCatching { wakeLock?.release() }
        if (wifiLock?.isHeld == true) runCatching { wifiLock?.release() }
        mediaSession.isActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        notificationManager.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    override fun onDestroy() {
        isForegroundStarted = false
        artworkJob?.cancel()
        serviceScope.cancel()
        if (wakeLock?.isHeld == true) runCatching { wakeLock?.release() }
        if (wifiLock?.isHeld == true) runCatching { wifiLock?.release() }
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "vortex_media_playback"
        const val NOTIFICATION_ID = 4101

        const val ACTION_UPDATE = "com.example.media.UPDATE"
        const val ACTION_PLAY = "com.example.media.PLAY"
        const val ACTION_PAUSE = "com.example.media.PAUSE"
        const val ACTION_TOGGLE = "com.example.media.TOGGLE"
        const val ACTION_REWIND = "com.example.media.REWIND"
        const val ACTION_FORWARD = "com.example.media.FORWARD"
        const val ACTION_SEEK = "com.example.media.SEEK"
        const val ACTION_STOP = "com.example.media.STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_DURATION_SEC = "extra_duration_sec"
        const val EXTRA_POSITION_SEC = "extra_position_sec"
        const val EXTRA_THUMBNAIL_URL = "extra_thumbnail_url"
        const val EXTRA_SEEK_POS_MS = "extra_seek_pos_ms"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_media),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_media_desc)
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun update(
            context: Context,
            title: String,
            artist: String = "",
            host: String,
            isPlaying: Boolean,
            durationSec: Long,
            positionSec: Long,
            thumbnailUrl: String = ""
        ) {
            val intent = Intent(context, MediaPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_DURATION_SEC, durationSec)
                putExtra(EXTRA_POSITION_SEC, positionSec)
                putExtra(EXTRA_THUMBNAIL_URL, thumbnailUrl)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MediaPlaybackService::class.java))
            }
        }
    }
}

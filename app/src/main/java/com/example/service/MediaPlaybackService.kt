package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.example.MainActivity
import com.example.R

object MediaControlBus {
    @Volatile
    var onCommand: ((String) -> Unit)? = null
}

class MediaPlaybackService : Service() {

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null

    private var currentTitle: String = "Background Audio"
    private var currentHost: String = "Vortex"
    private var isPlaying: Boolean = false
    private var durationSec: Long = 0L
    private var positionSec: Long = 0L

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isPlaying) {
                    MediaControlBus.onCommand?.invoke("pause")
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Keep user in control; don't force resume unless previously paused transiently
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        audioManager = getSystemService(AudioManager::class.java)

        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vortex::MediaWakeLock")
            .apply { setReferenceCounted(false) }

        mediaSession = MediaSessionCompat(this, "VortexMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    MediaControlBus.onCommand?.invoke("play")
                }

                override fun onPause() {
                    MediaControlBus.onCommand?.invoke("pause")
                }

                override fun onFastForward() {
                    MediaControlBus.onCommand?.invoke("fwd")
                }

                override fun onRewind() {
                    MediaControlBus.onCommand?.invoke("rew")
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
                currentTitle = intent.getStringExtra(EXTRA_TITLE)?.ifBlank { "YouTube Audio" } ?: currentTitle
                currentHost = intent.getStringExtra(EXTRA_HOST)?.ifBlank { "Vortex" } ?: currentHost
                isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                durationSec = intent.getLongExtra(EXTRA_DURATION_SEC, 0L)
                positionSec = intent.getLongExtra(EXTRA_POSITION_SEC, 0L)

                if (isPlaying) {
                    requestAudioFocus()
                    if (wakeLock?.isHeld == false) wakeLock?.acquire(60 * 60 * 1000L)
                } else {
                    if (wakeLock?.isHeld == true) wakeLock?.release()
                }

                updateMediaSession()
                val notification = buildNotification()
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
            }
            ACTION_TOGGLE -> MediaControlBus.onCommand?.invoke("toggle")
            ACTION_REWIND -> MediaControlBus.onCommand?.invoke("rew")
            ACTION_FORWARD -> MediaControlBus.onCommand?.invoke("fwd")
            ACTION_STOP -> {
                MediaControlBus.onCommand?.invoke("pause")
                stopPlaybackService()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateMediaSession() {
        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_REWIND or
            PlaybackStateCompat.ACTION_FAST_FORWARD or
            PlaybackStateCompat.ACTION_STOP

        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, positionSec * 1000L, if (isPlaying) 1f else 0f)
                .build()
        )
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentHost)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationSec * 1000L)
                .build()
        )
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
        val togglePi = serviceIntent(ACTION_TOGGLE, 2)
        val forwardPi = serviceIntent(ACTION_FORWARD, 3)
        val stopPi = serviceIntent(ACTION_STOP, 4)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(currentTitle)
            .setContentText(currentHost)
            .setSubText("Ad-Free Background")
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "Rewind 10s", rewindPi)
            .addAction(playPauseIcon, playPauseLabel, togglePi)
            .addAction(android.R.drawable.ic_media_ff, "Forward 10s", forwardPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", stopPi)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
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

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest?.let { audioManager.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
    }

    private fun stopPlaybackService() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        abandonAudioFocus()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        abandonAudioFocus()
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "vortex_media_playback"
        const val NOTIFICATION_ID = 4101

        const val ACTION_UPDATE = "com.example.media.UPDATE"
        const val ACTION_TOGGLE = "com.example.media.TOGGLE"
        const val ACTION_REWIND = "com.example.media.REWIND"
        const val ACTION_FORWARD = "com.example.media.FORWARD"
        const val ACTION_STOP = "com.example.media.STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_DURATION_SEC = "extra_duration_sec"
        const val EXTRA_POSITION_SEC = "extra_position_sec"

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
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun update(
            context: Context,
            title: String,
            host: String,
            isPlaying: Boolean,
            durationSec: Long,
            positionSec: Long
        ) {
            val intent = Intent(context, MediaPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_DURATION_SEC, durationSec)
                putExtra(EXTRA_POSITION_SEC, positionSec)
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

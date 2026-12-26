package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.VortexApplication

class DownloadForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Downloading video"
                val progress = intent.getIntExtra(EXTRA_PROGRESS, 0)
                val speed = intent.getStringExtra(EXTRA_SPEED).orEmpty()
                val eta = intent.getStringExtra(EXTRA_ETA).orEmpty()

                val notification = buildProgressNotification(id, title, progress, speed, eta)
                ServiceCompat.startForeground(
                    this,
                    SUMMARY_NOTIFICATION_ID,
                    notification,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    } else {
                        0
                    }
                )
            }
            ACTION_CANCEL -> {
                val id = intent.getStringExtra(EXTRA_ID).orEmpty()
                if (id.isNotBlank()) {
                    (application as? VortexApplication)?.container?.ytDlpManager?.cancelDownload(id)
                }
            }
            ACTION_STOP_IDLE -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildProgressNotification(
        id: String,
        title: String,
        progress: Int,
        speed: String,
        eta: String
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                putExtra("open_screen", "downloads")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancelIntent = PendingIntent.getService(
            this,
            id.hashCode(),
            Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_ID, id)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val subtitle = listOf(speed, eta).filter { it.isNotBlank() }.joinToString(" • ")
            .ifBlank { "Downloading MP4..." }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText("$progress%  $subtitle")
            .setContentIntent(openIntent)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "vortex_downloads"
        const val SUMMARY_NOTIFICATION_ID = 4200

        const val ACTION_UPDATE = "com.example.download.UPDATE"
        const val ACTION_CANCEL = "com.example.download.CANCEL"
        const val ACTION_STOP_IDLE = "com.example.download.STOP_IDLE"

        const val EXTRA_ID = "extra_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PROGRESS = "extra_progress"
        const val EXTRA_SPEED = "extra_speed"
        const val EXTRA_ETA = "extra_eta"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_downloads),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_downloads_desc)
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun startOrUpdate(
            context: Context,
            id: String,
            title: String,
            progress: Int,
            speed: String,
            eta: String
        ) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PROGRESS, progress)
                putExtra(EXTRA_SPEED, speed)
                putExtra(EXTRA_ETA, eta)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun complete(context: Context, id: String, title: String, success: Boolean) {
            val mgr = context.getSystemService(NotificationManager::class.java)
            val openIntent = PendingIntent.getActivity(
                context,
                id.hashCode(),
                Intent(context, MainActivity::class.java).apply {
                    putExtra("open_screen", "downloads")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(
                    if (success) android.R.drawable.stat_sys_download_done
                    else android.R.drawable.stat_notify_error
                )
                .setContentTitle(title)
                .setContentText(if (success) "Saved to Downloads/Vortex" else "Download failed")
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()
            runCatching { mgr.notify(id.hashCode(), notif) }
        }

        fun dismiss(context: Context, id: String) {
            val mgr = context.getSystemService(NotificationManager::class.java)
            runCatching { mgr.cancel(id.hashCode()) }
        }

        fun stopServiceIfIdle(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_STOP_IDLE
            }
            runCatching { context.startService(intent) }
        }
    }
}

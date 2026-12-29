// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Lightweight foreground data-sync service keeping movie/episode downloads alive in the
 * background and displaying live progress in the Android notification bar.
 */
class KestrelDownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureProgressChannel(this)
        val notification = buildSummaryNotification(
            context = this,
            title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Downloading media…",
            text = intent?.getStringExtra(EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: "Transfer running in background",
            progressPercent = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        super.onDestroy()
    }

    companion object {
        const val PROGRESS_CHANNEL_ID = "kestrel_downloads_progress"
        const val NOTIFICATION_ID = 44091
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_PROGRESS = "extra_progress"

        fun ensureProgressChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (mgr.getNotificationChannel(PROGRESS_CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                PROGRESS_CHANNEL_ID,
                "Active Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live progress bar for background movie and episode downloads"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            mgr.createNotificationChannel(channel)
        }

        fun buildSummaryNotification(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int
        ): Notification {
            val builder = NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
            if (progressPercent in 0..100) {
                builder.setProgress(100, progressPercent, false)
            } else {
                builder.setProgress(100, 0, true)
            }
            return builder.build()
        }

        fun startOrUpdate(context: Context, title: String, text: String, progressPercent: Int) {
            runCatching {
                ensureProgressChannel(context)
                val intent = Intent(context, KestrelDownloadService::class.java).apply {
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_TEXT, text)
                    putExtra(EXTRA_PROGRESS, progressPercent)
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, KestrelDownloadService::class.java))
            }
        }
    }
}

/**
 * Handles Pause / Cancel action buttons tapped directly from download notifications.
 */
class KestrelDownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID)?.takeIf { it.isNotBlank() } ?: return
        val mgr = HighSpeedDownloadManager.activeInstance ?: return
        when (intent.action) {
            ACTION_PAUSE -> mgr.pauseDownload(taskId)
            ACTION_CANCEL -> mgr.cancelDownload(taskId)
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.kestrel.app.DOWNLOAD_PAUSE"
        const val ACTION_CANCEL = "com.kestrel.app.DOWNLOAD_CANCEL"
        const val EXTRA_TASK_ID = "extra_task_id"
    }
}

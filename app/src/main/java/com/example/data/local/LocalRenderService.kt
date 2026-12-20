package com.example.data.local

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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.notifications.RenderNotificationHelper

/**
 * Play-Policy compliant Foreground Service (`foregroundServiceType="dataSync"`)
 * that keeps local on-device MP4 rendering alive when the user switches apps
 * and posts live progress updates. Gracefully no-ops if Android denies FGS start.
 */
class LocalRenderService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_UPDATE, ACTION_START, null -> {
                val jobId = intent?.getStringExtra(EXTRA_JOB_ID).orEmpty().ifBlank { "local_render" }
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Rendering video" }
                val stage = intent?.getStringExtra(EXTRA_STAGE).orEmpty().ifBlank { "Processing on device" }
                val rawPct = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val progressPercent = if (rawPct in 0..100) rawPct else null

                ensureChannel()
                val notification = buildNotification(jobId, title, stage, progressPercent)
                startForegroundCompat(notification)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote LocalRenderService to foreground", e)
            stopSelf()
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(
        jobId: String,
        title: String,
        stageLabel: String,
        progressPercent: Int?
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(RenderNotificationHelper.EXTRA_OPEN_JOB_ID, jobId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val contentText = buildString {
            append(stageLabel)
            if (progressPercent != null) {
                append(" · $progressPercent%")
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Lufash AI Local · ${title.take(40)}")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progressPercent ?: 0, progressPercent == null)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "On-Device Video Rendering",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows progress while Lufash AI encodes MP4 videos locally."
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    companion object {
        private const val TAG = "LocalRenderService"
        private const val CHANNEL_ID = "lufash_local_render_fgs"
        private const val NOTIFICATION_ID = 4401

        private const val ACTION_START = "com.lufash.ai.LOCAL_RENDER_START"
        private const val ACTION_UPDATE = "com.lufash.ai.LOCAL_RENDER_UPDATE"
        private const val ACTION_STOP = "com.lufash.ai.LOCAL_RENDER_STOP"

        private const val EXTRA_JOB_ID = "extra_job_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_STAGE = "extra_stage"
        private const val EXTRA_PROGRESS = "extra_progress"

        fun start(context: Context, jobId: String, title: String, stage: String, progressPercent: Int? = null) {
            if (!RenderNotificationHelper.canPostNotifications(context)) return
            val intent = Intent(context.applicationContext, LocalRenderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_JOB_ID, jobId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_STAGE, stage)
                putExtra(EXTRA_PROGRESS, progressPercent ?: -1)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Foreground service start not allowed in current OS state; falling back to notification", e)
            }
        }

        fun update(context: Context, jobId: String, title: String, stage: String, progressPercent: Int?) {
            if (!RenderNotificationHelper.canPostNotifications(context)) return
            val intent = Intent(context.applicationContext, LocalRenderService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_JOB_ID, jobId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_STAGE, stage)
                putExtra(EXTRA_PROGRESS, progressPercent ?: -1)
            }
            try {
                context.applicationContext.startService(intent)
            } catch (_: Exception) {
                // Service may not be running; standard progress notification still handles updates.
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, LocalRenderService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.applicationContext.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}

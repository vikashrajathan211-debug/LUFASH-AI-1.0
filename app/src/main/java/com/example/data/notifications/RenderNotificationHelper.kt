package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object RenderNotificationHelper {
    private const val TAG = "RenderNotification"
    private const val CHANNEL_STATUS_ID = "lufash_render_status"
    private const val CHANNEL_STATUS_NAME = "Video Render Updates"
    private const val CHANNEL_STATUS_DESCRIPTION =
        "Notifications when Lufash AI finishes or fails rendering a video."

    private const val CHANNEL_PROGRESS_ID = "lufash_render_progress"
    private const val CHANNEL_PROGRESS_NAME = "Live Render Progress"
    private const val CHANNEL_PROGRESS_DESCRIPTION =
        "Persistent progress updates while your video is generating on the server."

    const val EXTRA_OPEN_JOB_ID = "extra_open_video_job_id"

    private fun notificationIdFor(jobId: String): Int =
        (jobId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Posts or updates a persistent progress notification using real backend telemetry.
     * Uses an indeterminate bar whenever the backend does not supply a real percentage.
     */
    fun notifyRenderProgress(
        context: Context,
        jobId: String,
        title: String,
        stageLabel: String,
        progressPercent: Int? = null
    ) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return

        try {
            ensureChannels(appContext)
            val id = notificationIdFor(jobId)
            val safeTitle = title.ifBlank { "Generating video" }.take(60)
            val safePercent = progressPercent?.coerceIn(0, 100)
            val contentText = buildString {
                append(stageLabel.ifBlank { "Processing" })
                if (safePercent != null) {
                    append(" · $safePercent%")
                }
                append(" · Job ${jobId.take(12)}")
            }

            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_JOB_ID, jobId)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                id,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_PROGRESS_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Lufash AI · $safeTitle")
                .setContentText(contentText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setProgress(
                    100,
                    safePercent ?: 0,
                    safePercent == null
                )
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(appContext).notify(id, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when updating render progress", se)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to update render progress notification", e)
        }
    }

    fun cancelProgressNotification(context: Context, jobId: String) {
        try {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(notificationIdFor(jobId))
        } catch (_: Exception) {
        }
    }

    fun notifyRenderCompleted(
        context: Context,
        title: String,
        jobId: String
    ) {
        val safeTitle = title.ifBlank { "Your video" }.take(60)
        cancelProgressNotification(context, jobId)
        postTerminalNotification(
            context = context,
            jobId = jobId,
            heading = "Video Ready · Lufash AI",
            body = "\"$safeTitle\" finished rendering and is ready to play.",
            includeOpenAction = true
        )
    }

    fun notifyRenderFailed(
        context: Context,
        reason: String,
        jobId: String
    ) {
        val safeReason = reason.ifBlank { "The render could not be completed." }.take(140)
        cancelProgressNotification(context, jobId)
        postTerminalNotification(
            context = context,
            jobId = jobId,
            heading = "Render Failed · Lufash AI",
            body = safeReason,
            includeOpenAction = false
        )
    }

    private fun postTerminalNotification(
        context: Context,
        jobId: String,
        heading: String,
        body: String,
        includeOpenAction: Boolean
    ) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return

        try {
            ensureChannels(appContext)
            val notificationId = notificationIdFor(jobId)
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (includeOpenAction) {
                    putExtra(EXTRA_OPEN_JOB_ID, jobId)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(appContext, CHANNEL_STATUS_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(heading)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (includeOpenAction) {
                builder.addAction(
                    R.mipmap.ic_launcher,
                    "Open Video",
                    pendingIntent
                )
            }

            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when posting render update", se)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to post render status notification", e)
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_STATUS_ID) == null) {
                val statusChannel = NotificationChannel(
                    CHANNEL_STATUS_ID,
                    CHANNEL_STATUS_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = CHANNEL_STATUS_DESCRIPTION
                }
                manager.createNotificationChannel(statusChannel)
            }
            if (manager.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
                val progressChannel = NotificationChannel(
                    CHANNEL_PROGRESS_ID,
                    CHANNEL_PROGRESS_NAME,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = CHANNEL_PROGRESS_DESCRIPTION
                    setShowBadge(false)
                }
                manager.createNotificationChannel(progressChannel)
            }
        }
    }
}

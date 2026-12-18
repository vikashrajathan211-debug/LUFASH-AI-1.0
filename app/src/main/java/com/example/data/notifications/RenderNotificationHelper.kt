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
    private const val CHANNEL_ID = "lufash_render_status"
    private const val CHANNEL_NAME = "Video Render Updates"
    private const val CHANNEL_DESCRIPTION = "Notifications when Lufash AI finishes or fails rendering a video."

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

    fun notifyRenderCompleted(
        context: Context,
        title: String,
        jobId: String
    ) {
        val safeTitle = title.ifBlank { "Your video" }.take(60)
        postNotification(
            context = context,
            notificationId = (jobId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001),
            heading = "Video Ready · Lufash AI",
            body = "\"$safeTitle\" finished rendering and is ready to preview."
        )
    }

    fun notifyRenderFailed(
        context: Context,
        reason: String,
        jobId: String
    ) {
        val safeReason = reason.ifBlank { "The render could not be completed." }.take(120)
        postNotification(
            context = context,
            notificationId = (jobId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001),
            heading = "Render Failed · Lufash AI",
            body = safeReason
        )
    }

    private fun postNotification(
        context: Context,
        notificationId: Int,
        heading: String,
        body: String
    ) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return

        try {
            ensureChannel(appContext)
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(heading)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when posting render update", se)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to post render status notification", e)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESCRIPTION
            }
            manager.createNotificationChannel(channel)
        }
    }
}

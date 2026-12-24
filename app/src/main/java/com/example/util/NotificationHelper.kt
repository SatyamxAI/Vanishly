package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_VAULT_EXPIRY = "vault_expiry_reminders"
    private const val NOTIF_ID_EXPIRING = 1001
    private const val NOTIF_ID_EXPIRED = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_VAULT_EXPIRY,
                context.getString(R.string.notif_channel_vault_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_vault_desc)
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showExpiringSoonNotification(context: Context, count: Int) {
        if (!hasNotificationPermission(context) || count <= 0) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "vault")
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_VAULT_EXPIRY)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(context.getString(R.string.notif_vault_expiring_title))
            .setContentText(context.getString(R.string.notif_vault_expiring_body, count))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EXPIRING, notification)
        }
    }

    fun showExpiredCleanedNotification(context: Context, count: Int, freedBytes: Long) {
        if (!hasNotificationPermission(context) || count <= 0) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_VAULT_EXPIRY)
            .setSmallIcon(android.R.drawable.ic_menu_delete)
            .setContentTitle(context.getString(R.string.notif_vault_expired_title))
            .setContentText(
                context.getString(
                    R.string.notif_vault_expired_body,
                    count,
                    Formatters.formatBytes(freedBytes)
                )
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EXPIRED, notification)
        }
    }

    fun showAutoCatchSavedNotification(context: Context, savedCount: Int) {
        if (!hasNotificationPermission(context) || savedCount <= 0) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "vault")
        }
        val pi = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = if (savedCount == 1) {
            "Vanishly – New status saved."
        } else {
            "Vanishly – $savedCount new statuses saved."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_VAULT_EXPIRY)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Auto Catch")
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(1003, notification)
        }
    }
}

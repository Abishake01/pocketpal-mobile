package com.pocketpal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

object NotificationHelper {
    const val CHANNEL_OVERLAY = "pocketpal_overlay"
    const val OVERLAY_NOTIFICATION_ID = 1001

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_OVERLAY) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_OVERLAY, "Companion status", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows while your companion is on screen, with a Stop button."
                    setShowBadge(false)
                },
            )
        }
    }

    fun overlayNotification(context: Context, name: String): Notification {
        ensureChannels(context)
        val open = PendingIntent.getActivity(
            context, 0,
            (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            context, 1,
            Intent(context, FloatingPetService::class.java).setAction(FloatingPetService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_OVERLAY)
            .setSmallIcon(android.R.drawable.ic_menu_myplaces)
            .setContentTitle("$name is on your screen")
            .setContentText("Tap to open PocketPal. Use Stop to hide your companion.")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }
}

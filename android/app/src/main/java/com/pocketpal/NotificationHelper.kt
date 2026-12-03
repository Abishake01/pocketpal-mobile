package com.pocketpal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pocketpal.wellbeing.ReminderDef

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

    // ---- reminders ----
    private fun reminderChannel(ctx: Context, sound: Boolean, vibrate: Boolean): String {
        val id = "pp_rem_" + (if (sound) "s" else "") + (if (vibrate) "v" else "") + (if (!sound && !vibrate) "q" else "")
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(id) == null) {
            val ch = NotificationChannel(id, "Reminders" + (if (!sound && !vibrate) " (silent)" else if (!sound) " (vibrate only)" else if (!vibrate) " (sound only)" else ""),
                if (sound || vibrate) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Water, screen-time breaks and your own reminders"
            if (!sound) ch.setSound(null, null)
            ch.enableVibration(vibrate)
            nm.createNotificationChannel(ch)
        }
        return id
    }

    fun reminderNotificationId(reminderId: String) = 2000 + (reminderId.hashCode() and 0xFFFF)

    fun showReminder(ctx: Context, d: ReminderDef, text: String, actions: List<BubbleAction>) {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(ctx, 0, (ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, reminderChannel(ctx, d.sound, d.vibrate))
            .setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(d.title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(if (d.sound || d.vibrate) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        for ((i, a) in actions.withIndex()) {
            val pi = PendingIntent.getBroadcast(ctx, reminderNotificationId(d.id) * 10 + i,
                Intent(ctx, ReminderActionReceiver::class.java).setAction(ReminderEngine.ACTION_REMINDER + "." + a.id).putExtra("id", d.id).putExtra("action", a.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(0, a.label, pi)
        }
        try { NotificationManagerCompat.from(ctx).notify(reminderNotificationId(d.id), b.build()) } catch (_: SecurityException) { /* notification permission revoked */ }
    }
}

package com.pocketpal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Alarm fired. Work runs on a short background thread so the receiver returns promptly. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread { try { ReminderEngine.onAlarm(context.applicationContext) } finally { pending.finish() } }.start()
    }
}

/** Buttons on the reminder notification (Done / Snooze / Skip ...). */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return; val action = intent.getStringExtra("action") ?: return
        val pending = goAsync()
        Thread { try { ReminderEngine.handleAction(context.applicationContext, id, action) } finally { pending.finish() } }.start()
    }
}

/** Reboot, app update, clock or time-zone change: restore schedules (reminders do not survive these on their own). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread { try { ReminderEngine.onBootOrTimeChange(context.applicationContext) } finally { pending.finish() } }.start()
    }
}

/** Periodic check for continuous phone use (scheduled adaptively by UsageMonitor). */
class UsageCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread { try { UsageMonitor.checkContinuous(context.applicationContext) } finally { pending.finish() } }.start()
    }
}

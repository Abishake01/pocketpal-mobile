package com.pocketpal

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.pocketpal.wellbeing.ReminderDef
import com.pocketpal.wellbeing.ReminderSchedule
import com.pocketpal.wellbeing.ScheduleType
import java.util.TimeZone

/**
 * Schedules and fires reminders with no JS runtime: one inexact, Doze-friendly alarm for the earliest due reminder (no exact-alarm
 * permission needed), notification actions, character animation + speech bubble when the overlay is running, reboot / time-zone recovery.
 */
object ReminderEngine {
    const val ACTION_ALARM = "com.pocketpal.REMINDER_ALARM"
    const val ACTION_REMINDER = "com.pocketpal.REMINDER_ACTION"
    private const val MISSED_GRACE_MS = 6 * 60 * 60 * 1000L

    private fun alarmIntent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 77, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_ALARM), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Recomputes every reminder's next time (keeping still-valid ones, e.g. snoozes) and arms ONE alarm for the earliest. */
    fun rescheduleAll(ctx: Context, now: Long = System.currentTimeMillis()) {
        val st = NativeStore(ctx); val s = st.settings(); val tz = TimeZone.getDefault(); val old = st.nextAt(); val fresh = HashMap<String, Long>()
        for (d in st.reminders()) {
            val keep = old[d.id]?.takeIf { it > now && d.type != ScheduleType.AFTER_USAGE }
            val t = keep ?: ReminderSchedule.nextTrigger(d, now, tz, s.quiet)
            if (t != null) fresh[d.id] = t
        }
        st.setNextAt(fresh)
        arm(ctx, fresh.values.minOrNull())
        UsageMonitor.ensureScheduled(ctx)
    }

    private fun arm(ctx: Context, at: Long?) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmIntent(ctx)
        if (at == null) { am.cancel(pi); return }
        // Inexact on purpose: reminders may be a few minutes late in Doze, and no special exact-alarm permission is required.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Alarm fired: show everything that is due (folding simultaneous reminders into the highest priority one), then re-arm. */
    fun onAlarm(ctx: Context) {
        val st = NativeStore(ctx); val s = st.settings(); val now = System.currentTimeMillis(); val tz = TimeZone.getDefault()
        val next = st.nextAt().toMutableMap()
        val allDue = st.reminders().filter { d -> (next[d.id] ?: Long.MAX_VALUE) <= now + 20_000 && d.enabled && d.type != ScheduleType.AFTER_USAGE }
        // Focus mode: non-essential reminders wait until the session is over.
        val focusing = now < s.focusUntil
        val held = if (focusing) allDue.filter { it.priority < 3 } else emptyList()
        if (held.isNotEmpty()) { held.forEach { next[it.id] = s.focusUntil + 60_000L }; st.setNextAt(next) }
        val due = allDue.filter { it !in held }
        if (due.isEmpty()) { rescheduleAll(ctx, now); return }
        val (primary, others) = ReminderSchedule.primary(due)!!
        if (now - st.lastNotifyAt < s.cooldownMin * 60_000L && primary.priority < 3) {
            // Cooldown: too soon after the last reminder. Postpone instead of stacking notifications.
            val t = st.lastNotifyAt + s.cooldownMin * 60_000L
            due.forEach { next[it.id] = t }; st.setNextAt(next); arm(ctx, next.values.minOrNull()); return
        }
        for (d in due) { val n = ReminderSchedule.nextTrigger(d, now, tz, s.quiet); if (n != null) next[d.id] = n else next.remove(d.id) }
        st.setNextAt(next)
        fire(ctx, primary, others)
        st.lastNotifyAt = now
        rescheduleAll(ctx, now)
    }

    /** Device restarted / time or zone changed / app updated: fire anything missed (once, if recent) and re-arm. */
    fun onBootOrTimeChange(ctx: Context) {
        val st = NativeStore(ctx); val now = System.currentTimeMillis(); val next = st.nextAt()
        val missed = st.reminders().filter { d -> next[d.id]?.let { it <= now } == true }
        if (missed.isNotEmpty()) {
            val recent = missed.filter { now - next.getValue(it.id) <= MISSED_GRACE_MS }
            missed.filter { it !in recent }.forEach { st.pushEvent("missed", it.id) }
            if (recent.isNotEmpty()) { onAlarm(ctx); return }
            st.setNextAt(next.filterKeys { id -> missed.none { it.id == id } })
        }
        rescheduleAll(ctx, now)
    }

    fun kindFor(d: ReminderDef) = when (d.category) { "water" -> "WATER"; "screen_time", "eyes" -> "SCREEN_TIME"; "sleep" -> "SLEEP"; "focus" -> "FOCUS_END"; else -> "CUSTOM" }

    fun actionsFor(d: ReminderDef): List<BubbleAction> = when {
        d.category == "water" -> listOf(BubbleAction("done", "Drank water"), BubbleAction("snooze", "Snooze ${d.snoozeMinutes} min"), BubbleAction("skip", "Skip"))
        d.category == "screen_time" -> listOf(BubbleAction("break", "Take a break"), BubbleAction("snooze5", "Remind me in 5 min"), BubbleAction("dismiss", "Dismiss"))
        else -> listOf(BubbleAction("done", "Done"), BubbleAction("snooze", "Snooze"), BubbleAction("dismiss", "Dismiss"))
    }

    /** Show a reminder now (alarm, usage monitor, or the in-app "send test" button). */
    fun fire(ctx: Context, d: ReminderDef, others: List<ReminderDef> = emptyList()) {
        val st = NativeStore(ctx)
        val base = d.messages.randomOrNull()?.takeIf { it.isNotBlank() } ?: d.title
        val text = if (others.isEmpty()) base else "$base (+${others.size} more: ${others.joinToString { it.title }})"
        val actions = actionsFor(d)
        NotificationHelper.showReminder(ctx, d, text, actions)
        FloatingPetService.instance?.showReminder(kindFor(d), d.id, text, actions)
        st.pushEvent("triggered", d.id)
        others.forEach { st.pushEvent("combined", it.id) }
        NativeEventBridge.emit("reminderTriggered") { putString("id", d.id) }
    }

    /** Notification button or speech-bubble button. */
    fun handleAction(ctx: Context, id: String, action: String) {
        val st = NativeStore(ctx); val d = st.reminders().firstOrNull { it.id == id }; val now = System.currentTimeMillis()
        when (action) {
            "done", "break" -> {
                st.pushEvent("completed", id)
                if (d?.category == "water") st.pushEvent("water", id, st.settings().glassMl)
                if (action == "break") st.pushEvent("break", id)
            }
            "snooze", "snooze5" -> {
                val min = if (action == "snooze5") 5 else (d?.snoozeMinutes ?: 10)
                val next = st.nextAt().toMutableMap(); next[id] = now + min * 60_000L; st.setNextAt(next)
                st.setSnoozeUntil(id, now + min * 60_000L); st.pushEvent("snoozed", id)
            }
            "skip" -> st.pushEvent("skipped", id)
            else -> st.pushEvent("dismissed", id)
        }
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NotificationHelper.reminderNotificationId(id))
        FloatingPetService.instance?.dismissReminderBubble()
        if (action == "snooze" || action == "snooze5") rescheduleAll(ctx, now)
    }

    fun fireNow(ctx: Context, id: String): Boolean { val d = NativeStore(ctx).reminders().firstOrNull { it.id == id } ?: return false; fire(ctx, d); return true }
}

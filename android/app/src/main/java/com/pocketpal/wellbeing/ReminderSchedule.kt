package com.pocketpal.wellbeing

import java.util.Calendar
import java.util.TimeZone

enum class ScheduleType {
    ONE_TIME, EVERY_MINUTES, EVERY_HOURS, DAILY, WEEKLY, WEEKDAYS, AFTER_USAGE;

    companion object {
        fun parse(s: String): ScheduleType = when (s) {
            "one_time" -> ONE_TIME; "every_minutes" -> EVERY_MINUTES; "every_hours" -> EVERY_HOURS
            "weekly" -> WEEKLY; "weekdays" -> WEEKDAYS; "after_usage" -> AFTER_USAGE; else -> DAILY
        }
    }
}

/**
 * One reminder as the native side needs it (JS pushes a snapshot; native never reads the JS database).
 * [timeMin] = minutes after midnight (-1 = none). [days] uses Calendar.DAY_OF_WEEK (1 = Sunday .. 7 = Saturday).
 * [activeStartMin]/[activeEndMin] = allowed window in minutes after midnight (end exclusive, may wrap midnight); -1 = all day.
 */
data class ReminderDef(
    val id: String,
    val title: String,
    val category: String,
    val type: ScheduleType,
    val intervalMinutes: Int = 60,
    val timeMin: Int = -1,
    val dateMs: Long = 0L,
    val days: Set<Int> = emptySet(),
    val activeStartMin: Int = -1,
    val activeEndMin: Int = -1,
    val snoozeMinutes: Int = 10,
    val priority: Int = 1,
    val enabled: Boolean = true,
    val messages: List<String> = emptyList(),
    val animation: String = "reminder",
    val sound: Boolean = true,
    val vibrate: Boolean = true,
)

data class QuietHours(val enabled: Boolean = true, val startMin: Int = 22 * 60 + 30, val endMin: Int = 7 * 60)

/** Pure schedule maths (no Android classes): unit-tested on a JVM. All times are epoch milliseconds. */
object ReminderSchedule {
    private const val MIN = 60_000L

    /**
     * The next time [d] should fire strictly AFTER [afterMs] (so the same moment can never fire twice), or null if it never will
     * (disabled, one-time in the past, or usage-driven). Interval types keep their cadence from [afterMs] and are then pushed
     * into the active-hours window and out of quiet hours. The "sleep" category is allowed inside quiet hours.
     */
    fun nextTrigger(d: ReminderDef, afterMs: Long, tz: TimeZone, quiet: QuietHours): Long? {
        if (!d.enabled) return null
        var t: Long = when (d.type) {
            ScheduleType.ONE_TIME -> if (d.dateMs > afterMs) d.dateMs else return null
            ScheduleType.EVERY_MINUTES, ScheduleType.EVERY_HOURS -> afterMs + maxOf(1, d.intervalMinutes) * MIN
            ScheduleType.DAILY -> atTime(afterMs, d.timeMin.coerceAtLeast(0), tz, null)
            ScheduleType.WEEKLY, ScheduleType.WEEKDAYS -> atTime(afterMs, d.timeMin.coerceAtLeast(0), tz, d.days.ifEmpty { null })
            ScheduleType.AFTER_USAGE -> return null
        }
        repeat(8) {
            val before = t
            t = intoActive(t, d, tz)
            t = outOfQuiet(t, d, quiet, tz)
            if (t == before) return t
        }
        return t
    }

    /** Next [timeMin] local time strictly after [afterMs], optionally only on [days] (Calendar.DAY_OF_WEEK). DST-safe (adds calendar days). */
    fun atTime(afterMs: Long, timeMin: Int, tz: TimeZone, days: Set<Int>?): Long {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = afterMs
        for (i in 0..14) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, i)
            c.set(Calendar.HOUR_OF_DAY, timeMin / 60); c.set(Calendar.MINUTE, timeMin % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            if (c.timeInMillis > afterMs && (days == null || c.get(Calendar.DAY_OF_WEEK) in days)) return c.timeInMillis
        }
        return afterMs + 24 * 60 * MIN
    }

    fun localMinute(t: Long, tz: TimeZone): Int {
        val c = Calendar.getInstance(tz); c.timeInMillis = t
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** True if minute-of-day [m] lies in [start, end); the window may wrap past midnight. */
    fun inWindow(m: Int, start: Int, end: Int): Boolean = if (start < end) m in start until end else m >= start || m < end

    private fun intoActive(t: Long, d: ReminderDef, tz: TimeZone): Long {
        val s = d.activeStartMin; val e = d.activeEndMin
        if (s < 0 || e < 0 || s == e) return t
        return if (inWindow(localMinute(t, tz), s, e)) t else atTime(t, s, tz, null)
    }

    private fun outOfQuiet(t: Long, d: ReminderDef, q: QuietHours, tz: TimeZone): Long {
        if (!q.enabled || d.category == "sleep" || q.startMin == q.endMin) return t
        return if (inWindow(localMinute(t, tz), q.startMin, q.endMin)) atTime(t, q.endMin, tz, null) else t
    }

    /** Several reminders due together: show the highest priority (earliest on ties) and fold the rest into it, so the user is not spammed. */
    fun primary(due: List<ReminderDef>): Pair<ReminderDef, List<ReminderDef>>? {
        val first = due.sortedWith(compareByDescending<ReminderDef> { it.priority }.thenBy { it.id }).firstOrNull() ?: return null
        return Pair(first, due.filter { it.id != first.id })
    }
}

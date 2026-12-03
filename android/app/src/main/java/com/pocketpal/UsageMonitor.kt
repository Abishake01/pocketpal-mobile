package com.pocketpal

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.pocketpal.wellbeing.EvType
import com.pocketpal.wellbeing.ReminderDef
import com.pocketpal.wellbeing.ScheduleType
import com.pocketpal.wellbeing.UsageAnalyzer
import com.pocketpal.wellbeing.UsageEvent
import com.pocketpal.wellbeing.UsageReport
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * Real screen-time monitoring from UsageStatsManager events (needs the user's "Usage access" grant). No AccessibilityService, no polling
 * loop: an alarm is armed only for the moment continuous use would next cross a reminder's threshold (at most every 10 minutes while idle).
 * Limits: Android keeps only a few days of events, exact numbers vary by manufacturer, and usage before access was granted is unknown.
 */
object UsageMonitor {
    private const val IDLE_POLL_MS = 10 * 60_000L

    fun hasAccess(ctx: Context) = NativePermissionManager(ctx).hasUsageAccess()

    fun readEvents(ctx: Context, from: Long, to: Long): List<UsageEvent> {
        val um = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val q = um.queryEvents(from, to); val e = UsageEvents.Event(); val out = ArrayList<UsageEvent>()
        while (q.hasNextEvent()) {
            q.getNextEvent(e)
            // 1/2 = activity resumed/paused; 15/16 = screen interactive/non-interactive; 17/18 = keyguard shown/hidden (API 28+ constants, used numerically)
            val type = when (e.eventType) { 1 -> EvType.APP_FG; 2 -> EvType.APP_BG; 15 -> EvType.SCREEN_ON; 16 -> EvType.SCREEN_OFF; 17 -> EvType.LOCKED; 18 -> EvType.UNLOCKED; else -> continue }
            out.add(UsageEvent(e.timeStamp, type, e.packageName ?: ""))
        }
        return out
    }

    private fun startOfDay(offsetDays: Int): Long {
        val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -offsetDays)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); return c.timeInMillis
    }

    fun report(ctx: Context, days: Int): UsageReport {
        val s = NativeStore(ctx).settings(); val now = System.currentTimeMillis(); val from = startOfDay(days - 1)
        return UsageAnalyzer.analyze(readEvents(ctx, from, now), from, now, s.breakResetMin * 60_000L, TimeZone.getDefault(), s.excluded)
    }

    /** JSON for the Insights screen: per-day totals (zero-filled), top apps with readable names, current continuous use. */
    fun reportJson(ctx: Context, days: Int): String {
        val o = JSONObject(); val access = hasAccess(ctx); o.put("hasAccess", access)
        if (!access) { o.put("days", JSONArray()); o.put("apps", JSONArray()); o.put("continuousMs", 0); return o.toString() }
        val r = report(ctx, days); val byDate = r.days.associateBy { it.date }; val arr = JSONArray()
        for (i in days - 1 downTo 0) {
            val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -i); val key = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            val d = byDate[key]; arr.put(JSONObject().put("date", key).put("screenMs", d?.screenMs ?: 0).put("longestRunMs", d?.longestRunMs ?: 0).put("runs", d?.runs ?: 0).put("breaks", d?.breaks ?: 0))
        }
        val pm = ctx.packageManager; val apps = JSONArray()
        for ((pkg, ms) in r.appMs.entries.filter { it.key != "com.android.systemui" }.sortedByDescending { it.value }.take(15)) {
            val label = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
            apps.put(JSONObject().put("pkg", pkg).put("label", label).put("ms", ms))
        }
        o.put("days", arr).put("apps", apps).put("continuousMs", r.continuousMs)
        return o.toString()
    }

    private fun usageDefs(ctx: Context): List<ReminderDef> = NativeStore(ctx).reminders().filter { it.enabled && it.type == ScheduleType.AFTER_USAGE }

    /** Called after every settings change and on boot. Arms (or cancels) the next check. */
    fun ensureScheduled(ctx: Context) {
        val s = NativeStore(ctx).settings()
        if (!s.usageEnabled || !hasAccess(ctx) || usageDefs(ctx).isEmpty()) { cancel(ctx); return }
        scheduleCheck(ctx, 30_000L)
    }

    private fun checkIntent(ctx: Context) = PendingIntent.getBroadcast(ctx, 78, Intent(ctx, UsageCheckReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun cancel(ctx: Context) { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(checkIntent(ctx)) }
    private fun scheduleCheck(ctx: Context, delayMs: Long) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + delayMs, checkIntent(ctx))
    }

    /**
     * Fires an after-usage reminder when continuous active use crosses its threshold (each multiple once per run: 30 min, then 60 min...),
     * respects snoozes, then arms the next check for the moment the next threshold would be reached.
     */
    fun checkContinuous(ctx: Context) {
        val st = NativeStore(ctx); val s = st.settings(); val defs = usageDefs(ctx)
        if (!s.usageEnabled || !hasAccess(ctx) || defs.isEmpty()) { cancel(ctx); return }
        val now = System.currentTimeMillis()
        if (now < s.focusUntil) { scheduleCheck(ctx, maxOf(60_000L, s.focusUntil - now + 15_000L)); return } // focus session: no break nags
        val r = UsageAnalyzer.analyze(readEvents(ctx, now - 12 * 60 * 60_000L, now), now - 12 * 60 * 60_000L, now, s.breakResetMin * 60_000L, TimeZone.getDefault(), s.excluded)
        val run = r.runs.lastOrNull(); val cont = r.continuousMs
        var nextDelay = IDLE_POLL_MS
        if (run != null && cont > 0) {
            for (d in defs) {
                val thr = maxOf(1, d.intervalMinutes) * 60_000L
                val multiple = (cont / thr).toInt()
                if (multiple >= 1 && now >= st.snoozeUntil(d.id)) {
                    val key = "${run.startMs}#$multiple"
                    if (key != st.usageKey(d.id) && now - st.lastNotifyAt >= s.cooldownMin * 60_000L) {
                        st.setUsageKey(d.id, key); ReminderEngine.fire(ctx, d); st.lastNotifyAt = now
                    }
                }
                val remaining = thr - (cont % thr)
                nextDelay = minOf(nextDelay, maxOf(60_000L, remaining + 15_000L))
            }
        }
        scheduleCheck(ctx, nextDelay)
    }
}

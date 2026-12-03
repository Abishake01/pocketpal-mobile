package com.pocketpal.wellbeing

import java.util.Calendar
import java.util.TimeZone

enum class EvType { SCREEN_ON, SCREEN_OFF, LOCKED, UNLOCKED, APP_FG, APP_BG }
data class UsageEvent(val timeMs: Long, val type: EvType, val pkg: String = "")
data class Segment(val startMs: Long, val endMs: Long) { val ms get() = endMs - startMs }
/** A continuous-usage run: active segments separated by gaps shorter than the break threshold. [activeMs] excludes those gaps. */
data class Run(val startMs: Long, val endMs: Long, val activeMs: Long)
data class DayStat(val date: String, val screenMs: Long, val longestRunMs: Long, val runs: Int, val breaks: Int)
class UsageReport(
    val segments: List<Segment>, val runs: List<Run>, val appMs: Map<String, Long>, val days: List<DayStat>,
    /** Active usage in the current run, or 0 if the user has already taken a long-enough break. */
    val continuousMs: Long,
)

/**
 * Turns raw usage events into screen-time numbers. "Active" means screen on AND unlocked: screen-off and locked time never counts.
 * A gap shorter than [breakResetMs] does not end a continuous run; a longer one is a break and starts a new run.
 */
object UsageAnalyzer {
    private val SCREEN = setOf(EvType.SCREEN_ON, EvType.SCREEN_OFF, EvType.LOCKED, EvType.UNLOCKED)

    fun analyze(
        events: List<UsageEvent>, startMs: Long, nowMs: Long, breakResetMs: Long, tz: TimeZone, excludedPkgs: Set<String> = emptySet(),
    ): UsageReport {
        val ev = events.filter { it.timeMs in startMs..nowMs }.sortedBy { it.timeMs }
        val haveScreen = ev.any { it.type in SCREEN }
        val seg = if (haveScreen) screenSegments(ev, startMs, nowMs) else appSegments(ev, nowMs)
        val apps = appIntervals(ev, nowMs)
        // time spent in excluded apps does not count as screen time
        val excl = apps.filter { it.first in excludedPkgs }.map { Segment(it.second, it.third) }
        val counted = if (excl.isEmpty()) seg else subtract(seg, excl)
        val runs = buildRuns(counted, breakResetMs)
        val appMs = HashMap<String, Long>()
        for ((pkg, s, e) in apps) if (pkg !in excludedPkgs) appMs.merge(pkg, overlap(Segment(s, e), counted), Long::plus)
        val days = dayStats(counted, runs, breakResetMs, tz)
        val last = runs.lastOrNull()
        val continuous = if (last != null && nowMs - last.endMs < breakResetMs) last.activeMs else 0L
        return UsageReport(counted, runs, appMs.filterValues { it > 0 }, days, continuous)
    }

    private fun screenSegments(ev: List<UsageEvent>, startMs: Long, nowMs: Long): List<Segment> {
        var on = false; var locked = false
        when (ev.firstOrNull { it.type in SCREEN }?.type) { EvType.SCREEN_OFF, EvType.LOCKED -> on = true; else -> {} } // window began mid-use
        val out = ArrayList<Segment>(); var openAt = if (on && !locked) startMs else -1L
        for (e in ev) {
            when (e.type) { EvType.SCREEN_ON -> on = true; EvType.SCREEN_OFF -> on = false; EvType.LOCKED -> locked = true; EvType.UNLOCKED -> { locked = false; on = true }; else -> continue }
            val active = on && !locked
            if (active && openAt < 0) openAt = e.timeMs
            if (!active && openAt >= 0) { if (e.timeMs > openAt) out.add(Segment(openAt, e.timeMs)); openAt = -1 }
        }
        if (openAt >= 0 && nowMs > openAt) out.add(Segment(openAt, nowMs))
        return out
    }

    /** Fallback for devices that report no screen/keyguard events: treat foreground-app intervals as active time. */
    private fun appSegments(ev: List<UsageEvent>, nowMs: Long): List<Segment> {
        val raw = appIntervals(ev, nowMs).map { Segment(it.second, it.third) }.sortedBy { it.startMs }
        val out = ArrayList<Segment>()
        for (s in raw) { val l = out.lastOrNull(); if (l != null && s.startMs <= l.endMs) out[out.size - 1] = Segment(l.startMs, maxOf(l.endMs, s.endMs)) else out.add(s) }
        return out
    }

    /** (pkg, start, end) foreground intervals. A new foreground app implicitly ends the previous one. */
    private fun appIntervals(ev: List<UsageEvent>, nowMs: Long): List<Triple<String, Long, Long>> {
        val out = ArrayList<Triple<String, Long, Long>>(); var cur: String? = null; var since = 0L
        for (e in ev) when (e.type) {
            EvType.APP_FG -> { if (cur != null && e.timeMs > since) out.add(Triple(cur, since, e.timeMs)); cur = e.pkg; since = e.timeMs }
            EvType.APP_BG -> if (cur == e.pkg) { if (e.timeMs > since) out.add(Triple(cur, since, e.timeMs)); cur = null }
            EvType.SCREEN_OFF, EvType.LOCKED -> if (cur != null) { if (e.timeMs > since) out.add(Triple(cur, since, e.timeMs)); cur = null }
            else -> {}
        }
        if (cur != null && nowMs > since) out.add(Triple(cur, since, nowMs))
        return out
    }

    private fun overlap(s: Segment, segs: List<Segment>): Long { var t = 0L; for (g in segs) { val a = maxOf(s.startMs, g.startMs); val b = minOf(s.endMs, g.endMs); if (b > a) t += b - a }; return t }

    private fun subtract(segs: List<Segment>, cut: List<Segment>): List<Segment> {
        var cur = segs
        for (c in cut.sortedBy { it.startMs }) cur = cur.flatMap { s ->
            if (c.endMs <= s.startMs || c.startMs >= s.endMs) listOf(s)
            else listOfNotNull(if (c.startMs > s.startMs) Segment(s.startMs, c.startMs) else null, if (c.endMs < s.endMs) Segment(c.endMs, s.endMs) else null)
        }
        return cur
    }

    private fun buildRuns(segs: List<Segment>, breakResetMs: Long): List<Run> {
        val runs = ArrayList<Run>(); var start = 0L; var end = 0L; var active = 0L; var open = false
        for (s in segs) {
            if (open && s.startMs - end < breakResetMs) { end = s.endMs; active += s.ms }
            else { if (open) runs.add(Run(start, end, active)); start = s.startMs; end = s.endMs; active = s.ms; open = true }
        }
        if (open) runs.add(Run(start, end, active))
        return runs
    }

    private fun dateKey(t: Long, tz: TimeZone): String { val c = Calendar.getInstance(tz); c.timeInMillis = t; return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) }

    private fun dayStats(segs: List<Segment>, runs: List<Run>, breakResetMs: Long, tz: TimeZone): List<DayStat> {
        val screen = HashMap<String, Long>()
        for (s in segs) { // split at local midnight
            var a = s.startMs
            while (a < s.endMs) {
                val c = Calendar.getInstance(tz); c.timeInMillis = a; c.add(Calendar.DAY_OF_YEAR, 1)
                c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
                val b = minOf(s.endMs, c.timeInMillis); screen.merge(dateKey(a, tz), b - a, Long::plus); a = b
            }
        }
        val longest = HashMap<String, Long>(); val runCount = HashMap<String, Int>(); val breaks = HashMap<String, Int>()
        for (r in runs) { val k = dateKey(r.startMs, tz); longest.merge(k, r.activeMs, ::maxOf); runCount.merge(k, 1, Int::plus) }
        for (i in 1 until segs.size) if (segs[i].startMs - segs[i - 1].endMs >= breakResetMs) breaks.merge(dateKey(segs[i - 1].endMs, tz), 1, Int::plus)
        return screen.keys.sorted().map { DayStat(it, screen[it] ?: 0, longest[it] ?: 0, runCount[it] ?: 0, breaks[it] ?: 0) }
    }
}

import com.pocketpal.wellbeing.*
import java.util.Calendar
import java.util.TimeZone

var failures = 0
fun check(c: Boolean, msg: String) { if (!c) { failures++; println("  FAIL: $msg") } }

val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
val NY: TimeZone = TimeZone.getTimeZone("America/New_York")
fun at(tz: TimeZone, y: Int, mo: Int, d: Int, h: Int, mi: Int): Long { val c = Calendar.getInstance(tz); c.clear(); c.set(y, mo - 1, d, h, mi, 0); return c.timeInMillis }
fun fmt(t: Long, tz: TimeZone): String { val c = Calendar.getInstance(tz); c.timeInMillis = t; return "%04d-%02d-%02d %02d:%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) }
const val MIN = 60_000L
val NOQUIET = QuietHours(false)
val DEFAULT_QUIET = QuietHours(true, 22 * 60 + 30, 7 * 60)
fun def(type: ScheduleType, id: String = "r", cat: String = "custom", time: Int = -1, interval: Int = 60, days: Set<Int> = emptySet(), s: Int = -1, e: Int = -1, date: Long = 0L, enabled: Boolean = true, prio: Int = 1) =
    ReminderDef(id, id, cat, type, interval, time, date, days, s, e, 10, prio, enabled)

fun main() {
    println("== reminder schedule")
    // daily
    var r = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 7 * 60), at(IST, 2026, 3, 10, 8, 0), IST, NOQUIET)
    check(r == at(IST, 2026, 3, 11, 7, 0), "daily 07:00 after 08:00 -> next day, got ${r?.let { fmt(it, IST) }}")
    r = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 7 * 60), at(IST, 2026, 3, 10, 6, 0), IST, NOQUIET)
    check(r == at(IST, 2026, 3, 10, 7, 0), "daily 07:00 after 06:00 -> same day")
    // one time
    check(ReminderSchedule.nextTrigger(def(ScheduleType.ONE_TIME, date = at(IST, 2026, 3, 12, 9, 0)), at(IST, 2026, 3, 10, 0, 0), IST, NOQUIET) == at(IST, 2026, 3, 12, 9, 0), "one-time in future")
    check(ReminderSchedule.nextTrigger(def(ScheduleType.ONE_TIME, date = at(IST, 2026, 3, 9, 9, 0)), at(IST, 2026, 3, 10, 0, 0), IST, NOQUIET) == null, "one-time in the past never fires")
    // every hour within 08:00-22:00
    val water = def(ScheduleType.EVERY_HOURS, "water", "water", interval = 60, s = 8 * 60, e = 22 * 60)
    r = ReminderSchedule.nextTrigger(water, at(IST, 2026, 3, 10, 14, 0), IST, NOQUIET)
    check(r == at(IST, 2026, 3, 10, 15, 0), "hourly keeps cadence inside active hours")
    r = ReminderSchedule.nextTrigger(water, at(IST, 2026, 3, 10, 21, 30), IST, NOQUIET)
    check(r == at(IST, 2026, 3, 11, 8, 0), "hourly after 21:30 jumps to 08:00 tomorrow, got ${r?.let { fmt(it, IST) }}")
    r = ReminderSchedule.nextTrigger(water, at(IST, 2026, 3, 10, 3, 0), IST, NOQUIET)
    check(r == at(IST, 2026, 3, 10, 8, 0), "hourly at 03:00 waits for 08:00")
    // every 20 minutes
    check(ReminderSchedule.nextTrigger(def(ScheduleType.EVERY_MINUTES, interval = 20), at(IST, 2026, 3, 10, 10, 0), IST, NOQUIET) == at(IST, 2026, 3, 10, 10, 20), "every 20 minutes")
    // weekdays
    val mwf = def(ScheduleType.WEEKDAYS, time = 18 * 60, days = setOf(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY))
    r = ReminderSchedule.nextTrigger(mwf, at(IST, 2026, 3, 10, 19, 0), IST, NOQUIET) // Tue 10 Mar 2026
    check(r == at(IST, 2026, 3, 11, 18, 0), "weekdays Tue 19:00 -> Wed 18:00, got ${r?.let { fmt(it, IST) }}")
    r = ReminderSchedule.nextTrigger(mwf, at(IST, 2026, 3, 13, 19, 0), IST, NOQUIET) // Fri after 18:00
    check(r == at(IST, 2026, 3, 16, 18, 0), "weekdays Fri evening -> next Monday, got ${r?.let { fmt(it, IST) }}")
    check(ReminderSchedule.nextTrigger(def(ScheduleType.WEEKLY, time = 9 * 60, days = setOf(Calendar.SUNDAY)), at(IST, 2026, 3, 10, 0, 0), IST, NOQUIET) == at(IST, 2026, 3, 15, 9, 0), "weekly Sunday")
    // quiet hours
    r = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 23 * 60), at(IST, 2026, 3, 10, 12, 0), IST, DEFAULT_QUIET)
    check(r == at(IST, 2026, 3, 11, 7, 0), "23:00 reminder pushed out of quiet hours to 07:00, got ${r?.let { fmt(it, IST) }}")
    r = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, "sleep", "sleep", time = 22 * 60 + 30), at(IST, 2026, 3, 10, 12, 0), IST, DEFAULT_QUIET)
    check(r == at(IST, 2026, 3, 10, 22, 30), "sleep reminder is allowed inside quiet hours")
    r = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 7 * 60), at(IST, 2026, 3, 10, 12, 0), IST, DEFAULT_QUIET)
    check(r == at(IST, 2026, 3, 11, 7, 0), "07:00 is the end of quiet hours (allowed)")
    // disabled / usage driven
    check(ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 480, enabled = false), 0L, IST, NOQUIET) == null, "disabled -> null")
    check(ReminderSchedule.nextTrigger(def(ScheduleType.AFTER_USAGE), 0L, IST, NOQUIET) == null, "usage-driven reminders have no clock time")
    // never the same moment twice
    var t = at(IST, 2026, 3, 10, 0, 0); var prev = 0L; var ok = true
    repeat(60) { val n = ReminderSchedule.nextTrigger(water, t, IST, DEFAULT_QUIET)!!; if (n <= t || n <= prev) ok = false; prev = n; t = n }
    check(ok, "60 consecutive triggers are strictly increasing (no duplicates)")
    // time zones / DST
    val daily9 = def(ScheduleType.DAILY, time = 9 * 60)
    val a = ReminderSchedule.nextTrigger(daily9, at(NY, 2026, 3, 7, 12, 0), NY, NOQUIET)!!  // Sat 7 Mar -> Sun 8 Mar (DST starts)
    val b = ReminderSchedule.nextTrigger(daily9, a, NY, NOQUIET)!!
    check(fmt(a, NY).endsWith("09:00") && fmt(b, NY).endsWith("09:00"), "daily 09:00 stays 09:00 local across DST: ${fmt(a, NY)} / ${fmt(b, NY)}")
    check(b - a == 24 * 60 * MIN, "Mar 8 -> Mar 9 in New York is 24h (clocks changed overnight before 09:00)")
    val c = ReminderSchedule.nextTrigger(def(ScheduleType.DAILY, time = 2 * 60 + 30), at(NY, 2026, 3, 7, 12, 0), NY, NOQUIET)!!
    check(c > at(NY, 2026, 3, 7, 12, 0) && c - at(NY, 2026, 3, 7, 12, 0) < 36 * 60 * MIN, "02:30 on the spring-forward day (non-existent) still yields a sane time: ${fmt(c, NY)}")
    check(ReminderSchedule.nextTrigger(daily9, at(IST, 2026, 3, 10, 0, 0), IST, NOQUIET) != ReminderSchedule.nextTrigger(daily9, at(IST, 2026, 3, 10, 0, 0), NY, NOQUIET), "changing time zone changes the trigger")
    // overload control
    val due = listOf(def(ScheduleType.DAILY, "a", prio = 1), def(ScheduleType.DAILY, "b", prio = 3), def(ScheduleType.DAILY, "c", prio = 2))
    val p = ReminderSchedule.primary(due)!!
    check(p.first.id == "b" && p.second.map { it.id }.toSet() == setOf("a", "c"), "highest priority wins, others are folded in")

    println("== usage analyzer")
    val day = at(IST, 2026, 3, 10, 0, 0); val now0 = at(IST, 2026, 3, 10, 23, 0)
    fun ev(h: Int, m: Int, type: EvType, pkg: String = "", d: Int = 10) = UsageEvent(at(IST, 2026, 3, d, h, m), type, pkg)
    val BR = 5 * MIN
    // A: short gap does not break the run
    var rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 20, EvType.SCREEN_OFF), ev(9, 22, EvType.SCREEN_ON), ev(9, 45, EvType.SCREEN_OFF)), day, at(IST, 2026, 3, 10, 9, 46), BR, IST)
    check(rep.runs.size == 1 && rep.runs[0].activeMs == 43 * MIN, "2-minute gap keeps one run, gap excluded: ${rep.runs.map { it.activeMs / MIN }}")
    check(rep.continuousMs == 43 * MIN, "continuous usage at 09:46 is 43 min, got ${rep.continuousMs / MIN}")
    rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 20, EvType.SCREEN_OFF), ev(9, 22, EvType.SCREEN_ON), ev(9, 45, EvType.SCREEN_OFF)), day, at(IST, 2026, 3, 10, 9, 51), BR, IST)
    check(rep.continuousMs == 0L, "after a 6-minute break the continuous counter resets")
    // B: long gap = break
    rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 20, EvType.SCREEN_OFF), ev(9, 26, EvType.SCREEN_ON), ev(9, 40, EvType.SCREEN_OFF)), day, now0, BR, IST)
    check(rep.runs.size == 2 && rep.days[0].breaks == 1 && rep.days[0].screenMs == 34 * MIN, "6-minute gap = break and new run: runs=${rep.runs.size} breaks=${rep.days.firstOrNull()?.breaks}")
    check(rep.days[0].longestRunMs == 20 * MIN, "longest run is 20 min")
    // C: locked time is not usage
    rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 10, EvType.LOCKED), ev(9, 30, EvType.UNLOCKED), ev(9, 40, EvType.SCREEN_OFF)), day, now0, BR, IST)
    check(rep.days[0].screenMs == 20 * MIN && rep.runs.size == 2, "locked 20 minutes excluded: screen=${rep.days[0].screenMs / MIN} runs=${rep.runs.size}")
    // D: apps + excluded apps
    val apps = listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 0, EvType.APP_FG, "chrome"), ev(9, 10, EvType.APP_BG, "chrome"), ev(9, 10, EvType.APP_FG, "whatsapp"), ev(9, 20, EvType.APP_BG, "whatsapp"), ev(9, 20, EvType.SCREEN_OFF))
    rep = UsageAnalyzer.analyze(apps, day, now0, BR, IST)
    check(rep.appMs["chrome"] == 10 * MIN && rep.appMs["whatsapp"] == 10 * MIN && rep.days[0].screenMs == 20 * MIN, "per-app time: ${rep.appMs.mapValues { it.value / MIN }}")
    rep = UsageAnalyzer.analyze(apps, day, now0, BR, IST, setOf("whatsapp"))
    check(rep.days[0].screenMs == 10 * MIN && "whatsapp" !in rep.appMs, "excluded app is removed from totals")
    // E: crossing midnight
    rep = UsageAnalyzer.analyze(listOf(ev(23, 50, EvType.SCREEN_ON), ev(0, 20, EvType.SCREEN_OFF, d = 11)), day, at(IST, 2026, 3, 11, 12, 0), BR, IST)
    check(rep.days.size == 2 && rep.days[0].screenMs == 10 * MIN && rep.days[1].screenMs == 20 * MIN, "midnight split: ${rep.days.map { it.date + ":" + it.screenMs / MIN }}")
    // F: no screen events -> fall back to app foreground time
    rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.APP_FG, "a"), ev(9, 10, EvType.APP_BG, "a"), ev(9, 12, EvType.APP_FG, "b"), ev(9, 20, EvType.APP_BG, "b")), day, now0, BR, IST)
    check(rep.days[0].screenMs == 18 * MIN && rep.runs.size == 1, "fallback without screen events: ${rep.days.firstOrNull()?.screenMs?.div(MIN)}")
    // G: window begins mid-use
    rep = UsageAnalyzer.analyze(listOf(ev(9, 10, EvType.SCREEN_OFF)), at(IST, 2026, 3, 10, 9, 0), now0, BR, IST)
    check(rep.days.firstOrNull()?.screenMs == 10 * MIN, "usage already in progress at window start is counted")
    // H: continuous across app switches reaches the 30 minute trigger
    val sw = listOf(ev(9, 0, EvType.SCREEN_ON), ev(9, 0, EvType.APP_FG, "a"), ev(9, 10, EvType.APP_FG, "b"), ev(9, 20, EvType.APP_FG, "c"), ev(9, 30, EvType.APP_FG, "a"))
    rep = UsageAnalyzer.analyze(sw, day, at(IST, 2026, 3, 10, 9, 31), BR, IST)
    check(rep.continuousMs >= 30 * MIN, "continuous across app switches: ${rep.continuousMs / MIN} min")
    // screen currently on
    rep = UsageAnalyzer.analyze(listOf(ev(9, 0, EvType.SCREEN_ON)), day, at(IST, 2026, 3, 10, 9, 12), BR, IST)
    check(rep.continuousMs == 12 * MIN, "still-active session counts up to now")

    println(if (failures == 0) "ALL WELLBEING CHECKS PASSED" else "$failures FAILURES")
    kotlin.system.exitProcess(if (failures == 0) 0 else 1)
}

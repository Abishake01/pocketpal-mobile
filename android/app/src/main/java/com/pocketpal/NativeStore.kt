package com.pocketpal

import android.content.Context
import com.pocketpal.wellbeing.QuietHours
import com.pocketpal.wellbeing.ReminderDef
import com.pocketpal.wellbeing.ScheduleType
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the background code needs, kept natively so alarms, notifications and the usage monitor work with the React Native
 * runtime stopped. JS owns the user's data (SQLite) and pushes a snapshot here; native queues events (reminder done, water drunk...)
 * for JS to import the next time the app opens.
 */
class NativeStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("pocketpal_wellbeing", Context.MODE_PRIVATE)

    data class Settings(
        val quiet: QuietHours = QuietHours(), val cooldownMin: Int = 3, val glassMl: Int = 250,
        val usageEnabled: Boolean = true, val breakResetMin: Int = 5, val excluded: Set<String> = emptySet(), val personality: String = "friendly",
        /** While now < focusUntil only priority-3 reminders (e.g. the focus-end one) are shown; the rest wait until the session ends. */
        val focusUntil: Long = 0L,
    )

    private fun hm(s: String?, fallback: Int): Int = s?.split(":")?.let { if (it.size == 2) (it[0].toIntOrNull() ?: 0) * 60 + (it[1].toIntOrNull() ?: 0) else null } ?: fallback

    /** Validates and stores a snapshot. Reminders whose definition changed (or were removed) lose their cached next-fire time. */
    fun saveSnapshot(json: String) {
        val root = JSONObject(json)
        val arr = root.optJSONArray("reminders") ?: JSONArray()
        val old = JSONObject(sp.getString("defs", "{}") ?: "{}")
        val fresh = JSONObject(); val next = nextAt().toMutableMap()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i); val id = r.getString("id"); val s = r.toString()
            fresh.put(id, s); if (old.optString(id) != s) next.remove(id)
        }
        for (id in old.keys()) if (!fresh.has(id)) next.remove(id)
        sp.edit().putString("snapshot", root.optJSONObject("settings")?.toString() ?: "{}").putString("defs", fresh.toString()).apply()
        setNextAt(next)
    }

    fun settings(): Settings {
        val o = JSONObject(sp.getString("snapshot", "{}") ?: "{}")
        val q = o.optJSONObject("quiet"); val u = o.optJSONObject("usage")
        val ex = HashSet<String>(); u?.optJSONArray("excluded")?.let { for (i in 0 until it.length()) ex.add(it.getString(i)) }
        return Settings(
            QuietHours(q?.optBoolean("enabled", true) ?: true, hm(q?.optString("start"), 22 * 60 + 30), hm(q?.optString("end"), 7 * 60)),
            o.optInt("cooldownMin", 3), o.optInt("glassMl", 250), u?.optBoolean("enabled", true) ?: true, u?.optInt("breakResetMin", 5) ?: 5, ex,
            o.optString("personality", "friendly"), o.optLong("focusUntil", 0L),
        )
    }

    fun reminders(): List<ReminderDef> {
        val defs = JSONObject(sp.getString("defs", "{}") ?: "{}"); val out = ArrayList<ReminderDef>()
        for (id in defs.keys()) runCatching {
            val r = JSONObject(defs.getString(id))
            val days = HashSet<Int>(); r.optJSONArray("days")?.let { for (i in 0 until it.length()) days.add(it.getInt(i) + 1) } // JS 0=Sun -> Calendar 1=Sun
            val msgs = ArrayList<String>(); r.optJSONArray("messages")?.let { for (i in 0 until it.length()) msgs.add(it.getString(i)) }
            out.add(ReminderDef(
                id = id, title = r.optString("title", "Reminder"), category = r.optString("category", "custom"), type = ScheduleType.parse(r.optString("type", "daily")),
                intervalMinutes = r.optInt("intervalMinutes", 60), timeMin = hm(r.optString("time", ""), -1), dateMs = r.optLong("dateMs", 0L), days = days,
                activeStartMin = hm(r.optString("activeStart", ""), -1), activeEndMin = hm(r.optString("activeEnd", ""), -1),
                snoozeMinutes = r.optInt("snooze", 10), priority = r.optInt("priority", 1), enabled = r.optBoolean("enabled", true), messages = msgs,
                animation = r.optString("animation", "reminder"), sound = r.optBoolean("sound", true), vibrate = r.optBoolean("vibrate", true),
            ))
        }
        return out
    }

    fun nextAt(): Map<String, Long> { val o = JSONObject(sp.getString("nextAt", "{}") ?: "{}"); return o.keys().asSequence().associateWith { o.getLong(it) } }
    fun setNextAt(m: Map<String, Long>) { val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }; sp.edit().putString("nextAt", o.toString()).apply() }

    var lastNotifyAt: Long get() = sp.getLong("lastNotifyAt", 0L); set(v) { sp.edit().putLong("lastNotifyAt", v).apply() }
    fun usageKey(id: String): String = sp.getString("ukey_$id", "") ?: ""
    fun setUsageKey(id: String, key: String) { sp.edit().putString("ukey_$id", key).apply() }
    fun snoozeUntil(id: String): Long = sp.getLong("snooze_$id", 0L)
    fun setSnoozeUntil(id: String, t: Long) { sp.edit().putLong("snooze_$id", t).apply() }

    /** Queue an event for JS (type: triggered | completed | snoozed | skipped | dismissed | water | break | missed). Capped at 500. */
    @Synchronized fun pushEvent(type: String, reminderId: String = "", amountMl: Int = 0) {
        val arr = JSONArray(sp.getString("events", "[]") ?: "[]")
        arr.put(JSONObject().put("type", type).put("id", reminderId).put("ml", amountMl).put("at", System.currentTimeMillis()))
        val trimmed = if (arr.length() > 500) JSONArray((arr.length() - 500 until arr.length()).map { arr.get(it) }) else arr
        sp.edit().putString("events", trimmed.toString()).apply()
    }

    @Synchronized fun drainEvents(): String { val s = sp.getString("events", "[]") ?: "[]"; sp.edit().putString("events", "[]").apply(); return s }
}

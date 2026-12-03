import type {SqlDb} from './types';
import {DEFAULT_REMINDERS, Priority, Reminder, ScheduleType} from '../domain/reminders';
import {dateKey, startOfDay} from '../domain/time';

// ------------------------------------------------------------------ reminders
interface Row { [k: string]: any }

function fromRow(r: Row): Reminder {
  const hours = r.active_hours ? JSON.parse(r.active_hours) : null;
  return {
    id: r.id, title: r.title, description: r.description ?? '', category: r.category, message: r.message ?? '', scheduleType: r.schedule_type as ScheduleType,
    intervalMinutes: r.interval_minutes ?? null, time: r.scheduled_time ?? null, startDate: r.start_date ?? null, repeatDays: JSON.parse(r.repeat_days || '[]'),
    activeStart: hours?.start ?? null, activeEnd: hours?.end ?? null, animation: r.animation_type, snooze: r.snooze_duration, priority: r.priority as Priority,
    enabled: !!r.enabled, sound: !!r.sound, vibrate: !!r.vibrate, builtin: !!r.is_builtin,
  };
}

export async function listReminders(db: SqlDb): Promise<Reminder[]> {
  return (await db.all<Row>('SELECT * FROM reminders ORDER BY is_builtin DESC, sort_order, rowid')).map(fromRow);
}

export async function saveReminder(db: SqlDb, r: Reminder): Promise<void> {
  const hours = r.activeStart && r.activeEnd ? JSON.stringify({start: r.activeStart, end: r.activeEnd}) : null;
  await db.run(
    `INSERT INTO reminders (id,title,description,category,schedule_type,interval_minutes,scheduled_time,repeat_days,active_hours,animation_type,snooze_duration,priority,enabled,is_builtin,message,sound,vibrate,start_date)
     VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
     ON CONFLICT(id) DO UPDATE SET title=excluded.title, description=excluded.description, category=excluded.category, schedule_type=excluded.schedule_type,
       interval_minutes=excluded.interval_minutes, scheduled_time=excluded.scheduled_time, repeat_days=excluded.repeat_days, active_hours=excluded.active_hours,
       animation_type=excluded.animation_type, snooze_duration=excluded.snooze_duration, priority=excluded.priority, enabled=excluded.enabled,
       message=excluded.message, sound=excluded.sound, vibrate=excluded.vibrate, start_date=excluded.start_date`,
    [r.id, r.title.trim(), r.description, r.category, r.scheduleType, r.intervalMinutes, r.time, JSON.stringify(r.repeatDays), hours, r.animation, r.snooze,
      r.priority, r.enabled ? 1 : 0, r.builtin ? 1 : 0, r.message, r.sound ? 1 : 0, r.vibrate ? 1 : 0, r.startDate],
  );
}

export async function deleteReminder(db: SqlDb, id: string): Promise<void> { await db.run('DELETE FROM reminders WHERE id = ?', [id]); }
export async function setReminderEnabled(db: SqlDb, id: string, enabled: boolean): Promise<void> { await db.run('UPDATE reminders SET enabled = ? WHERE id = ?', [enabled ? 1 : 0, id]); }

/** Inserts the built-in templates the first time (when there are no reminders at all). Returns true if it seeded. */
export async function seedDefaults(db: SqlDb): Promise<boolean> {
  const [{n}] = await db.all<{n: number}>('SELECT COUNT(*) AS n FROM reminders');
  if (Number(n) > 0) return false;
  for (const r of DEFAULT_REMINDERS) await saveReminder(db, r);
  return true;
}

// ------------------------------------------------------------------ water
export async function addWater(db: SqlDb, ml: number, at: number = Date.now()): Promise<void> {
  if (!(ml > 0 && ml <= 5000)) throw new Error('Water amount must be between 1 and 5000 ml.');
  await db.run('INSERT INTO water_intake (amount_ml, recorded_at) VALUES (?, ?)', [Math.round(ml), at]);
}

export async function undoLastWater(db: SqlDb): Promise<void> { await db.run('DELETE FROM water_intake WHERE id = (SELECT id FROM water_intake ORDER BY recorded_at DESC, id DESC LIMIT 1)'); }

/** Total millilitres per local day for the last [days] days (oldest first, zero-filled). */
export async function waterByDay(db: SqlDb, days: number, now: number = Date.now()): Promise<{date: string; ml: number}[]> {
  const from = startOfDay(now - (days - 1) * 86400000);
  const rows = await db.all<{recorded_at: number; amount_ml: number}>('SELECT recorded_at, amount_ml FROM water_intake WHERE recorded_at >= ?', [from]);
  const sums = new Map<string, number>();
  for (const r of rows) sums.set(dateKey(Number(r.recorded_at)), (sums.get(dateKey(Number(r.recorded_at))) ?? 0) + Number(r.amount_ml));
  return Array.from({length: days}, (_, i) => { const k = dateKey(now - (days - 1 - i) * 86400000); return {date: k, ml: sums.get(k) ?? 0}; });
}

export async function waterToday(db: SqlDb, now: number = Date.now()): Promise<number> { return (await waterByDay(db, 1, now))[0].ml; }

// ------------------------------------------------------------------ native events -> history
export interface NativeEvent { type: string; id: string; ml: number; at: number }
const STATUS: Record<string, [string, number]> = {triggered: ['triggered', 1], completed: ['completed', 2], snoozed: ['snoozed', 3], skipped: ['skipped', 4], dismissed: ['dismissed', 5], missed: ['missed', 6]};

/** Imports what native code recorded while JS was stopped. Safe to call repeatedly (history rows are unique per reminder+moment+type). */
export async function recordNativeEvents(db: SqlDb, events: NativeEvent[]): Promise<{water: number; history: number}> {
  let water = 0, history = 0;
  for (const e of events) {
    if (e.type === 'water' && e.ml > 0) { await addWater(db, e.ml, e.at); water++; continue; }
    const s = STATUS[e.type]; if (!s || !e.id) continue;
    // scheduled_at = ms * 10 + status code keeps rows unique when several events share a millisecond; triggered_at holds the real time.
    await db.run(
      `INSERT OR IGNORE INTO reminder_history (reminder_id, scheduled_at, triggered_at, completed_at, status)
       SELECT ?, ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM reminders WHERE id = ?)`,
      [e.id, e.at * 10 + s[1], e.at, s[0] === 'completed' ? e.at : null, s[0], e.id],
    );
    history++;
  }
  return {water, history};
}

export interface ReminderStats { triggered: number; completed: number; snoozed: number; skipped: number; dismissed: number; missed: number }
export async function reminderStats(db: SqlDb, sinceMs: number, untilMs: number = Date.now() + 1): Promise<ReminderStats> {
  const rows = await db.all<{status: string; n: number}>('SELECT status, COUNT(*) AS n FROM reminder_history WHERE triggered_at >= ? AND triggered_at < ? GROUP BY status', [sinceMs, untilMs]);
  const m: Record<string, number> = {}; rows.forEach(r => { m[r.status] = Number(r.n); });
  return {triggered: m.triggered ?? 0, completed: m.completed ?? 0, snoozed: m.snoozed ?? 0, skipped: m.skipped ?? 0, dismissed: m.dismissed ?? 0, missed: m.missed ?? 0};
}

/** Share of shown reminders that were completed (0..1), or null when there is no data. Never invents a number. */
export const completionRate = (s: ReminderStats): number | null => (s.triggered > 0 ? Math.min(1, s.completed / s.triggered) : null);

// ------------------------------------------------------------------ focus sessions
export async function startFocus(db: SqlDb, plannedMin: number, at: number = Date.now()): Promise<number> {
  await db.run("INSERT INTO focus_sessions (planned_duration, started_at, status) VALUES (?, ?, 'running')", [plannedMin, at]);
  const [{id}] = await db.all<{id: number}>('SELECT last_insert_rowid() AS id'); return Number(id);
}
export async function finishFocus(db: SqlDb, id: number, status: 'completed' | 'cancelled', at: number = Date.now()): Promise<void> {
  await db.run("UPDATE focus_sessions SET status = ?, completed_at = ?, actual_duration = MAX(0, CAST((? - started_at) / 60000 AS INTEGER)) WHERE id = ? AND status = 'running'", [status, at, at, id]);
}
export async function focusStats(db: SqlDb, sinceMs: number): Promise<{completed: number; minutes: number}> {
  const [r] = await db.all<{n: number; m: number | null}>("SELECT COUNT(*) AS n, SUM(actual_duration) AS m FROM focus_sessions WHERE status = 'completed' AND started_at >= ?", [sinceMs]);
  return {completed: Number(r.n), minutes: Number(r.m ?? 0)};
}

// ------------------------------------------------------------------ usage history (real numbers only)
export interface DayUsage { date: string; screenMs: number; longestRunMs: number; breaks: number }
export async function saveDailyUsage(db: SqlDb, days: DayUsage[]): Promise<void> {
  for (const d of days) {
    await db.run(
      `INSERT INTO daily_usage_summary (date, total_screen_time, longest_session, breaks_taken) VALUES (?,?,?,?)
       ON CONFLICT(date) DO UPDATE SET total_screen_time = excluded.total_screen_time, longest_session = excluded.longest_session, breaks_taken = excluded.breaks_taken`,
      [d.date, Math.round(d.screenMs), Math.round(d.longestRunMs), d.breaks]);
  }
}
export async function getDailyUsage(db: SqlDb, limit: number): Promise<DayUsage[]> {
  const rows = await db.all<Row>('SELECT * FROM daily_usage_summary ORDER BY date DESC LIMIT ?', [limit]);
  return rows.reverse().map(r => ({date: r.date, screenMs: Number(r.total_screen_time), longestRunMs: Number(r.longest_session), breaks: Number(r.breaks_taken)}));
}

// ------------------------------------------------------------------ privacy
export async function clearUsageHistory(db: SqlDb): Promise<void> {
  await db.run('DELETE FROM daily_usage_summary'); await db.run('DELETE FROM screen_usage_sessions');
}

/** Deletes everything the user created (reminders, history, water, focus, usage). Characters stay (they are app data, not user data). */
export async function resetAllData(db: SqlDb): Promise<void> {
  for (const t of ['reminder_history', 'reminders', 'water_intake', 'focus_sessions', 'daily_usage_summary', 'screen_usage_sessions', 'excluded_applications']) await db.run(`DELETE FROM ${t}`);
}

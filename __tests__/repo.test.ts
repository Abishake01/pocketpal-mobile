import {migrate} from '../src/db/migrate';
import {LATEST_VERSION} from '../src/db/migrations';
import {createNodeDb} from '../test-utils/sqliteNode';
import * as repo from '../src/db/repo';
import {DEFAULT_REMINDERS, buildSnapshot, messagesFor, newReminder, scheduleSummary, validateReminder} from '../src/domain/reminders';
import {dateKey, fmtDuration, fmtWhen, hm, fromMinutes, startOfDay} from '../src/domain/time';

async function fresh() { const db = createNodeDb(); await migrate(db); return db; }

describe('migrations', () => {
  it('reach the latest version including the reminder editor columns', async () => {
    const db = createNodeDb(); expect(await migrate(db)).toBe(LATEST_VERSION); expect(LATEST_VERSION).toBeGreaterThanOrEqual(3);
    const cols = (await db.all<{name: string}>('PRAGMA table_info(reminders)')).map(c => c.name);
    for (const c of ['message', 'sound', 'vibrate', 'start_date']) expect(cols).toContain(c);
  });
});

describe('reminders', () => {
  it('seeds the eight spec templates once, with only screen-time and water enabled', async () => {
    const db = await fresh();
    expect(await repo.seedDefaults(db)).toBe(true); expect(await repo.seedDefaults(db)).toBe(false);
    const list = await repo.listReminders(db);
    expect(list).toHaveLength(8);
    expect(list.filter(r => r.enabled).map(r => r.id).sort()).toEqual(['builtin-screen-time', 'builtin-water']);
    const sleep = list.find(r => r.id === 'builtin-sleep')!; expect(sleep.time).toBe('22:30');
    expect(list.find(r => r.id === 'builtin-morning')!.time).toBe('07:00');
    expect(list.find(r => r.id === 'builtin-posture')!.intervalMinutes).toBe(45);
  });

  it('round-trips every field, edits, toggles and deletes', async () => {
    const db = await fresh();
    const r = newReminder({title: 'Study for exams', description: 'Chapter 4', category: 'study', message: 'Mission alert! Study time.', scheduleType: 'weekdays', time: '18:00',
      repeatDays: [1, 3, 5], activeStart: '08:00', activeEnd: '22:00', priority: 3, snooze: 15, sound: false, vibrate: true, animation: 'wave'});
    await repo.saveReminder(db, r);
    expect(await repo.listReminders(db)).toEqual([r]);
    await repo.saveReminder(db, {...r, title: 'Study', time: '19:30'});
    expect((await repo.listReminders(db))[0]).toMatchObject({title: 'Study', time: '19:30', repeatDays: [1, 3, 5]});
    await repo.setReminderEnabled(db, r.id, false); expect((await repo.listReminders(db))[0].enabled).toBe(false);
    await repo.deleteReminder(db, r.id); expect(await repo.listReminders(db)).toEqual([]);
  });

  it('validates the editor input', () => {
    expect(validateReminder(newReminder({title: ''}))).toContain('Give the reminder a title.');
    expect(validateReminder(newReminder({title: 'x', scheduleType: 'weekdays', time: '09:00', repeatDays: []}))).toContain('Pick at least one day.');
    expect(validateReminder(newReminder({title: 'x', scheduleType: 'one_time', startDate: Date.now() - 1000}))).toContain('Pick a date and time in the future.');
    expect(validateReminder(newReminder({title: 'x', scheduleType: 'every_minutes', intervalMinutes: null}))).toContain('Choose an interval.');
    expect(validateReminder(newReminder({title: 'x', scheduleType: 'daily', time: '09:00'}))).toEqual([]);
  });

  it('builds the native snapshot with messages, days and settings', () => {
    const json = JSON.parse(buildSnapshot(DEFAULT_REMINDERS, {quiet: {enabled: true, start: '22:30', end: '07:00'}, glassMl: 250, usage: {enabled: true, breakResetMin: 5, excluded: ['com.x']}, personality: 'superhero', focusUntil: 123}));
    expect(json.settings).toMatchObject({glassMl: 250, personality: 'superhero', focusUntil: 123, usage: {excluded: ['com.x']}});
    expect(json.reminders).toHaveLength(8);
    const water = json.reminders.find((r: any) => r.id === 'builtin-water');
    expect(water).toMatchObject({type: 'every_hours', intervalMinutes: 60, activeStart: '08:00', activeEnd: '22:00', category: 'water', enabled: true});
    expect(water.messages).toContain('Hydration time! Superheroes need water too.');
    expect(messagesFor({category: 'custom', message: ' Call mom ', title: 'x'}, 'friendly')).toEqual(['Call mom']);
    expect(messagesFor({category: 'custom', message: '', title: 'Take pills'}, 'friendly')).toEqual(['Take pills']);
  });

  it('summarises schedules for the list', () => {
    expect(scheduleSummary(newReminder({scheduleType: 'every_hours', intervalMinutes: 120}))).toBe('Every 2 hours');
    expect(scheduleSummary(newReminder({scheduleType: 'after_usage', intervalMinutes: 30}))).toBe('After 30 min of phone use');
    expect(scheduleSummary(newReminder({scheduleType: 'weekdays', time: '09:00', repeatDays: [1, 2]}))).toBe('Mon, Tue at 09:00');
  });
});

describe('water, history, focus, usage', () => {
  it('tracks water per day and rejects bad amounts', async () => {
    const db = await fresh(); const now = Date.now();
    await repo.addWater(db, 250, now); await repo.addWater(db, 500, now - 1000);
    await repo.addWater(db, 300, now - 86400000);
    expect(await repo.waterToday(db, now)).toBe(750);
    const week = await repo.waterByDay(db, 7, now);
    expect(week).toHaveLength(7); expect(week[6].ml).toBe(750); expect(week[5].ml).toBe(300); expect(week[0].ml).toBe(0);
    await expect(repo.addWater(db, -5)).rejects.toThrow(); await expect(repo.addWater(db, 99999)).rejects.toThrow();
    await repo.undoLastWater(db); expect(await repo.waterToday(db, now)).toBe(500);
  });

  it('imports native events once, links them to real reminders only, and computes honest stats', async () => {
    const db = await fresh(); await repo.seedDefaults(db); const now = Date.now();
    const ev = [
      {type: 'triggered', id: 'builtin-water', ml: 0, at: now - 5000}, {type: 'completed', id: 'builtin-water', ml: 0, at: now - 4000}, {type: 'water', id: 'builtin-water', ml: 250, at: now - 4000},
      {type: 'triggered', id: 'builtin-screen-time', ml: 0, at: now - 3000}, {type: 'snoozed', id: 'builtin-screen-time', ml: 0, at: now - 2900},
      {type: 'triggered', id: 'focus-end', ml: 0, at: now - 1000}, // transient reminder not in the table: must be skipped, not crash
      {type: 'combined', id: 'builtin-water', ml: 0, at: now - 900}, {type: 'break', id: 'builtin-screen-time', ml: 0, at: now - 800},
    ];
    const r1 = await repo.recordNativeEvents(db, ev);
    expect(r1.water).toBe(1);
    await repo.recordNativeEvents(db, ev); // importing the same events again must not duplicate history
    const s = await repo.reminderStats(db, now - 86400000);
    expect(s).toMatchObject({triggered: 2, completed: 1, snoozed: 1});
    expect(repo.completionRate(s)).toBe(0.5);
    expect(repo.completionRate({triggered: 0, completed: 0, snoozed: 0, skipped: 0, dismissed: 0, missed: 0})).toBeNull();
  });

  it('records focus sessions', async () => {
    const db = await fresh(); const t0 = Date.now() - 26 * 60000;
    const id = await repo.startFocus(db, 25, t0); await repo.finishFocus(db, id, 'completed', t0 + 25 * 60000);
    const id2 = await repo.startFocus(db, 45, t0); await repo.finishFocus(db, id2, 'cancelled', t0 + 5 * 60000);
    expect(await repo.focusStats(db, t0 - 1000)).toEqual({completed: 1, minutes: 25});
  });

  it('stores daily usage, then clears history and resets everything on request', async () => {
    const db = await fresh(); await repo.seedDefaults(db);
    await repo.saveDailyUsage(db, [{date: '2026-03-09', screenMs: 3600000, longestRunMs: 1800000, breaks: 3}, {date: '2026-03-10', screenMs: 7200000, longestRunMs: 2400000, breaks: 5}]);
    await repo.saveDailyUsage(db, [{date: '2026-03-10', screenMs: 7300000, longestRunMs: 2400000, breaks: 6}]); // upsert, not duplicate
    const u = await repo.getDailyUsage(db, 7); expect(u).toHaveLength(2); expect(u[1]).toEqual({date: '2026-03-10', screenMs: 7300000, longestRunMs: 2400000, breaks: 6});
    await repo.clearUsageHistory(db); expect(await repo.getDailyUsage(db, 7)).toEqual([]);
    await repo.addWater(db, 250); await repo.resetAllData(db);
    expect(await repo.listReminders(db)).toEqual([]); expect(await repo.waterToday(db)).toBe(0);
    expect((await db.all('SELECT id FROM characters')).length).toBe(8); // app data survives a user-data reset
  });
});

describe('time helpers', () => {
  it('formats durations, clocks and relative days', () => {
    expect(fmtDuration(25 * 60000)).toBe('25m'); expect(fmtDuration(65 * 60000)).toBe('1h 05m'); expect(fmtDuration(0)).toBe('0m'); expect(fmtDuration(-5)).toBe('0m');
    const now = new Date(2026, 2, 10, 12, 0).getTime();
    expect(fmtWhen(new Date(2026, 2, 10, 16, 30).getTime(), now)).toBe('Today 4:30 PM');
    expect(fmtWhen(new Date(2026, 2, 11, 7, 0).getTime(), now)).toBe('Tomorrow 7:00 AM');
    expect(hm('22:30')).toBe(1350); expect(fromMinutes(1350)).toBe('22:30'); expect(fromMinutes(-30)).toBe('23:30');
    expect(dateKey(new Date(2026, 2, 5))).toBe('2026-03-05'); expect(startOfDay(new Date(2026, 2, 5, 15, 3).getTime())).toBe(new Date(2026, 2, 5).getTime());
  });
});

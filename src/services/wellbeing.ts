import {create} from 'zustand';
import {getDb} from '../db/nitroAdapter';
import type {SqlDb} from '../db/types';
import {listReminders, recordNativeEvents, saveDailyUsage, seedDefaults} from '../db/repo';
import {buildSnapshot, newReminder, Reminder} from '../domain/reminders';
import {usePrefs} from '../store/preferences';
import {PocketPal} from '../native/PocketPalNative';

/** Screens re-read their data when `version` changes (after edits, imported native events, or the app coming to the foreground). */
interface WellbeingState {
  version: number;
  nextTriggers: Record<string, number>;
  bump: () => void;
  setNext: (m: Record<string, number>) => void;
}
export const useWellbeing = create<WellbeingState>(set => ({
  version: 0, nextTriggers: {},
  bump: () => set(s => ({version: s.version + 1})),
  setNext: m => set({nextTriggers: m}),
}));

/** The transient "focus ended" reminder: a one-time alarm so a finished session is announced even if the app is closed. */
export function focusEndReminder(endsAt: number): Reminder {
  return newReminder({id: 'focus-end', title: 'Focus session complete', category: 'focus', scheduleType: 'one_time', time: null, startDate: endsAt, priority: 3, snooze: 5,
    message: 'Focus session complete. Great work!', builtin: false});
}

/** Pushes the current reminders and settings to native code and remembers when each will next fire. Never throws (native may be missing on non-Android). */
export async function syncNative(db?: SqlDb): Promise<void> {
  if (!PocketPal.isAvailable) return;
  try {
    const d = db ?? (await getDb());
    const p = usePrefs.getState();
    const extra = p.focusEndsAt > Date.now() ? [focusEndReminder(p.focusEndsAt)] : [];
    const json = buildSnapshot(await listReminders(d), {
      quiet: p.quietHours, glassMl: p.glassMl, usage: {enabled: p.usage.enabled, breakResetMin: p.usage.breakResetMin, excluded: p.usage.excluded},
      personality: p.personality, focusUntil: p.focusEndsAt > Date.now() ? p.focusEndsAt : 0,
    }, extra);
    const next = await PocketPal.syncReminders(json);
    useWellbeing.getState().setNext(Object.fromEntries(next.map(n => [n.id, n.at])));
  } catch (e) {
    console.warn('syncNative failed', e);
  }
}

/** Imports events native code recorded while the app was closed. Returns how many rows were added. */
export async function importNativeEvents(db?: SqlDb): Promise<number> {
  if (!PocketPal.isAvailable) return 0;
  try {
    const events = await PocketPal.drainEvents();
    if (events.length === 0) return 0;
    const r = await recordNativeEvents(db ?? (await getDb()), events);
    useWellbeing.getState().bump();
    return r.water + r.history;
  } catch (e) {
    console.warn('importNativeEvents failed', e);
    return 0;
  }
}

/** Runs once at launch, and again whenever the app returns to the foreground. */
export async function refreshWellbeing(): Promise<void> {
  const db = await getDb();
  await seedDefaults(db);
  await importNativeEvents(db);
  await finishFocusIfDue(db);
  await syncNative(db);
  useWellbeing.getState().bump();
}

/** A focus session whose end time has passed (e.g. while the app was closed) is recorded as completed. */
export async function finishFocusIfDue(db: SqlDb): Promise<void> {
  const p = usePrefs.getState();
  if (p.focusEndsAt > 0 && p.focusEndsAt <= Date.now()) {
    const {finishFocus} = await import('../db/repo');
    if (p.focusSessionId) await finishFocus(db, p.focusSessionId, 'completed', p.focusEndsAt);
    usePrefs.getState().set({focusEndsAt: 0, focusSessionId: 0, focusPlannedMin: 0});
    try { await PocketPal.setFocusMode(false); } catch {}
  }
}

export {saveDailyUsage};

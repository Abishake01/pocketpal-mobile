import {MESSAGES, EventKey, PersonalityId} from '../personality/messages';

export type ScheduleType = 'one_time' | 'every_minutes' | 'every_hours' | 'daily' | 'weekly' | 'weekdays' | 'after_usage';
export type Category = 'screen_time' | 'water' | 'eyes' | 'stretch' | 'posture' | 'walk' | 'sleep' | 'morning' | 'study' | 'medication' | 'meeting' | 'call' | 'reading' | 'exercise' | 'task' | 'custom' | 'focus';
export type Priority = 0 | 1 | 2 | 3; // 0 low .. 3 high (bypasses cooldown and focus mode)

export interface Reminder {
  id: string;
  title: string;
  description: string;
  category: Category;
  message: string; // custom speech-bubble text; empty = use the personality's lines
  scheduleType: ScheduleType;
  intervalMinutes: number | null; // every_minutes / every_hours: the interval; after_usage: minutes of continuous use
  time: string | null; // "HH:MM" for daily / weekly / weekdays
  startDate: number | null; // epoch ms for one_time (includes the time of day)
  repeatDays: number[]; // 0 = Sunday .. 6 = Saturday
  activeStart: string | null; // "HH:MM" (optional active window, e.g. waking hours)
  activeEnd: string | null;
  animation: string;
  snooze: number; // minutes
  priority: Priority;
  enabled: boolean;
  sound: boolean;
  vibrate: boolean;
  builtin: boolean;
}

export const CATEGORIES: {value: Category; label: string}[] = [
  {value: 'custom', label: 'General'}, {value: 'study', label: 'Study'}, {value: 'medication', label: 'Medication'}, {value: 'meeting', label: 'Meeting'},
  {value: 'call', label: 'Call'}, {value: 'reading', label: 'Reading'}, {value: 'exercise', label: 'Exercise'}, {value: 'task', label: 'Task'},
  {value: 'water', label: 'Water'}, {value: 'stretch', label: 'Stretch'}, {value: 'sleep', label: 'Sleep'},
];

export const SCHEDULES: {value: ScheduleType; label: string; hint: string}[] = [
  {value: 'one_time', label: 'Once', hint: 'A single date and time'},
  {value: 'every_minutes', label: 'Every X min', hint: 'Repeats every few minutes'},
  {value: 'every_hours', label: 'Every X hours', hint: 'Repeats every few hours'},
  {value: 'daily', label: 'Daily', hint: 'Every day at a time'},
  {value: 'weekly', label: 'Weekly', hint: 'Once a week on the chosen day'},
  {value: 'weekdays', label: 'Selected days', hint: 'On the days you pick'},
  {value: 'after_usage', label: 'After screen use', hint: 'After X minutes of continuous phone use'},
];

export const ANIMATIONS = [
  {value: 'reminder', label: 'Swing in'}, {value: 'wave', label: 'Wave'}, {value: 'dance', label: 'Celebrate'}, {value: 'think', label: 'Think'},
];

const EVENT_FOR: Partial<Record<Category, EventKey>> = {water: 'hydration', screen_time: 'screenTime', eyes: 'screenTime', sleep: 'bedtime', morning: 'morning', focus: 'focusEnd'};
const OWN: Partial<Record<Category, string[]>> = {
  eyes: ['Look at something 20 feet away for 20 seconds.', 'Eye break! Blink slowly a few times and look far away.', 'Give your eyes a rest for a moment.'],
  stretch: ['Stretch time! Reach up high and roll your shoulders.', 'Stand up and stretch your body.', 'A quick stretch will feel great.'],
  posture: ['Posture check! Sit tall and relax your shoulders.', 'Straighten your back and unclench your jaw.', 'Feet flat, shoulders back.'],
  walk: ['Time for a short walk!', 'Walking break: stand up and move around.', 'A few minutes of walking does wonders.'],
};

/** Speech-bubble lines for a reminder: the user's own message, else the personality's lines for its category. */
export function messagesFor(r: Pick<Reminder, 'category' | 'message' | 'title'>, p: PersonalityId): string[] {
  if (r.message.trim()) return [r.message.trim()];
  const own = OWN[r.category]; if (own) return own;
  const ev = EVENT_FOR[r.category];
  return ev ? MESSAGES[p][ev] : [r.title];
}

const base: Omit<Reminder, 'id' | 'title' | 'category' | 'scheduleType'> = {
  description: '', message: '', intervalMinutes: null, time: null, startDate: null, repeatDays: [], activeStart: null, activeEnd: null,
  animation: 'reminder', snooze: 10, priority: 1, enabled: false, sound: true, vibrate: true, builtin: true,
};

/** The built-in templates from the product spec. Only screen-time breaks and water are on by default. */
export const DEFAULT_REMINDERS: Reminder[] = [
  {...base, id: 'builtin-screen-time', title: 'Screen time break', category: 'screen_time', scheduleType: 'after_usage', intervalMinutes: 30, priority: 2, snooze: 5, enabled: true, description: 'After 30 minutes of continuous phone use'},
  {...base, id: 'builtin-water', title: 'Drink water', category: 'water', scheduleType: 'every_hours', intervalMinutes: 60, activeStart: '08:00', activeEnd: '22:00', enabled: true, description: 'Every hour during waking hours'},
  {...base, id: 'builtin-eyes', title: 'Eye relaxation', category: 'eyes', scheduleType: 'after_usage', intervalMinutes: 20, description: 'Every 20 minutes of active use'},
  {...base, id: 'builtin-stretch', title: 'Stretch your body', category: 'stretch', scheduleType: 'every_hours', intervalMinutes: 60, activeStart: '08:00', activeEnd: '22:00', description: 'Every hour'},
  {...base, id: 'builtin-posture', title: 'Posture correction', category: 'posture', scheduleType: 'every_minutes', intervalMinutes: 45, activeStart: '08:00', activeEnd: '22:00', description: 'Every 45 minutes'},
  {...base, id: 'builtin-walk', title: 'Walking break', category: 'walk', scheduleType: 'every_hours', intervalMinutes: 120, activeStart: '08:00', activeEnd: '22:00', description: 'Every 2 hours'},
  {...base, id: 'builtin-sleep', title: 'Sleep reminder', category: 'sleep', scheduleType: 'daily', time: '22:30', priority: 2, description: 'At 10:30 PM'},
  {...base, id: 'builtin-morning', title: 'Morning greeting', category: 'morning', scheduleType: 'daily', time: '07:00', description: 'At 7:00 AM'},
];

export function newReminder(partial: Partial<Reminder> = {}): Reminder {
  return {
    ...base, id: `r-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`, title: '', category: 'custom', scheduleType: 'daily', time: '09:00',
    enabled: true, builtin: false, ...partial,
  };
}

/** Validation for the editor. Returns a list of human-readable problems (empty = valid). */
export function validateReminder(r: Reminder): string[] {
  const e: string[] = [];
  if (!r.title.trim()) e.push('Give the reminder a title.');
  if ((r.scheduleType === 'every_minutes' || r.scheduleType === 'every_hours' || r.scheduleType === 'after_usage') && !(r.intervalMinutes && r.intervalMinutes > 0)) e.push('Choose an interval.');
  if (['daily', 'weekly', 'weekdays'].includes(r.scheduleType) && !r.time) e.push('Choose a time.');
  if ((r.scheduleType === 'weekly' || r.scheduleType === 'weekdays') && r.repeatDays.length === 0) e.push('Pick at least one day.');
  if (r.scheduleType === 'one_time' && !(r.startDate && r.startDate > Date.now())) e.push('Pick a date and time in the future.');
  if (r.activeStart && r.activeEnd && r.activeStart === r.activeEnd) e.push('Active hours start and end at the same time.');
  return e;
}

export function scheduleSummary(r: Reminder): string {
  const t = r.time ?? '';
  switch (r.scheduleType) {
    case 'one_time': return r.startDate ? new Date(r.startDate).toLocaleString() : 'Once';
    case 'every_minutes': return `Every ${r.intervalMinutes} min`;
    case 'every_hours': { const h = (r.intervalMinutes ?? 60) / 60; return `Every ${h === 1 ? 'hour' : `${h} hours`}`; }
    case 'daily': return `Daily at ${t}`;
    case 'weekly': return `Weekly (${(r.repeatDays[0] ?? 0) === 0 ? 'Sun' : ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][r.repeatDays[0]]}) at ${t}`;
    case 'weekdays': return `${r.repeatDays.map(d => ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][d]).join(', ')} at ${t}`;
    case 'after_usage': return `After ${r.intervalMinutes} min of phone use`;
  }
}

export interface SnapshotSettings {
  quiet: {enabled: boolean; start: string; end: string};
  glassMl: number;
  usage: {enabled: boolean; breakResetMin: number; excluded: string[]};
  personality: PersonalityId;
  /** Epoch ms until which a focus session is running (0 = none). */
  focusUntil?: number;
}

/** The JSON pushed to native code, so alarms and notifications work with the JS runtime stopped. */
export function buildSnapshot(reminders: Reminder[], s: SnapshotSettings, extra: Reminder[] = []): string {
  const all = [...reminders, ...extra].map(r => ({
    id: r.id, title: r.title, category: r.category, type: r.scheduleType, intervalMinutes: r.intervalMinutes ?? 60, time: r.time ?? '', dateMs: r.startDate ?? 0,
    days: r.repeatDays, activeStart: r.activeStart ?? '', activeEnd: r.activeEnd ?? '', snooze: r.snooze, priority: r.priority, enabled: r.enabled,
    messages: messagesFor(r, s.personality), animation: r.animation, sound: r.sound, vibrate: r.vibrate,
  }));
  return JSON.stringify({
    settings: {quiet: s.quiet, cooldownMin: 3, glassMl: s.glassMl, usage: s.usage, personality: s.personality, focusUntil: s.focusUntil ?? 0},
    reminders: all,
  });
}

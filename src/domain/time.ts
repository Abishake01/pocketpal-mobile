/** Small, pure date/time helpers (all local time). */
export const pad = (n: number) => String(n).padStart(2, '0');

/** "2026-03-10" for a local date. */
export function dateKey(d: Date | number): string {
  const x = new Date(d);
  return `${x.getFullYear()}-${pad(x.getMonth() + 1)}-${pad(x.getDate())}`;
}

export function startOfDay(d: Date | number = Date.now()): number {
  const x = new Date(d); x.setHours(0, 0, 0, 0); return x.getTime();
}

export const hm = (s: string): number => { const [h, m] = s.split(':').map(Number); return (h || 0) * 60 + (m || 0); };
export const fromMinutes = (m: number): string => `${pad(Math.floor(((m % 1440) + 1440) % 1440 / 60))}:${pad(((m % 60) + 60) % 60)}`;

/** "1h 05m", "25m", "0m" from milliseconds. */
export function fmtDuration(ms: number): string {
  const total = Math.max(0, Math.round(ms / 60000));
  const h = Math.floor(total / 60), m = total % 60;
  return h > 0 ? `${h}h ${pad(m)}m` : `${m}m`;
}

/** "4:30 PM" from "16:30". */
export function fmtClock(time: string): string {
  const [h, m] = time.split(':').map(Number);
  return `${((h + 11) % 12) + 1}:${pad(m)} ${h >= 12 ? 'PM' : 'AM'}`;
}

/** "Today 4:30 PM", "Tomorrow 7:00 AM", "Wed 7:00 AM" for an epoch time, relative to [now]. */
export function fmtWhen(at: number, now: number = Date.now()): string {
  const d = new Date(at);
  const diff = Math.round((startOfDay(d) - startOfDay(now)) / 86400000);
  const day = diff === 0 ? 'Today' : diff === 1 ? 'Tomorrow' : diff < 7 && diff > 0 ? ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][d.getDay()] : `${d.getDate()}/${d.getMonth() + 1}`;
  return `${day} ${fmtClock(`${pad(d.getHours())}:${pad(d.getMinutes())}`)}`;
}

export const DAY_LABELS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

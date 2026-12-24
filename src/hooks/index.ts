import {useCallback, useEffect, useRef, useState} from 'react';
import {AppState} from 'react-native';
import {useFocusEffect} from '@react-navigation/native';
import {NativeStatus, PocketPal, subscribeNative} from '../native/PocketPalNative';
import {useWellbeing} from '../services/wellbeing';

/**
 * Runs [load] when the screen gains focus, when the app returns to the foreground, and when wellbeing data changes (edits, imported
 * native events). Returns loading / error state and a manual reload.
 */
export function useLoader<T>(load: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const version = useWellbeing(s => s.version);
  const alive = useRef(true);
  const loadRef = useRef(load); loadRef.current = load;

  const reload = useCallback(async () => {
    try { const d = await loadRef.current(); if (alive.current) { setData(d); setError(null); } }
    catch (e: any) { if (alive.current) setError(String(e?.message ?? e)); }
    finally { if (alive.current) setLoading(false); }
  }, []);

  useEffect(() => { alive.current = true; return () => { alive.current = false; }; }, []);
  useFocusEffect(useCallback(() => { reload(); }, [reload, version, ...deps])); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => {
    const sub = AppState.addEventListener('change', s => s === 'active' && reload());
    return () => sub.remove();
  }, [reload]);
  return {data, error, loading, reload};
}

/** Live permission + overlay state; re-checked on return from system settings and whenever the companion starts or stops. */
export function usePermissions() {
  const [status, setStatus] = useState<NativeStatus | null>(null);
  const refresh = useCallback(async () => {
    if (!PocketPal.isAvailable) return;
    try { setStatus(await PocketPal.getStatus()); } catch { /* ignore */ }
  }, []);
  useFocusEffect(useCallback(() => { refresh(); }, [refresh]));
  useEffect(() => {
    const sub = AppState.addEventListener('change', s => s === 'active' && refresh());
    const offs = [subscribeNative('overlayStarted', refresh), subscribeNative('overlayStopped', refresh)];
    return () => { sub.remove(); offs.forEach(off => off()); };
  }, [refresh]);
  return {status, refresh};
}

/** Re-renders every [ms] while mounted (for countdowns and live "continuous use"). */
export function useTick(ms: number, enabled = true) {
  const [, set] = useState(0);
  useEffect(() => { if (!enabled) return; const t = setInterval(() => set(n => n + 1), ms); return () => clearInterval(t); }, [ms, enabled]);
}

import {create} from 'zustand';
import {createMMKV} from 'react-native-mmkv';

const mmkv = createMMKV({id: 'pocketpal-prefs'});

export type DisplayMode = 'bubble' | 'hanging' | 'walking';
export type ThemePref = 'system' | 'light' | 'dark';

export interface Prefs {
  onboarded: boolean;
  theme: ThemePref;
  activeCharacterId: string;
  companionName: string;
  characterSize: number; // dp, 48..256
  characterOpacity: number; // 0.2..1
  displayMode: DisplayMode;
  snapToEdge: boolean;
  overlayEnabled: boolean;
  reducedMotion: boolean;
  batterySaver: boolean;
}

export const DEFAULT_PREFS: Prefs = {
  onboarded: false,
  theme: 'system',
  activeCharacterId: 'cat',
  companionName: 'Pal',
  characterSize: 96,
  characterOpacity: 1,
  displayMode: 'bubble',
  snapToEdge: true,
  overlayEnabled: false,
  reducedMotion: false,
  batterySaver: false,
};

const KEY = 'prefs.v1';

function load(): Prefs {
  try {
    const raw = mmkv.getString(KEY);
    return raw ? {...DEFAULT_PREFS, ...JSON.parse(raw)} : DEFAULT_PREFS;
  } catch {
    return DEFAULT_PREFS;
  }
}

export const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

interface PrefsState extends Prefs {
  set: (patch: Partial<Prefs>) => void;
  reset: () => void;
}

export const usePrefs = create<PrefsState>((set, get) => ({
  ...load(),
  set: patch => {
    const next: Partial<Prefs> = {...patch};
    if (next.characterSize !== undefined) next.characterSize = clamp(next.characterSize, 48, 256);
    if (next.characterOpacity !== undefined) next.characterOpacity = clamp(next.characterOpacity, 0.2, 1);
    set(next);
    const {set: _s, reset: _r, ...data} = get();
    mmkv.set(KEY, JSON.stringify(data));
  },
  reset: () => {
    mmkv.remove(KEY);
    set({...DEFAULT_PREFS});
  },
}));

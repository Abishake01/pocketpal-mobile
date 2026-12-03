import {create} from 'zustand';
import {createMMKV} from 'react-native-mmkv';

const mmkv = createMMKV({id: 'pocketpal-prefs'});

/** 'bubble' | 'hanging' | 'walking' are the original modes; the rest are movement-engine modes (e.g. Spider-Man). */
export type DisplayMode = 'bubble' | 'hanging' | 'walking' | 'floating' | 'wall_crawler' | 'web_swing' | 'free_roaming' | 'sleep' | 'patrol';
export type MoveFrequency = 'calm' | 'normal' | 'active' | 'manual';

export interface MovementPrefs {
  frequency: MoveFrequency;
  movementSpeed: number; // 0.3..2.5
  swingSpeed: number; // 0.4..2.5
  webLength: number; // 0.2..1 of screen height
  hangingDepth: number; // 0.1..0.6 of screen height
  webColor: number; // ARGB
  randomAnimations: boolean;
  soundEffects: boolean;
  gestureMovement: boolean;
  reminderAnimations: boolean;
}

export const DEFAULT_MOVEMENT: MovementPrefs = {
  frequency: 'normal',
  movementSpeed: 1,
  swingSpeed: 1,
  webLength: 0.55,
  hangingDepth: 0.25,
  webColor: 0xfff2f4f8 | 0,
  randomAnimations: true,
  soundEffects: true,
  gestureMovement: true,
  reminderAnimations: true,
};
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
  movement: MovementPrefs;
  userName: string;
  personality: 'friendly' | 'superhero';
  quietHours: {enabled: boolean; start: string; end: string};
  waterGoalMl: number; // user-chosen, not a medical recommendation
  glassMl: number;
  usage: {enabled: boolean; thresholdMin: number; breakResetMin: number; excluded: string[]};
  /** Epoch ms when the running focus session ends (0 = none) and its database row. */
  focusEndsAt: number;
  focusSessionId: number;
  focusPlannedMin: number;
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
  movement: DEFAULT_MOVEMENT,
  userName: '',
  personality: 'friendly',
  quietHours: {enabled: true, start: '22:30', end: '07:00'},
  waterGoalMl: 2000,
  glassMl: 250,
  usage: {enabled: true, thresholdMin: 30, breakResetMin: 5, excluded: []},
  focusEndsAt: 0,
  focusSessionId: 0,
  focusPlannedMin: 0,
};

const KEY = 'prefs.v1';

function load(): Prefs {
  try {
    const raw = mmkv.getString(KEY);
    if (!raw) return DEFAULT_PREFS;
    const saved = JSON.parse(raw);
    return {
      ...DEFAULT_PREFS, ...saved, movement: {...DEFAULT_MOVEMENT, ...(saved.movement ?? {})},
      quietHours: {...DEFAULT_PREFS.quietHours, ...(saved.quietHours ?? {})}, usage: {...DEFAULT_PREFS.usage, ...(saved.usage ?? {})},
    };
  } catch {
    return DEFAULT_PREFS;
  }
}

export const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

interface PrefsState extends Prefs {
  set: (patch: Partial<Omit<Prefs, 'movement' | 'quietHours' | 'usage'>> & {movement?: Partial<MovementPrefs>; quietHours?: Partial<Prefs['quietHours']>; usage?: Partial<Prefs['usage']>}) => void;
  reset: () => void;
}

export const usePrefs = create<PrefsState>((set, get) => ({
  ...load(),
  set: patch => {
    const next: any = {...patch};
    if (next.characterSize !== undefined) next.characterSize = clamp(next.characterSize, 48, 256);
    if (next.characterOpacity !== undefined) next.characterOpacity = clamp(next.characterOpacity, 0.2, 1);
    if (next.movement) {
      const m = {...get().movement, ...next.movement};
      m.movementSpeed = clamp(m.movementSpeed, 0.3, 2.5);
      m.swingSpeed = clamp(m.swingSpeed, 0.4, 2.5);
      m.webLength = clamp(m.webLength, 0.2, 1);
      m.hangingDepth = clamp(m.hangingDepth, 0.1, 0.6);
      next.movement = m;
    }
    if (next.quietHours) next.quietHours = {...get().quietHours, ...next.quietHours};
    if (next.usage) {
      const u = {...get().usage, ...next.usage};
      u.thresholdMin = clamp(Math.round(u.thresholdMin), 5, 240); u.breakResetMin = clamp(Math.round(u.breakResetMin), 1, 60);
      next.usage = u;
    }
    if (next.waterGoalMl !== undefined) next.waterGoalMl = clamp(Math.round(next.waterGoalMl), 500, 6000);
    if (next.glassMl !== undefined) next.glassMl = clamp(Math.round(next.glassMl), 50, 1500);
    set(next);
    const {set: _s, reset: _r, ...data} = get();
    mmkv.set(KEY, JSON.stringify(data));
  },
  reset: () => {
    mmkv.remove(KEY);
    set({...DEFAULT_PREFS});
  },
}));

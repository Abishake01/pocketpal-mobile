import {NativeEventEmitter, NativeModules, Platform} from 'react-native';
import type {DisplayMode, MovementPrefs} from '../store/preferences';

export interface NativeStatus {
  overlayRunning: boolean;
  overlayPermission: boolean;
  usageAccess: boolean;
  notificationsPermission: boolean;
  sdkInt: number;
}

export interface OverlayConfig {
  characterId: string;
  sizeDp: number;
  opacity: number;
  displayMode: DisplayMode;
  snapToEdge: boolean;
  reducedMotion: boolean;
  batterySaver?: boolean;
  // Movement-engine settings (ignored by characters without movement abilities).
  frequency?: MovementPrefs['frequency'];
  movementSpeed?: number;
  swingSpeed?: number;
  webLength?: number;
  hangingDepth?: number;
  webColor?: number;
  randomAnimations?: boolean;
  soundEffects?: boolean;
  gestureMovement?: boolean;
  reminderAnimations?: boolean;
}

export interface UsageReport {
  hasAccess: boolean;
  continuousMs: number;
  days: {date: string; screenMs: number; longestRunMs: number; runs: number; breaks: number}[];
  apps: {pkg: string; label: string; ms: number}[];
}

export type ReminderAnimation = 'SCREEN_TIME' | 'WATER' | 'CUSTOM' | 'FOCUS_START' | 'FOCUS_END' | 'SLEEP' | 'COMPLETED';

export interface CharacterReport {
  id: string;
  displayName?: string;
  assetStatus?: string;
  valid: boolean;
  animationCount: number;
  proceduralCount: number;
  fileAssetCount: number;
  errors: string[];
  missing: string[];
}

interface Spec {
  hasOverlayPermission(): Promise<boolean>;
  requestOverlayPermission(): Promise<void>;
  hasUsageAccess(): Promise<boolean>;
  openUsageAccessSettings(): Promise<void>;
  openAppSettings(): Promise<void>;
  syncReminders(json: string): Promise<string>;
  getNextTriggers(): Promise<string>;
  drainEvents(): Promise<string>;
  getUsageReport(days: number): Promise<string>;
  fireReminderNow(id: string): Promise<boolean>;
  startOverlay(config: OverlayConfig): Promise<void>;
  stopOverlay(): Promise<void>;
  updateOverlay(config: Partial<OverlayConfig>): Promise<void>;
  getStatus(): Promise<NativeStatus>;
  triggerReminderAnimation(kind: ReminderAnimation): Promise<boolean>;
  setReminderBubbleVisible(visible: boolean): Promise<void>;
  setFocusMode(on: boolean): Promise<void>;
  playOverlayAnimation(name: string): Promise<boolean>;
  getCharacterReport(characterId: string): Promise<CharacterReport>;
  addListener(event: string): void;
  removeListeners(count: number): void;
}

const mod: Spec | undefined = NativeModules.PocketPal;

function native(): Spec {
  if (Platform.OS !== 'android' || !mod) {
    throw new Error('PocketPal native module is only available on Android builds.');
  }
  return mod;
}

export const PocketPal = {
  isAvailable: Platform.OS === 'android' && !!mod,
  hasOverlayPermission: () => native().hasOverlayPermission(),
  requestOverlayPermission: () => native().requestOverlayPermission(),
  hasUsageAccess: () => native().hasUsageAccess(),
  openUsageAccessSettings: () => native().openUsageAccessSettings(),
  /** Opens this app's App info page (needed on Android 13+ to "Allow restricted settings" for apps installed from an APK). */
  openAppSettings: () => native().openAppSettings(),
  /** Pushes reminders + settings to native code (alarms, notifications and usage checks run without the JS runtime). Resolves with next fire times. */
  syncReminders: async (json: string) => JSON.parse(await native().syncReminders(json)) as {id: string; at: number}[],
  getNextTriggers: async () => JSON.parse(await native().getNextTriggers()) as {id: string; at: number}[],
  /** Events recorded natively while JS was stopped (reminder done/snoozed/skipped, water, ...). Clears the native queue. */
  drainEvents: async () => JSON.parse(await native().drainEvents()) as {type: string; id: string; ml: number; at: number}[],
  getUsageReport: async (days: number) => JSON.parse(await native().getUsageReport(days)) as UsageReport,
  fireReminderNow: (id: string) => native().fireReminderNow(id),
  startOverlay: (c: OverlayConfig) => native().startOverlay(c),
  stopOverlay: () => native().stopOverlay(),
  updateOverlay: (c: Partial<OverlayConfig>) => native().updateOverlay(c),
  getStatus: () => native().getStatus(),
  triggerReminderAnimation: (k: ReminderAnimation) => native().triggerReminderAnimation(k),
  setReminderBubbleVisible: (v: boolean) => native().setReminderBubbleVisible(v),
  setFocusMode: (on: boolean) => native().setFocusMode(on),
  playOverlayAnimation: (n: string) => native().playOverlayAnimation(n),
  getCharacterReport: (id: string) => native().getCharacterReport(id),
};

export type NativeEventName =
  | 'overlayStarted'
  | 'overlayStopped'
  | 'characterTapped'
  | 'characterPositionChanged'
  | 'permissionStatusChanged'
  | 'reminderPoseReached'
  | 'behaviorStarted'
  | 'characterSaid'
  | 'reminderTriggered';

export function subscribeNative(event: NativeEventName, cb: (payload: any) => void) {
  if (!mod) return () => {};
  const emitter = new NativeEventEmitter(mod as any);
  const sub = emitter.addListener(event, cb);
  return () => sub.remove();
}

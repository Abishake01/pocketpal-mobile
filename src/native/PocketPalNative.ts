import {NativeEventEmitter, NativeModules, Platform} from 'react-native';
import type {DisplayMode} from '../store/preferences';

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
}

interface Spec {
  hasOverlayPermission(): Promise<boolean>;
  requestOverlayPermission(): Promise<void>;
  hasUsageAccess(): Promise<boolean>;
  openUsageAccessSettings(): Promise<void>;
  startOverlay(config: OverlayConfig): Promise<void>;
  stopOverlay(): Promise<void>;
  updateOverlay(config: Partial<OverlayConfig>): Promise<void>;
  getStatus(): Promise<NativeStatus>;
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
  startOverlay: (c: OverlayConfig) => native().startOverlay(c),
  stopOverlay: () => native().stopOverlay(),
  updateOverlay: (c: Partial<OverlayConfig>) => native().updateOverlay(c),
  getStatus: () => native().getStatus(),
};

export type NativeEventName =
  | 'overlayStarted'
  | 'overlayStopped'
  | 'characterTapped'
  | 'characterPositionChanged'
  | 'permissionStatusChanged';

export function subscribeNative(event: NativeEventName, cb: (payload: any) => void) {
  if (!mod) return () => {};
  const emitter = new NativeEventEmitter(mod as any);
  const sub = emitter.addListener(event, cb);
  return () => sub.remove();
}

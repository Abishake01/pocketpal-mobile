import {Alert} from 'react-native';
import {PocketPal} from '../native/PocketPalNative';
import {buildOverlayConfig} from '../native/overlayConfig';
import {requestNotificationsOnce} from '../native/permissions';
import {usePrefs} from '../store/preferences';

/** Starts or stops the floating companion. Returns false if it could not be started (permission missing / error). */
export async function setOverlay(on: boolean): Promise<boolean> {
  if (!PocketPal.isAvailable) return false;
  try {
    if (!on) { await PocketPal.stopOverlay(); usePrefs.getState().set({overlayEnabled: false}); return true; }
    if (!(await PocketPal.hasOverlayPermission())) {
      Alert.alert(
        'Allow display over other apps',
        'PocketPal needs this permission to show your companion on top of other apps. It is only used to draw the companion; PocketPal never reads your screen.\n\n' +
          'If Android says "Access denied" or "restricted setting" (common when the app was installed from an APK file): tap "Remove setting restrictions", or open App settings > ⋮ menu > "Allow restricted settings", then try again.',
        [
          {text: 'Not now', style: 'cancel'},
          {text: 'App settings', onPress: () => PocketPal.openAppSettings()},
          {text: 'Open permission', onPress: () => PocketPal.requestOverlayPermission()},
        ],
      );
      return false;
    }
    await requestNotificationsOnce((await PocketPal.getStatus()).sdkInt); // optional; asked once, never repeatedly
    await PocketPal.startOverlay(buildOverlayConfig(usePrefs.getState()));
    usePrefs.getState().set({overlayEnabled: true});
    return true;
  } catch (e: any) {
    Alert.alert('Companion error', String(e?.message ?? e));
    return false;
  }
}

/** Pushes the current preferences to the running companion (no-op if it is not running). */
export async function applyOverlayConfig(): Promise<void> {
  if (!PocketPal.isAvailable || !usePrefs.getState().overlayEnabled) return;
  try { await PocketPal.updateOverlay(buildOverlayConfig(usePrefs.getState())); } catch { /* service may have been stopped */ }
}

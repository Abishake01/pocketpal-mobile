import {PermissionsAndroid, Platform} from 'react-native';
import {createMMKV} from 'react-native-mmkv';

const store = createMMKV({id: 'pocketpal-permissions'});
const ASKED_KEY = 'notifications.asked';

/**
 * Asks for POST_NOTIFICATIONS at most once. A denial is remembered and never re-prompted; the UI
 * should instead explain how to enable it in system settings. Optional: the overlay works without it.
 */
export async function requestNotificationsOnce(sdkInt: number): Promise<'granted' | 'denied' | 'skipped'> {
  if (Platform.OS !== 'android' || sdkInt < 33) return 'granted'; // no runtime prompt before Android 13
  const perm = PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS;
  if (await PermissionsAndroid.check(perm)) return 'granted';
  if (store.getBoolean(ASKED_KEY)) return 'skipped';
  store.set(ASKED_KEY, true);
  const res = await PermissionsAndroid.request(perm);
  return res === PermissionsAndroid.RESULTS.GRANTED ? 'granted' : 'denied';
}

/**
 * Asks for notifications from a button press. Android only shows the system prompt a couple of times; once the user has said "don't ask
 * again" we send them to App settings instead of silently doing nothing.
 */
export async function requestNotifications(sdkInt: number): Promise<'granted' | 'denied' | 'settings'> {
  if (Platform.OS !== 'android' || sdkInt < 33) return 'granted';
  const perm = PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS;
  if (await PermissionsAndroid.check(perm)) return 'granted';
  const res = await PermissionsAndroid.request(perm);
  if (res === PermissionsAndroid.RESULTS.GRANTED) return 'granted';
  if (res === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN) return 'settings';
  return 'denied';
}

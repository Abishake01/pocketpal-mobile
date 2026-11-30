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

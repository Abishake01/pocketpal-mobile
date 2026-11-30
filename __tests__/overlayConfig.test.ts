jest.mock('react-native-mmkv', () => {
  const store = new Map<string, any>();
  return {createMMKV: () => ({getString: (k: string) => store.get(k), set: (k: string, v: any) => store.set(k, v), remove: (k: string) => store.delete(k), getBoolean: (k: string) => store.get(k)})};
});
import {buildOverlayConfig} from '../src/native/overlayConfig';
import {DEFAULT_PREFS, usePrefs} from '../src/store/preferences';

describe('overlay config + movement prefs', () => {
  it('maps stored prefs (including movement settings) to the native config', () => {
    const c = buildOverlayConfig({...DEFAULT_PREFS, activeCharacterId: 'spiderman', displayMode: 'free_roaming'});
    expect(c).toMatchObject({characterId: 'spiderman', displayMode: 'free_roaming', frequency: 'normal', gestureMovement: true, webLength: 0.55});
  });
  it('clamps movement values on write and keeps unrelated ones', () => {
    usePrefs.getState().set({movement: {movementSpeed: 99, webLength: 0, hangingDepth: 5}});
    const m = usePrefs.getState().movement;
    expect(m.movementSpeed).toBe(2.5); expect(m.webLength).toBe(0.2); expect(m.hangingDepth).toBe(0.6);
    expect(m.frequency).toBe('normal');
    usePrefs.getState().reset();
  });
});

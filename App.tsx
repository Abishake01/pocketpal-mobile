import React, {useEffect, useState} from 'react';
import {ActivityIndicator, AppState, Image, Text, View} from 'react-native';
import {SafeAreaProvider} from 'react-native-safe-area-context';
import {ThemeProvider} from './src/theme/ThemeProvider';
import Navigation from './src/navigation';
import {getDb} from './src/db/nitroAdapter';
import {migrate} from './src/db/migrate';
import {refreshWellbeing} from './src/services/wellbeing';
import {PORTRAITS} from './src/characters/portraits';
import {subscribeNative} from './src/native/PocketPalNative';
import {useWellbeing} from './src/services/wellbeing';
import {usePrefs} from './src/store/preferences';
import OnboardingScreen from './src/screens/OnboardingScreen';

export default function App() {
  const [state, setState] = useState<'loading' | 'ready' | {error: string}>('loading');
  const onboarded = usePrefs(s => s.onboarded);

  useEffect(() => {
    (async () => {
      try {
        await migrate(await getDb());
        await refreshWellbeing();
        setState('ready');
      } catch (e: any) {
        setState({error: String(e?.message ?? e)});
      }
    })();
  }, []);

  // Each time the app returns to the foreground: import what happened in the background (done / snoozed / water) and re-arm reminders.
  useEffect(() => {
    if (state !== 'ready') return;
    const sub = AppState.addEventListener('change', s => { if (s === 'active') refreshWellbeing().catch(() => {}); });
    const off = subscribeNative('reminderTriggered', () => useWellbeing.getState().bump());
    return () => { sub.remove(); off(); };
  }, [state]);

  if (state === 'loading') {
    return (
      <View style={{flex: 1, alignItems: 'center', justifyContent: 'center', backgroundColor: '#DDF0FF', gap: 16}}>
        <Image source={PORTRAITS[usePrefs.getState().activeCharacterId] ?? PORTRAITS.cat} style={{width: 120, height: 120}} resizeMode="contain" />
        <ActivityIndicator color="#4BA3E3" />
      </View>
    );
  }
  if (typeof state === 'object') {
    return (
      <View style={{flex: 1, padding: 24, justifyContent: 'center', gap: 8}}>
        <Text style={{fontSize: 20, fontWeight: '700'}}>PocketPal could not start</Text>
        <Text>{state.error}</Text>
        <Text style={{opacity: 0.6}}>Your data is safe on this phone. Try closing and reopening the app.</Text>
      </View>
    );
  }
  return (
    <SafeAreaProvider>
      <ThemeProvider>
        {onboarded ? <Navigation /> : <OnboardingScreen onDone={() => useWellbeing.getState().bump()} />}
      </ThemeProvider>
    </SafeAreaProvider>
  );
}

import React, {useEffect, useState} from 'react';
import {ActivityIndicator, Text, View} from 'react-native';
import {SafeAreaProvider} from 'react-native-safe-area-context';
import {ThemeProvider} from './src/theme/ThemeProvider';
import Navigation from './src/navigation';
import {getDb} from './src/db/nitroAdapter';
import {migrate} from './src/db/migrate';

export default function App() {
  const [state, setState] = useState<'loading' | 'ready' | {error: string}>('loading');

  useEffect(() => {
    (async () => {
      try {
        await migrate(await getDb());
        setState('ready');
      } catch (e: any) {
        setState({error: String(e?.message ?? e)});
      }
    })();
  }, []);

  if (state === 'loading') {
    return (
      <View style={{flex: 1, alignItems: 'center', justifyContent: 'center'}}>
        <ActivityIndicator />
      </View>
    );
  }
  if (typeof state === 'object') {
    return (
      <View style={{flex: 1, padding: 24, justifyContent: 'center'}}>
        <Text style={{fontSize: 18, fontWeight: '700'}}>Database error</Text>
        <Text>{state.error}</Text>
      </View>
    );
  }
  return (
    <SafeAreaProvider>
      <ThemeProvider>
        <Navigation />
      </ThemeProvider>
    </SafeAreaProvider>
  );
}

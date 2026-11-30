import React, {useCallback, useEffect, useState} from 'react';
import {AppState, Alert, ScrollView, StyleSheet, Switch, Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card, Title} from '../components/ui';
import {usePrefs} from '../store/preferences';
import {NativeStatus, PocketPal, subscribeNative} from '../native/PocketPalNative';
import {spacing, type} from '../theme/tokens';
import {requestNotificationsOnce} from '../native/permissions';

export default function HomeScreen() {
  const {colors} = useTheme();
  const prefs = usePrefs();
  const [status, setStatus] = useState<NativeStatus | null>(null);
  const [busy, setBusy] = useState(false);

  const refresh = useCallback(async () => {
    if (!PocketPal.isAvailable) return;
    try {
      const s = await PocketPal.getStatus();
      setStatus(s);
      // Native is the source of truth for whether the overlay is actually running.
      if (s.overlayRunning !== usePrefs.getState().overlayEnabled) {
        usePrefs.getState().set({overlayEnabled: s.overlayRunning});
      }
    } catch (e) {
      console.warn('status failed', e);
    }
  }, []);

  useEffect(() => {
    refresh();
    // Returning from the system Settings screen is the only way to learn a permission changed.
    const appSub = AppState.addEventListener('change', st => st === 'active' && refresh());
    const offs = [
      subscribeNative('overlayStarted', refresh),
      subscribeNative('overlayStopped', refresh),
    ];
    return () => {
      appSub.remove();
      offs.forEach(o => o());
    };
  }, [refresh]);

  const toggle = async (on: boolean) => {
    if (!PocketPal.isAvailable) return;
    setBusy(true);
    try {
      if (on) {
        if (!(await PocketPal.hasOverlayPermission())) {
          Alert.alert(
            'Allow display over other apps',
            'PocketPal needs this permission to show your companion on top of other apps. It is only used to draw the companion; PocketPal never reads your screen.',
            [
              {text: 'Not now', style: 'cancel'},
              {text: 'Open settings', onPress: () => PocketPal.requestOverlayPermission()},
            ],
          );
          return;
        }
        // Optional: the companion works without notifications; ask once, never repeatedly.
        await requestNotificationsOnce((await PocketPal.getStatus()).sdkInt);
        await PocketPal.startOverlay({
          characterId: prefs.activeCharacterId,
          sizeDp: prefs.characterSize,
          opacity: prefs.characterOpacity,
          displayMode: prefs.displayMode,
          snapToEdge: prefs.snapToEdge,
          reducedMotion: prefs.reducedMotion,
        });
      } else {
        await PocketPal.stopOverlay();
      }
    } catch (e: any) {
      Alert.alert('Companion error', String(e?.message ?? e));
    } finally {
      setBusy(false);
      refresh();
    }
  };

  const running = !!status?.overlayRunning;

  return (
    <ScrollView style={{backgroundColor: colors.bg}} contentContainerStyle={styles.pad}>
      <Title>Hi there 👋</Title>
      <Card style={{alignItems: 'center'}}>
        <Text style={{fontSize: 72}} accessibilityLabel="Your companion">🐱</Text>
        <Text style={[type.heading, {color: colors.text}]}>{prefs.companionName}</Text>
        <Body muted>{running ? 'Floating on your screen' : 'Resting inside PocketPal'}</Body>
        <View style={styles.row}>
          <Body>Floating companion</Body>
          <Switch
            accessibilityLabel="Floating companion on or off"
            value={running}
            disabled={busy || !PocketPal.isAvailable}
            onValueChange={toggle}
          />
        </View>
      </Card>

      {!PocketPal.isAvailable && (
        <Card>
          <Body muted>The floating companion is only available on Android devices.</Body>
        </Card>
      )}

      {PocketPal.isAvailable && status && !status.overlayPermission && (
        <Card>
          <Text style={[type.heading, {color: colors.text}]}>Overlay permission needed</Text>
          <Body muted>Without “Display over other apps”, your companion can only live inside PocketPal.</Body>
          <Button label="Grant permission" onPress={() => PocketPal.requestOverlayPermission()} />
        </Card>
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  pad: {padding: spacing.md, gap: spacing.md},
  row: {flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', alignSelf: 'stretch', marginTop: spacing.sm},
});

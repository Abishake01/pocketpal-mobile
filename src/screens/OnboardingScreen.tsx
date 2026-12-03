import React, {useCallback, useEffect, useRef, useState} from 'react';
import {Animated, AppState, Easing, Image, Pressable, ScrollView, Text, View} from 'react-native';
import {SafeAreaView} from 'react-native-safe-area-context';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card, TextField} from '../components/ui';
import {Icon, IconName} from '../components/Icon';
import {CHARACTERS, CORE_CHARACTERS} from '../characters/catalog';
import {PORTRAITS} from '../characters/portraits';
import {usePrefs} from '../store/preferences';
import {NativeStatus, PocketPal} from '../native/PocketPalNative';
import {requestNotifications} from '../native/permissions';
import {setOverlay} from '../services/overlay';
import {radius, spacing, type} from '../theme/tokens';

/** First-run flow: meet the companion, how it helps, choose one, then each permission explained before it is requested. Everything optional can be skipped. */
export default function OnboardingScreen({onDone}: {onDone: () => void}) {
  const {colors} = useTheme();
  const prefs = usePrefs();
  const [step, setStep] = useState(0);
  const [status, setStatus] = useState<NativeStatus | null>(null);
  const bounce = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    if (prefs.reducedMotion) return;
    const loop = Animated.loop(Animated.sequence([
      Animated.timing(bounce, {toValue: -12, duration: 600, easing: Easing.out(Easing.quad), useNativeDriver: true}),
      Animated.timing(bounce, {toValue: 0, duration: 600, easing: Easing.in(Easing.quad), useNativeDriver: true}),
    ]));
    loop.start(); return () => loop.stop();
  }, [bounce, prefs.reducedMotion]);

  const refresh = useCallback(async () => { if (PocketPal.isAvailable) { try { setStatus(await PocketPal.getStatus()); } catch { /* ignore */ } } }, []);
  useEffect(() => { refresh(); const s = AppState.addEventListener('change', st => st === 'active' && refresh()); return () => s.remove(); }, [refresh]);

  const character = CHARACTERS.find(c => c.id === prefs.activeCharacterId) ?? CHARACTERS[0];
  const choose = (id: string) => {
    const c = CHARACTERS.find(x => x.id === id)!;
    usePrefs.getState().set({activeCharacterId: id, displayMode: c.capabilities.includes('CAN_SWING') ? 'free_roaming' : 'patrol'});
  };
  const finish = () => { usePrefs.getState().set({onboarded: true}); onDone(); };

  const pages = 4;
  const perm = (icon: IconName, title: string, why: string, granted: boolean, action: string, onAction: () => void, optional = true) => (
    <Card key={title} style={granted ? {borderColor: colors.success, borderWidth: 1.5} : undefined}>
      <View style={{flexDirection: 'row', alignItems: 'center', gap: spacing.sm}}>
        <Icon name={granted ? 'check' : icon} size={22} color={granted ? colors.success : colors.primary} strokeWidth={granted ? 3 : 2} />
        <Text style={[type.heading, {color: colors.text, flex: 1}]}>{title}</Text>
        {optional && !granted ? <Text style={[type.caption, {color: colors.textMuted}]}>optional</Text> : null}
      </View>
      <Body muted>{why}</Body>
      {!granted ? <Button label={action} onPress={onAction} /> : <Text style={[type.caption, {color: colors.success}]}>Allowed ✓</Text>}
    </Card>
  );

  return (
    <SafeAreaView style={{flex: 1, backgroundColor: colors.bg}}>
      <ScrollView contentContainerStyle={{padding: spacing.lg, gap: spacing.md, flexGrow: 1}} keyboardShouldPersistTaps="handled">
        <View style={{flexDirection: 'row', justifyContent: 'center', gap: 8}} accessibilityLabel={`Step ${step + 1} of ${pages}`}>
          {Array.from({length: pages}, (_, i) => <View key={i} style={{width: i === step ? 28 : 8, height: 8, borderRadius: 4, backgroundColor: i === step ? colors.primary : colors.surfaceAlt}} />)}
        </View>

        {step === 0 && (
          <View style={{alignItems: 'center', gap: spacing.md, paddingTop: spacing.lg}}>
            <Animated.View style={{transform: [{translateY: bounce}]}}><Image source={PORTRAITS[character.id]} style={{width: 220, height: 220}} resizeMode="contain" accessibilityLabel={`${character.name}, your companion`} /></Animated.View>
            <Text style={[type.title, {color: colors.text, textAlign: 'center'}]}>Meet your new digital companion</Text>
            <Text style={[type.body, {color: colors.textMuted, textAlign: 'center'}]}>A little friend who walks across your screen, says hi, and nudges you toward healthier habits.</Text>
          </View>
        )}

        {step === 1 && (
          <View style={{gap: spacing.md, paddingTop: spacing.lg}}>
            <Text style={[type.title, {color: colors.text}]}>Small habits, big difference</Text>
            {([
              ['phone', 'Screen-time breaks', 'After a long stretch on your phone, your companion suggests a break.'],
              ['drop', 'Water reminders', 'Gentle hourly nudges during the day, and a log to track your own goal.'],
              ['bell', 'Your own reminders', 'Study, medicine, calls, meetings: your companion delivers them.'],
              ['target', 'Focus mode', 'A quiet timer that celebrates when you finish.'],
            ] as [IconName, string, string][]).map(([icon, t, d]) => (
              <View key={t} style={{flexDirection: 'row', gap: spacing.md, alignItems: 'center'}}>
                <View style={{width: 48, height: 48, borderRadius: 24, backgroundColor: colors.surfaceAlt, alignItems: 'center', justifyContent: 'center'}}><Icon name={icon} size={24} color={colors.primary} /></View>
                <View style={{flex: 1}}><Text style={[type.body, {color: colors.text, fontWeight: '700'}]}>{t}</Text><Text style={[type.caption, {color: colors.textMuted}]}>{d}</Text></View>
              </View>
            ))}
            <Card><Body muted>No account, no internet needed, and nothing leaves your phone.</Body></Card>
          </View>
        )}

        {step === 2 && (
          <View style={{gap: spacing.md, paddingTop: spacing.md}}>
            <Text style={[type.title, {color: colors.text}]}>Choose your first companion</Text>
            <View style={{flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, justifyContent: 'center'}}>
              {CORE_CHARACTERS.map(c => {
                const on = c.id === character.id;
                return (
                  <Pressable key={c.id} accessibilityRole="button" accessibilityState={{selected: on}} accessibilityLabel={c.name} onPress={() => choose(c.id)}
                    style={{width: '30%', alignItems: 'center', padding: spacing.sm, borderRadius: radius.lg, backgroundColor: colors.surface, borderWidth: on ? 2.5 : 1, borderColor: on ? colors.primary : colors.border}}>
                    <Image source={PORTRAITS[c.id]} style={{width: 76, height: 76}} resizeMode="contain" />
                    <Text numberOfLines={1} style={[type.caption, {color: colors.text}]}>{c.name}</Text>
                  </Pressable>
                );
              })}
            </View>
            <TextField label="Give them a name" value={prefs.companionName} onChangeText={t => usePrefs.getState().set({companionName: t.slice(0, 20)})} placeholder="Pal" maxLength={20} />
            <TextField label="What should they call you? (optional)" value={prefs.userName} onChangeText={t => usePrefs.getState().set({userName: t.slice(0, 24)})} maxLength={24} />
            <Body muted>You can change your companion any time in the Companions tab.</Body>
          </View>
        )}

        {step === 3 && (
          <View style={{gap: spacing.md, paddingTop: spacing.md}}>
            <Text style={[type.title, {color: colors.text}]}>Three quick permissions</Text>
            <Body muted>Each one is optional. We explain why before asking, and we won’t keep asking if you say no.</Body>
            {perm('shield', 'Display over other apps', 'Lets your companion walk over other apps. It only draws the companion; PocketPal never reads your screen. Without it your companion stays inside PocketPal.',
              !!status?.overlayPermission, 'Allow', () => setOverlay(true).then(refresh))}
            {perm('phone', 'Usage access', 'Lets PocketPal measure real screen time and notice long stretches of phone use. Android shows a special settings screen for this. PocketPal never sees what you do inside apps. Without it, screen-time charts and break reminders stay off.',
              !!status?.usageAccess, 'Open settings', () => PocketPal.openUsageAccessSettings())}
            {perm('bell', 'Notifications', 'Lets reminders reach you with Done and Snooze buttons, even when your companion is hidden.',
              !!status?.notificationsPermission, 'Allow', async () => { const r = await requestNotifications(status?.sdkInt ?? 33); if (r === 'settings') PocketPal.openAppSettings(); refresh(); })}
            <Body muted>Seeing “Access denied / restricted setting”? Android blocks some permissions for apps installed from an APK. Open App settings, tap ⋮ and choose “Allow restricted settings”.</Body>
            <Button label="Open app settings" variant="ghost" onPress={() => PocketPal.openAppSettings()} />
          </View>
        )}

        <View style={{flex: 1}} />
        <View style={{flexDirection: 'row', gap: spacing.sm, alignItems: 'center', justifyContent: 'space-between'}}>
          {step > 0 ? <Button label="Back" variant="ghost" onPress={() => setStep(step - 1)} /> : <View />}
          {step < pages - 1 ? <Button label="Next" onPress={() => setStep(step + 1)} /> : <Button label={status?.overlayPermission ? 'Finish' : 'Skip for now & finish'} onPress={finish} />}
        </View>
        {step < pages - 1 ? <Pressable accessibilityRole="button" onPress={finish} style={{alignSelf: 'center', minHeight: 44, justifyContent: 'center'}}><Text style={[type.caption, {color: colors.textMuted}]}>Skip intro</Text></Pressable> : null}
      </ScrollView>
    </SafeAreaView>
  );
}

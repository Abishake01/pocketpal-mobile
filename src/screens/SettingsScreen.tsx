import React from 'react';
import {Alert, Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card, Screen, SectionTitle, TextField} from '../components/ui';
import {Chips, Stepper, TimeStepper, ToggleRow} from '../components/controls';
import {Icon} from '../components/Icon';
import {ThemePref, usePrefs} from '../store/preferences';
import {PocketPal, UsageReport} from '../native/PocketPalNative';
import {requestNotifications} from '../native/permissions';
import {applyOverlayConfig, setOverlay} from '../services/overlay';
import {refreshWellbeing, syncNative, useWellbeing} from '../services/wellbeing';
import {getDb} from '../db/nitroAdapter';
import * as repo from '../db/repo';
import {fmtDuration} from '../domain/time';
import {useLoader, usePermissions} from '../hooks';
import {spacing, type} from '../theme/tokens';

function PermissionRow({title, granted, detail, action, onAction}: {title: string; granted: boolean; detail: string; action: string; onAction: () => void}) {
  const {colors} = useTheme();
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', gap: spacing.md, minHeight: 56}} accessible accessibilityLabel={`${title}: ${granted ? 'allowed' : 'not allowed'}`}>
      <View style={{width: 32, height: 32, borderRadius: 16, backgroundColor: granted ? colors.success : colors.surfaceAlt, alignItems: 'center', justifyContent: 'center'}}>
        <Icon name={granted ? 'check' : 'x'} size={18} color={granted ? '#fff' : colors.textMuted} strokeWidth={3} />
      </View>
      <View style={{flex: 1}}><Text style={[type.body, {color: colors.text, fontWeight: '600'}]}>{title}</Text><Text style={[type.caption, {color: colors.textMuted}]}>{detail}</Text></View>
      {!granted ? <Button label={action} variant="ghost" onPress={onAction} /> : null}
    </View>
  );
}

export default function SettingsScreen() {
  const {colors} = useTheme();
  const prefs = usePrefs();
  const bump = useWellbeing(s => s.bump);
  const {status, refresh} = usePermissions();
  const {data: usage} = useLoader<UsageReport | null>(async () => (PocketPal.isAvailable ? PocketPal.getUsageReport(7) : null));

  /** Saves a setting and tells the background code (quiet hours, glass size, usage rules and personality all affect native alarms). */
  const save = async (patch: Parameters<typeof prefs.set>[0], native = true) => { usePrefs.getState().set(patch); if (native) await syncNative(); };
  const setThreshold = async (min: number) => {
    usePrefs.getState().set({usage: {thresholdMin: min}});
    const db = await getDb(); const r = (await repo.listReminders(db)).find(x => x.id === 'builtin-screen-time');
    if (r) await repo.saveReminder(db, {...r, intervalMinutes: usePrefs.getState().usage.thresholdMin, description: `After ${usePrefs.getState().usage.thresholdMin} minutes of continuous use`});
    await syncNative(db); bump();
  };
  const toggleExcluded = (pkg: string) => { const ex = prefs.usage.excluded; save({usage: {excluded: ex.includes(pkg) ? ex.filter(p => p !== pkg) : [...ex, pkg]}}); };

  const clearUsage = () => Alert.alert('Clear usage history?', 'Saved screen-time history on this phone will be deleted. Android’s own records are not affected.', [
    {text: 'Cancel', style: 'cancel'}, {text: 'Clear', style: 'destructive', onPress: async () => { await repo.clearUsageHistory(await getDb()); bump(); }},
  ]);
  const resetAll = () => Alert.alert('Reset all PocketPal data?', 'This deletes your reminders, water log, focus history, usage history and all settings. It cannot be undone.', [
    {text: 'Cancel', style: 'cancel'},
    {text: 'Reset everything', style: 'destructive', onPress: async () => {
      try { await PocketPal.stopOverlay(); } catch { /* not running */ }
      const db = await getDb(); await repo.resetAllData(db); usePrefs.getState().reset();
      await refreshWellbeing(); refresh(); bump();
    }},
  ]);

  const apps = usage?.apps ?? [];
  return (
    <Screen title="Settings" subtitle="Everything stays on this phone">
      <SectionTitle>You</SectionTitle>
      <Card>
        <TextField label="Your name (for greetings)" value={prefs.userName} onChangeText={t => save({userName: t.slice(0, 24)}, false)} placeholder="Optional" maxLength={24} />
        <Chips label="Your companion talks in a… way" value={prefs.personality} onChange={v => save({personality: v})} options={[{value: 'friendly', label: 'Friendly'}, {value: 'superhero', label: 'Superhero'}]} />
        <Body muted>Messages are written on this phone. No AI service or internet is used.</Body>
      </Card>

      <SectionTitle>Appearance</SectionTitle>
      <Card><Chips label="Theme" value={prefs.theme} onChange={(v: ThemePref) => save({theme: v}, false)} options={[{value: 'system', label: 'Match phone'}, {value: 'light', label: 'Light'}, {value: 'dark', label: 'Dark'}]} /></Card>

      <SectionTitle>Quiet hours</SectionTitle>
      <Card>
        <ToggleRow label="Pause reminders at night" hint="Reminders wait until quiet hours end. Bedtime reminders still show." value={prefs.quietHours.enabled} onChange={v => save({quietHours: {enabled: v}})} />
        {prefs.quietHours.enabled ? (<><TimeStepper label="From" value={prefs.quietHours.start} onChange={v => save({quietHours: {start: v}})} /><TimeStepper label="Until" value={prefs.quietHours.end} onChange={v => save({quietHours: {end: v}})} /></>) : null}
      </Card>

      <SectionTitle>Water</SectionTitle>
      <Card>
        <Stepper label="Daily goal" value={prefs.waterGoalMl} step={250} min={500} max={6000} format={v => `${v} ml`} onChange={v => save({waterGoalMl: v}, false)} />
        <Stepper label="Glass size" value={prefs.glassMl} step={50} min={50} max={1500} format={v => `${v} ml`} onChange={v => save({glassMl: v})} />
        <Body muted>This is your own goal, not medical advice. Ask a health professional what is right for you. Edit the water reminder’s times in Reminders.</Body>
      </Card>

      <SectionTitle>Screen-time breaks</SectionTitle>
      <Card>
        <ToggleRow label="Watch for long phone sessions" hint="Needs Usage access. Uses Android’s usage events, no screen content." value={prefs.usage.enabled} onChange={v => save({usage: {enabled: v}})} />
        <Chips label="Remind me after" value={prefs.usage.thresholdMin} onChange={setThreshold} options={[15, 30, 45, 60].map(v => ({value: v, label: `${v} min`}))} />
        <Stepper label="Custom" value={prefs.usage.thresholdMin} step={5} min={5} max={240} format={v => `${v} min`} onChange={setThreshold} />
        <Stepper label="A break counts after" value={prefs.usage.breakResetMin} step={1} min={1} max={60} format={v => `${v} min`} onChange={v => save({usage: {breakResetMin: v}})} />
        <Body muted>Time with the screen off or locked is never counted as use.</Body>
      </Card>
      {apps.length > 0 ? (
        <Card>
          <Text style={[type.heading, {color: colors.text}]}>Don’t count these apps</Text>
          <Body muted>Pick apps (e.g. a music or video app) to leave out of screen time and break reminders.</Body>
          {apps.map(a => <ToggleRow key={a.pkg} label={a.label} hint={`${fmtDuration(a.ms)} this week`} value={prefs.usage.excluded.includes(a.pkg)} onChange={() => toggleExcluded(a.pkg)} />)}
        </Card>
      ) : null}

      <SectionTitle>Battery & motion</SectionTitle>
      <Card>
        <ToggleRow label="Battery saver mode" hint="Lower frame rate for the floating companion." value={prefs.batterySaver} onChange={async v => { usePrefs.getState().set({batterySaver: v}); await applyOverlayConfig(); }} />
        <ToggleRow label="Reduced motion" hint="No wandering or animated charts." value={prefs.reducedMotion} onChange={async v => { usePrefs.getState().set({reducedMotion: v}); await applyOverlayConfig(); }} />
        <Body muted>Some phone brands stop background apps aggressively. If reminders or your companion stop appearing, open App settings → Battery and choose “Unrestricted” / “Don’t optimise” for PocketPal.</Body>
        <Button label="Open app settings" variant="ghost" onPress={() => PocketPal.openAppSettings()} />
      </Card>

      <SectionTitle>Permissions</SectionTitle>
      <Card>
        <PermissionRow title="Display over other apps" granted={!!status?.overlayPermission} detail="Lets your companion walk over other apps" action="Allow" onAction={() => setOverlay(true).then(refresh)} />
        <PermissionRow title="Usage access" granted={!!status?.usageAccess} detail="Real screen time and break reminders" action="Open" onAction={() => PocketPal.openUsageAccessSettings()} />
        <PermissionRow title="Notifications" granted={!!status?.notificationsPermission} detail="Reminders with Done and Snooze buttons" action="Allow" onAction={async () => { if (status && (await requestNotifications(status.sdkInt)) === 'settings') PocketPal.openAppSettings(); refresh(); }} />
        <Body muted>Seeing “Access denied” or “restricted setting”? Android blocks some permissions for apps installed from an APK. Open App settings, tap ⋮ and choose “Allow restricted settings”, then try again.</Body>
        <Button label="Open app settings" variant="ghost" onPress={() => PocketPal.openAppSettings()} />
      </Card>

      <SectionTitle>Privacy</SectionTitle>
      <Card>
        <View style={{flexDirection: 'row', gap: spacing.sm, alignItems: 'center'}}><Icon name="shield" size={20} color={colors.success} /><Text style={[type.heading, {color: colors.text}]}>Stays on your phone</Text></View>
        <Body muted>PocketPal has no internet permission in release builds. It never reads your screen, messages or passwords, takes screenshots, or sends anything anywhere.</Body>
        <Button label="Clear usage history" variant="ghost" onPress={clearUsage} />
        <Button label="Reset all data" variant="danger" onPress={resetAll} />
      </Card>
      <Body muted>PocketPal 1.0 · works fully offline</Body>
    </Screen>
  );
}

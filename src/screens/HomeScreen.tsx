import React, {useEffect, useRef, useState} from 'react';
import {Switch, Text, View} from 'react-native';
import {useNavigation} from '@react-navigation/native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card, ErrorState, LoadingState, PermissionCard, Screen, SectionTitle, StatTile} from '../components/ui';
import {CompanionPreview, PreviewHandle} from '../components/CompanionPreview';
import {FocusCard} from '../components/FocusCard';
import {ProgressRing} from '../components/charts';
import {Icon} from '../components/Icon';
import {usePrefs} from '../store/preferences';
import {PocketPal, UsageReport} from '../native/PocketPalNative';
import {requestNotifications} from '../native/permissions';
import {setOverlay} from '../services/overlay';
import {useWellbeing} from '../services/wellbeing';
import {getDb} from '../db/nitroAdapter';
import * as repo from '../db/repo';
import {CHARACTERS} from '../characters/catalog';
import {dateKey, fmtDuration, fmtWhen, startOfDay} from '../domain/time';
import {useLoader, usePermissions} from '../hooks';
import {radius, spacing, type} from '../theme/tokens';

const greeting = () => { const h = new Date().getHours(); return h < 5 ? 'Good night' : h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening'; };

export default function HomeScreen() {
  const {colors} = useTheme();
  const nav = useNavigation<any>();
  const prefs = usePrefs();
  const {status, refresh} = usePermissions();
  const bump = useWellbeing(s => s.bump);
  const nextTriggers = useWellbeing(s => s.nextTriggers);
  const preview = useRef<PreviewHandle>(null);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');

  const {data, error, loading, reload} = useLoader(async () => {
    const db = await getDb(); const day0 = startOfDay();
    const [water, reminders, stats, focus] = await Promise.all([repo.waterToday(db), repo.listReminders(db), repo.reminderStats(db, day0), repo.focusStats(db, day0)]);
    let usage: UsageReport | null = null;
    if (PocketPal.isAvailable) { try { usage = await PocketPal.getUsageReport(2); } catch { /* usage access missing */ } }
    return {water, reminders, stats, focus, usage};
  });
  useEffect(() => { const t = setInterval(reload, 30000); return () => clearInterval(t); }, [reload]); // keeps "continuous use" live while this tab is open

  const character = CHARACTERS.find(c => c.id === prefs.activeCharacterId) ?? CHARACTERS[0];
  const running = !!status?.overlayRunning;
  const swings = character.capabilities.includes('CAN_SWING');

  const toggle = async (on: boolean) => { setBusy(true); await setOverlay(on); setBusy(false); refresh(); };
  const drink = async () => {
    const db = await getDb(); await repo.addWater(db, prefs.glassMl); preview.current?.play('drink'); setNote(`+${prefs.glassMl} ml logged. Nice!`); bump();
  };

  if (loading) return <Screen title={`${greeting()}${prefs.userName ? `, ${prefs.userName}` : ''}`}><LoadingState /></Screen>;
  if (error || !data) return <Screen title="Home"><ErrorState message={error ?? 'Could not load your data.'} onRetry={reload} /></Screen>;

  const today = data.usage?.days.find(d => d.date === dateKey(Date.now()));
  const nextEntry = Object.entries(nextTriggers).map(([id, at]) => ({r: data.reminders.find(x => x.id === id && x.enabled), at})).filter(x => x.r && x.at > Date.now()).sort((a, b) => a.at - b.at)[0];
  const habitsDone = data.stats.completed, habitsShown = data.stats.triggered;
  const lines: string[] = [];
  if (data.usage?.hasAccess) lines.push(`${fmtDuration(today?.screenMs ?? 0)} on your phone so far`);
  lines.push(`${data.water} of ${prefs.waterGoalMl} ml of water`);
  if (habitsShown > 0) lines.push(`${habitsDone} of ${habitsShown} reminders completed`);
  if (data.focus.completed > 0) lines.push(`${data.focus.completed} focus session${data.focus.completed > 1 ? 's' : ''} (${data.focus.minutes} min)`);

  return (
    <Screen title={`${greeting()}${prefs.userName ? `, ${prefs.userName}` : ''}`} subtitle={`${prefs.companionName} is ${running ? 'on your screen' : 'resting in the app'}`} onRefresh={reload}>
      <Card style={{backgroundColor: colors.hero, padding: 0, overflow: 'hidden'}}>
        <CompanionPreview ref={preview} style={{height: 250}} characterId={character.id} movement={prefs.movement} sizeDp={Math.min(prefs.characterSize, 84)} reducedMotion={prefs.reducedMotion}
          mode={swings ? 'free_roaming' : 'patrol'} frequency={swings ? 'normal' : 'manual'} gestures={prefs.movement.gestureMovement} />
        <View style={{padding: spacing.md, gap: spacing.sm}}>
          <View style={{flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between'}}>
            <View style={{flex: 1}}>
              <Text style={[type.heading, {color: colors.heroText}]}>{prefs.companionName} · {character.name}</Text>
              <Text style={[type.caption, {color: colors.heroText, opacity: 0.8}]}>Tap the head for stars, the body for a tickle</Text>
            </View>
            <View style={{alignItems: 'center'}}>
              <Switch accessibilityLabel="Floating companion on or off" value={running} disabled={busy || !PocketPal.isAvailable} onValueChange={toggle} />
              <Text style={[type.caption, {color: colors.heroText}]}>{running ? 'ON' : 'OFF'}</Text>
            </View>
          </View>
        </View>
      </Card>

      {status && !status.overlayPermission && (
        <PermissionCard icon="shield" title="Show me over other apps" why="Allow “Display over other apps” so your companion can walk across your screen while you use other apps. It only draws the companion; PocketPal never reads your screen."
          without="Without it, your companion lives inside PocketPal only." action="Allow" onAction={() => setOverlay(true).then(refresh)} secondary="App settings" onSecondary={() => PocketPal.openAppSettings()} />
      )}
      {status && !status.notificationsPermission && (
        <PermissionCard icon="bell" title="Turn on reminder notifications" why="Notifications let reminders reach you even when the companion is hidden, with Done and Snooze buttons." without="Without them you will only see reminders through the floating companion."
          action="Allow" onAction={async () => { const r = await requestNotifications(status.sdkInt); if (r === 'settings') PocketPal.openAppSettings(); refresh(); }} />
      )}

      <View style={{flexDirection: 'row', gap: spacing.sm}}>
        <Button label={`Drink ${prefs.glassMl} ml`} onPress={drink} />
        <Button label="Take a break" variant="ghost" onPress={() => { preview.current?.play('stretch'); setNote('Look away from the screen for a minute. 💙'); }} />
        <Button label="+ Reminder" variant="ghost" onPress={() => nav.navigate('Reminders', {new: Date.now()})} />
      </View>
      {note ? <Body muted>{note}</Body> : null}

      <SectionTitle>Today</SectionTitle>
      <View style={{flexDirection: 'row', gap: spacing.sm}}>
        <Card style={{flex: 1, alignItems: 'center'}}>
          <ProgressRing value={data.water / prefs.waterGoalMl} label={`${Math.round(Math.min(1, data.water / prefs.waterGoalMl) * 100)}%`} sub={`${data.water} ml`} color={colors.primary} />
          <Text style={[type.caption, {color: colors.textMuted}]}>Goal {prefs.waterGoalMl} ml</Text>
        </Card>
        <View style={{flex: 1, gap: spacing.sm}}>
          {data.usage?.hasAccess ? (
            <>
              <StatTile icon="phone" label="Screen time" value={fmtDuration(today?.screenMs ?? 0)} />
              <StatTile icon="clock" label="In a row now" value={fmtDuration(data.usage.continuousMs)} tint={data.usage.continuousMs > prefs.usage.thresholdMin * 60000 ? colors.warning : colors.primary} />
            </>
          ) : (
            <StatTile icon="phone" label="Screen time" value="Needs access" hint="Tap to allow usage access" onPress={() => nav.navigate('Insights')} />
          )}
        </View>
      </View>
      <View style={{flexDirection: 'row', gap: spacing.sm}}>
        <StatTile icon="bell" label="Next reminder" value={nextEntry ? fmtWhen(nextEntry.at) : '—'} hint={nextEntry?.r?.title ?? 'No reminders scheduled'} onPress={() => nav.navigate('Reminders')} />
        <StatTile icon="check" label="Habits done" value={habitsShown ? `${habitsDone}/${habitsShown}` : '—'} hint={habitsShown ? 'reminders completed today' : 'Nothing shown yet today'} tint={colors.success} />
      </View>

      <Card>
        <Text style={[type.heading, {color: colors.text}]}>Daily summary</Text>
        {lines.map(l => <View key={l} style={{flexDirection: 'row', gap: 8, alignItems: 'center'}}><Icon name="check" size={16} color={colors.success} /><Body>{l}</Body></View>)}
      </Card>

      <FocusCard />
    </Screen>
  );
}

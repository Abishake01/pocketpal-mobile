import React, {useEffect, useState} from 'react';
import {Alert, Pressable, Switch, Text, View} from 'react-native';
import {useRoute} from '@react-navigation/native';
import {useTheme} from '../theme/ThemeProvider';
import {Button, Card, EmptyState, ErrorState, LoadingState, PermissionCard, Screen, SectionTitle} from '../components/ui';
import {ReminderEditor} from '../components/ReminderEditor';
import {Icon, IconName} from '../components/Icon';
import {getDb} from '../db/nitroAdapter';
import * as repo from '../db/repo';
import {Reminder, newReminder, scheduleSummary} from '../domain/reminders';
import {fmtWhen} from '../domain/time';
import {syncNative, useWellbeing} from '../services/wellbeing';
import {PocketPal} from '../native/PocketPalNative';
import {useLoader, usePermissions} from '../hooks';
import {spacing, type} from '../theme/tokens';

const ICON: Partial<Record<string, IconName>> = {water: 'drop', screen_time: 'phone', eyes: 'phone', sleep: 'moon', morning: 'smile', focus: 'target', stretch: 'smile', walk: 'smile', posture: 'smile'};

export default function RemindersScreen() {
  const {colors} = useTheme();
  const route = useRoute<any>();
  const bump = useWellbeing(s => s.bump);
  const next = useWellbeing(s => s.nextTriggers);
  const {status} = usePermissions();
  const {data, error, loading, reload} = useLoader(async () => repo.listReminders(await getDb()));
  const [editing, setEditing] = useState<{r: Reminder; isNew: boolean} | null>(null);

  useEffect(() => { if (route.params?.new) setEditing({r: newReminder(), isNew: true}); }, [route.params?.new]);

  const change = async (fn: (db: Awaited<ReturnType<typeof getDb>>) => Promise<void>) => { const db = await getDb(); await fn(db); await syncNative(db); bump(); };
  const toggle = (r: Reminder, on: boolean) => change(db => repo.setReminderEnabled(db, r.id, on));
  const save = async (r: Reminder) => { await change(db => repo.saveReminder(db, r)); };
  const remove = (r: Reminder) => Alert.alert('Delete reminder?', `“${r.title}” will be removed.`, [
    {text: 'Cancel', style: 'cancel'}, {text: 'Delete', style: 'destructive', onPress: async () => { await change(db => repo.deleteReminder(db, r.id)); setEditing(null); }},
  ]);
  const test = async (r: Reminder) => {
    if (!PocketPal.isAvailable) return;
    const ok = await PocketPal.fireReminderNow(r.id);
    if (!ok) Alert.alert('Could not send the test', 'The reminder has not reached the background service yet. Try again in a moment.');
    else setEditing(null);
  };

  const list = data ?? [];
  const mine = list.filter(r => !r.builtin), builtin = list.filter(r => r.builtin);

  const row = (r: Reminder) => {
    const at = next[r.id];
    const sub = !r.enabled ? 'Off' : r.scheduleType === 'after_usage' ? (status && !status.usageAccess ? 'Needs usage access' : 'Watching your screen time') : at ? `Next: ${fmtWhen(at)}` : 'Not scheduled';
    return (
      <Pressable key={r.id} accessibilityRole="button" accessibilityLabel={`${r.title}. ${scheduleSummary(r)}. ${sub}`} onPress={() => setEditing({r, isNew: false})}
        style={{flexDirection: 'row', alignItems: 'center', gap: spacing.md, paddingVertical: spacing.sm, minHeight: 64}}>
        <View style={{width: 44, height: 44, borderRadius: 22, backgroundColor: colors.surfaceAlt, alignItems: 'center', justifyContent: 'center'}}><Icon name={ICON[r.category] ?? 'bell'} size={22} color={r.enabled ? colors.primary : colors.textMuted} /></View>
        <View style={{flex: 1}}>
          <Text style={[type.body, {color: colors.text, fontWeight: '600'}]} numberOfLines={1}>{r.title}</Text>
          <Text style={[type.caption, {color: colors.textMuted}]} numberOfLines={1}>{scheduleSummary(r)}</Text>
          <Text style={[type.caption, {color: r.enabled ? colors.primary : colors.textMuted}]} numberOfLines={1}>{sub}</Text>
        </View>
        <Switch accessibilityLabel={`${r.title} on or off`} value={r.enabled} onValueChange={v => toggle(r, v)} />
      </Pressable>
    );
  };

  return (
    <>
      <Screen title="Reminders" subtitle="Gentle nudges from your companion" onRefresh={reload}
        right={<Pressable accessibilityRole="button" accessibilityLabel="New reminder" onPress={() => setEditing({r: newReminder(), isNew: true})} style={{width: 48, height: 48, borderRadius: 24, backgroundColor: colors.primary, alignItems: 'center', justifyContent: 'center'}}><Icon name="plus" size={26} color={colors.primaryText} /></Pressable>}>
        {status && !status.notificationsPermission ? (
          <PermissionCard icon="bell" title="Notifications are off" why="Reminders reach you as notifications with Done and Snooze buttons." without="You will still see reminders on your companion if it is running."
            action="Open app settings" onAction={() => PocketPal.openAppSettings()} />
        ) : null}
        {loading ? <LoadingState /> : error ? <ErrorState message={error} onRetry={reload} /> : (
          <>
            <SectionTitle>Your reminders</SectionTitle>
            {mine.length === 0 ? (
              <Card><EmptyState title="Nothing here yet" body="Add a reminder for studying, medication, a call or anything else. Your companion will deliver it." /><Button label="Create a reminder" onPress={() => setEditing({r: newReminder(), isNew: true})} /></Card>
            ) : <Card>{mine.map(row)}</Card>}
            <SectionTitle>Healthy habits</SectionTitle>
            <Card>{builtin.map(row)}</Card>
            <Text style={[type.caption, {color: colors.textMuted, paddingHorizontal: spacing.sm}]}>Reminders can arrive a few minutes late when your phone is saving battery (Android decides this). Quiet hours and the notification cooldown apply to every reminder except bedtime.</Text>
          </>
        )}
      </Screen>
      <ReminderEditor reminder={editing?.r ?? null} isNew={!!editing?.isNew} onClose={() => setEditing(null)} onSave={async r => { await save(r); if (editing?.isNew) setEditing(null); }} onDelete={remove} onTest={test} />
    </>
  );
}


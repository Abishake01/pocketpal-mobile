import React from 'react';
import {Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Card, EmptyState, ErrorState, LoadingState, PermissionCard, Screen, SectionTitle, StatTile} from '../components/ui';
import {BarChart, HBar, ProgressRing} from '../components/charts';
import {usePrefs} from '../store/preferences';
import {PocketPal, UsageReport} from '../native/PocketPalNative';
import {getDb} from '../db/nitroAdapter';
import * as repo from '../db/repo';
import {DAY_LABELS, dateKey, fmtDuration, startOfDay} from '../domain/time';
import {useLoader} from '../hooks';
import {spacing, type} from '../theme/tokens';

const hoursLabel = (ms: number) => (ms >= 3600000 ? `${(ms / 3600000).toFixed(1)}h` : `${Math.round(ms / 60000)}m`);

export default function InsightsScreen() {
  const {colors} = useTheme();
  const prefs = usePrefs();
  const {data, error, loading, reload} = useLoader(async () => {
    const db = await getDb(); const week0 = startOfDay(Date.now() - 6 * 86400000), day0 = startOfDay();
    const [water, week, today, focus, saved] = await Promise.all([repo.waterByDay(db, 7), repo.reminderStats(db, week0), repo.reminderStats(db, day0), repo.focusStats(db, week0), repo.getDailyUsage(db, 14)]);
    let usage: UsageReport | null = null;
    if (PocketPal.isAvailable) { try { usage = await PocketPal.getUsageReport(7); } catch { /* ignore */ } }
    // Keep a local history of the real numbers so they outlive Android's short event retention.
    if (usage?.hasAccess) await repo.saveDailyUsage(db, usage.days.filter(d => d.screenMs > 0).map(d => ({date: d.date, screenMs: d.screenMs, longestRunMs: d.longestRunMs, breaks: d.breaks})));
    return {water, week, today, focus, saved, usage};
  });

  if (loading) return <Screen title="Insights"><LoadingState /></Screen>;
  if (error || !data) return <Screen title="Insights"><ErrorState message={error ?? 'Could not load insights.'} onRetry={reload} /></Screen>;

  const {usage, saved, water, week, today, focus} = data;
  const live = new Map((usage?.days ?? []).map(d => [d.date, d]));
  const kept = new Map(saved.map(d => [d.date, d]));
  const days = Array.from({length: 7}, (_, i) => {
    const t = Date.now() - (6 - i) * 86400000, k = dateKey(t); const l = live.get(k), s = kept.get(k);
    return {key: k, label: DAY_LABELS[new Date(t).getDay()].slice(0, 1), screenMs: l?.screenMs ?? s?.screenMs ?? 0, longest: l?.longestRunMs ?? s?.longestRunMs ?? 0, breaks: l?.breaks ?? s?.breaks ?? 0, last: i === 6};
  });
  const hasUsage = days.some(d => d.screenMs > 0);
  const t = days[6], y = days[5];
  const compare = t.screenMs > 0 && y.screenMs > 0 ? (t.screenMs <= y.screenMs ? `So far today you've used your phone ${fmtDuration(y.screenMs - t.screenMs)} less than all of yesterday.` : `Today you've already used your phone ${fmtDuration(t.screenMs - y.screenMs)} more than all of yesterday.`) : null;
  const longest = Math.max(0, ...days.map(d => d.longest)), breaks = days.reduce((a, d) => a + d.breaks, 0);
  const apps = (usage?.apps ?? []).slice(0, 6), topMs = apps[0]?.ms ?? 1;
  const rate = repo.completionRate(week);
  const waterDays = water.filter(d => d.ml > 0);

  return (
    <Screen title="Insights" subtitle="Real numbers from your phone, kept on your phone" onRefresh={reload}>
      {usage && !usage.hasAccess ? (
        <PermissionCard icon="phone" title="Allow usage access" why="Android only shares screen time with apps you allow in a special settings screen. PocketPal uses it to measure real screen time and spot long stretches of phone use. It never sees what you do inside apps."
          without="Without it, screen-time charts, “time in a row” and break reminders stay empty. Water, reminders and focus still work." action="Open usage access" onAction={() => PocketPal.openUsageAccessSettings()} secondary="App settings" onSecondary={() => PocketPal.openAppSettings()} />
      ) : null}

      <SectionTitle>Screen time</SectionTitle>
      {hasUsage ? (
        <>
          <View style={{flexDirection: 'row', gap: spacing.sm}}>
            <StatTile icon="phone" label="Today" value={fmtDuration(t.screenMs)} hint={y.screenMs > 0 ? `Yesterday ${fmtDuration(y.screenMs)}` : undefined} />
            <StatTile icon="clock" label="Longest in a row" value={fmtDuration(longest)} hint="this week" tint={colors.warning} />
            <StatTile icon="coffee" label="Breaks" value={String(breaks)} hint="this week" tint={colors.success} />
          </View>
          {compare ? <Card><Text style={[type.body, {color: colors.text}]}>💡 {compare}</Text></Card> : null}
          <Card>
            <Text style={[type.heading, {color: colors.text}]}>This week</Text>
            <BarChart bars={days.map(d => ({label: d.label, value: d.screenMs, highlight: d.last}))} format={hoursLabel} />
          </Card>
          {apps.length ? (
            <Card>
              <Text style={[type.heading, {color: colors.text}]}>Most used apps</Text>
              {apps.map(a => <HBar key={a.pkg} label={a.label} valueLabel={fmtDuration(a.ms)} ratio={a.ms / topMs} />)}
            </Card>
          ) : null}
        </>
      ) : usage?.hasAccess ? <Card><EmptyState title="No screen time recorded yet" body="Use your phone as normal. Numbers appear here as Android reports them." /></Card> : null}

      <SectionTitle>Water</SectionTitle>
      <Card>
        <View style={{flexDirection: 'row', alignItems: 'center', gap: spacing.md}}>
          <ProgressRing value={water[6].ml / prefs.waterGoalMl} label={`${Math.round(Math.min(1, water[6].ml / prefs.waterGoalMl) * 100)}%`} sub={`${water[6].ml} ml`} />
          <View style={{flex: 1, gap: 4}}>
            <Text style={[type.heading, {color: colors.text}]}>Today</Text>
            <Body muted>Your goal: {prefs.waterGoalMl} ml (you can change it in Settings).</Body>
            {waterDays.length ? <Body muted>Logged on {waterDays.length} of the last 7 days.</Body> : null}
          </View>
        </View>
        {waterDays.length ? <BarChart goal={prefs.waterGoalMl} bars={water.map((d, i) => ({label: DAY_LABELS[new Date(d.date.replace(/-/g, '/')).getDay()].slice(0, 1), value: d.ml, highlight: i === 6}))} format={v => `${(v / 1000).toFixed(1)}L`} /> : <Body muted>No water logged yet. Tap “Drink” on Home when you have a glass.</Body>}
      </Card>

      <SectionTitle>Habits & focus</SectionTitle>
      <View style={{flexDirection: 'row', gap: spacing.sm}}>
        <StatTile icon="check" label="Completed today" value={today.triggered ? `${today.completed} of ${today.triggered}` : '—'} hint={today.triggered ? 'reminders' : 'No reminders shown yet'} tint={colors.success} />
        <StatTile icon="bell" label="Completion rate" value={rate === null ? '—' : `${Math.round(rate * 100)}%`} hint={rate === null ? 'No data yet' : `${week.completed} of ${week.triggered} this week`} />
        <StatTile icon="target" label="Focus" value={String(focus.completed)} hint={focus.completed ? `${focus.minutes} min this week` : 'No sessions yet'} />
      </View>
      {week.triggered > 0 ? <Body muted>This week: {week.snoozed} snoozed, {week.skipped + week.dismissed} skipped or dismissed{week.missed ? `, ${week.missed} missed` : ''}.</Body> : null}

      <Card>
        <Text style={[type.heading, {color: colors.text}]}>How accurate is this?</Text>
        <Body muted>Screen time comes from Android’s usage events and can differ a little from other apps or your phone’s own Digital Wellbeing. Android only keeps about a week of detail, so numbers from before you allowed access are unknown. Apps you exclude in Settings are not counted. Everything is stored on this phone only.</Body>
      </Card>
    </Screen>
  );
}

import React, {useState} from 'react';
import {Alert, Text, View} from 'react-native';
import {Button, Card} from './ui';
import {Chips, Stepper} from './controls';
import {Icon} from './Icon';
import {useTheme} from '../theme/ThemeProvider';
import {useTick} from '../hooks';
import {usePrefs} from '../store/preferences';
import {getDb} from '../db/nitroAdapter';
import {finishFocus, startFocus} from '../db/repo';
import {finishFocusIfDue, syncNative, useWellbeing} from '../services/wellbeing';
import {PocketPal} from '../native/PocketPalNative';
import {spacing, type} from '../theme/tokens';

/**
 * Optional focus timer. While it runs the companion sits quietly, autonomous movement is reduced and other reminders wait (priority-3 ones still
 * show). A one-time alarm announces the end even if the app is closed. It does not block other apps or change Do Not Disturb.
 */
export function FocusCard() {
  const {colors} = useTheme();
  const endsAt = usePrefs(s => s.focusEndsAt);
  const planned = usePrefs(s => s.focusPlannedMin);
  const [minutes, setMinutes] = useState(25);
  const [custom, setCustom] = useState(false);
  const bump = useWellbeing(s => s.bump);
  const running = endsAt > Date.now();
  useTick(1000, endsAt > 0);

  // The session ended while this screen was open: record it.
  React.useEffect(() => {
    if (endsAt > 0 && endsAt <= Date.now()) getDb().then(finishFocusIfDue).then(bump);
  });

  const start = async () => {
    const db = await getDb();
    const id = await startFocus(db, minutes);
    usePrefs.getState().set({focusEndsAt: Date.now() + minutes * 60000, focusSessionId: id, focusPlannedMin: minutes});
    try { await PocketPal.setFocusMode(true); await PocketPal.triggerReminderAnimation('FOCUS_START'); } catch { /* companion not running: fine */ }
    await syncNative(db); bump();
  };

  const cancel = () => Alert.alert('Stop focus session?', 'It will be recorded as cancelled.', [
    {text: 'Keep going', style: 'cancel'},
    {text: 'Stop', style: 'destructive', onPress: async () => {
      const db = await getDb(); const p = usePrefs.getState();
      if (p.focusSessionId) await finishFocus(db, p.focusSessionId, 'cancelled');
      usePrefs.getState().set({focusEndsAt: 0, focusSessionId: 0, focusPlannedMin: 0});
      try { await PocketPal.setFocusMode(false); } catch { /* ignore */ }
      await syncNative(db); bump();
    }},
  ]);

  if (running) {
    const left = Math.max(0, endsAt - Date.now()), mm = Math.floor(left / 60000), ss = Math.floor((left % 60000) / 1000);
    return (
      <Card style={{backgroundColor: colors.hero, alignItems: 'center'}}>
        <View style={{flexDirection: 'row', alignItems: 'center', gap: spacing.sm}}><Icon name="target" size={20} color={colors.heroText} /><Text style={[type.caption, {color: colors.heroText}]}>FOCUS · {planned} MIN</Text></View>
        <Text accessibilityLabel={`${mm} minutes ${ss} seconds left`} style={{fontSize: 56, fontWeight: '800', color: colors.heroText, fontVariant: ['tabular-nums']}}>{String(mm).padStart(2, '0')}:{String(ss).padStart(2, '0')}</Text>
        <Text style={[type.body, {color: colors.heroText, textAlign: 'center'}]}>Your companion is keeping quiet. Other reminders are paused.</Text>
        <Button label="Stop" variant="ghost" onPress={cancel} />
      </Card>
    );
  }
  return (
    <Card>
      <View style={{flexDirection: 'row', alignItems: 'center', gap: spacing.sm}}><Icon name="target" size={20} color={colors.primary} /><Text style={[type.heading, {color: colors.text}]}>Focus mode</Text></View>
      <Chips label="Session length" value={custom ? -1 : minutes} onChange={v => { if (v === -1) setCustom(true); else { setCustom(false); setMinutes(v); } }}
        options={[{value: 15, label: '15 min'}, {value: 25, label: '25 min'}, {value: 45, label: '45 min'}, {value: 60, label: '60 min'}, {value: -1, label: 'Custom'}]} />
      {custom ? <Stepper label="Minutes" value={minutes} step={5} min={5} max={180} format={v => `${v}`} onChange={setMinutes} /> : null}
      <Button label={`Start ${minutes}-minute focus`} onPress={start} />
    </Card>
  );
}

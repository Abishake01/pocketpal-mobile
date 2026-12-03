import React, {useState} from 'react';
import {Text, View} from 'react-native';
import {Body, Button, Sheet, TextField} from './ui';
import {Chips, MultiChips, Stepper, TimeStepper, ToggleRow} from './controls';
import {ANIMATIONS, CATEGORIES, Priority, Reminder, SCHEDULES, ScheduleType, validateReminder} from '../domain/reminders';
import {DAY_LABELS, hm, startOfDay} from '../domain/time';
import {useTheme} from '../theme/ThemeProvider';
import {spacing, type} from '../theme/tokens';

const PRIORITIES: {value: Priority; label: string}[] = [{value: 0, label: 'Low'}, {value: 1, label: 'Normal'}, {value: 2, label: 'High'}, {value: 3, label: 'Urgent'}];
const DAYS = DAY_LABELS.map((l, i) => ({value: i, label: l}));
const hasInterval = (t: ScheduleType) => t === 'every_minutes' || t === 'every_hours' || t === 'after_usage';

/** Full editor for custom and built-in reminders. Built-ins cannot be deleted, but every setting can be changed. */
export function ReminderEditor({reminder, isNew, onSave, onDelete, onTest, onClose}: {
  reminder: Reminder | null; isNew: boolean; onSave: (r: Reminder) => Promise<void>; onDelete: (r: Reminder) => void; onTest: (r: Reminder) => Promise<void>; onClose: () => void;
}) {
  const {colors} = useTheme();
  const [draft, setDraft] = useState<Reminder | null>(reminder);
  const [errors, setErrors] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  React.useEffect(() => { setDraft(reminder); setErrors([]); }, [reminder]);
  if (!draft) return <Sheet visible={false} title="" onClose={onClose}>{null}</Sheet>;
  const set = (p: Partial<Reminder>) => setDraft({...draft, ...p});
  const t = draft.scheduleType;
  const days = Math.max(0, Math.round(((draft.startDate ?? Date.now()) - startOfDay()) / 86400000));
  const oneTimeAt = (d: number, time: string) => startOfDay() + d * 86400000 + hm(time) * 60000;
  const timeOf = draft.time ?? '09:00';

  const changeType = (v: ScheduleType) => {
    const p: Partial<Reminder> = {scheduleType: v};
    if (v === 'every_minutes') p.intervalMinutes = draft.intervalMinutes && draft.intervalMinutes < 180 ? draft.intervalMinutes : 30;
    if (v === 'every_hours') p.intervalMinutes = draft.intervalMinutes && draft.intervalMinutes % 60 === 0 ? draft.intervalMinutes : 60;
    if (v === 'after_usage') p.intervalMinutes = draft.intervalMinutes && draft.intervalMinutes <= 240 ? draft.intervalMinutes : 30;
    if (v === 'weekly') p.repeatDays = [draft.repeatDays[0] ?? new Date().getDay()];
    if (v === 'weekdays' && draft.repeatDays.length === 0) p.repeatDays = [1, 2, 3, 4, 5];
    if (v === 'one_time') p.startDate = oneTimeAt(0, timeOf) > Date.now() ? oneTimeAt(0, timeOf) : oneTimeAt(1, timeOf);
    if (['daily', 'weekly', 'weekdays'].includes(v) && !draft.time) p.time = '09:00';
    set(p);
  };

  const save = async () => {
    const e = validateReminder(draft); setErrors(e); if (e.length) return;
    setBusy(true); try { await onSave(draft); } finally { setBusy(false); }
  };

  return (
    <Sheet visible title={isNew ? 'New reminder' : 'Edit reminder'} onClose={onClose}>
      <TextField label="Title" value={draft.title} onChangeText={v => set({title: v})} placeholder="e.g. Study for exams" maxLength={60} />
      <TextField label="Description (optional)" value={draft.description} onChangeText={v => set({description: v})} maxLength={120} />
      {!draft.builtin ? <Chips label="Category" options={CATEGORIES} value={draft.category} onChange={v => set({category: v})} /> : null}
      <TextField label="What the character says (optional)" value={draft.message} onChangeText={v => set({message: v})} placeholder="Mission alert! It's time to study." multiline maxLength={140} />

      <Chips label="When" options={SCHEDULES.map(s => ({value: s.value, label: s.label}))} value={t} onChange={changeType} />
      <Body muted>{SCHEDULES.find(s => s.value === t)?.hint}</Body>

      {t === 'every_minutes' && <Stepper label="Every" value={draft.intervalMinutes ?? 30} step={5} min={5} max={720} format={v => `${v} min`} onChange={v => set({intervalMinutes: v})} />}
      {t === 'every_hours' && <Stepper label="Every" value={(draft.intervalMinutes ?? 60) / 60} step={1} min={1} max={24} format={v => `${v} h`} onChange={v => set({intervalMinutes: v * 60})} />}
      {t === 'after_usage' && (
        <>
          <Chips label="After continuous phone use of" value={draft.intervalMinutes ?? 30} onChange={v => set({intervalMinutes: v})} options={[15, 20, 30, 45, 60].map(v => ({value: v, label: `${v} min`}))} />
          <Stepper label="Custom" value={draft.intervalMinutes ?? 30} step={5} min={5} max={240} format={v => `${v} min`} onChange={v => set({intervalMinutes: v})} />
          <Body muted>Needs Usage access (Settings). Screen-off and locked time never counts.</Body>
        </>
      )}
      {(t === 'weekly') && <Chips label="Day" options={DAYS} value={draft.repeatDays[0] ?? 0} onChange={v => set({repeatDays: [v]})} />}
      {(t === 'weekdays') && <MultiChips label="Days" options={DAYS} values={draft.repeatDays} onChange={v => set({repeatDays: v.sort()})} />}
      {t === 'one_time' && (
        <>
          <Stepper label="Days from today" value={days} step={1} min={0} max={365} format={v => (v === 0 ? 'Today' : v === 1 ? 'Tomorrow' : `${v} days`)} onChange={v => set({startDate: oneTimeAt(v, timeOf)})} />
          <TimeStepper label="At" value={timeOf} onChange={v => set({time: v, startDate: oneTimeAt(days, v)})} />
          <Body muted>{draft.startDate ? new Date(draft.startDate).toLocaleString() : ''}</Body>
        </>
      )}
      {(t === 'daily' || t === 'weekly' || t === 'weekdays') && <TimeStepper label="At" value={timeOf} onChange={v => set({time: v})} />}

      {hasInterval(t) && t !== 'after_usage' && (
        <>
          <ToggleRow label="Only during certain hours" hint="Outside them the reminder waits until the window opens." value={!!draft.activeStart} onChange={on => set(on ? {activeStart: '08:00', activeEnd: '22:00'} : {activeStart: null, activeEnd: null})} />
          {draft.activeStart ? (
            <>
              <TimeStepper label="From" value={draft.activeStart} onChange={v => set({activeStart: v})} />
              <TimeStepper label="Until" value={draft.activeEnd ?? '22:00'} onChange={v => set({activeEnd: v})} />
            </>
          ) : null}
        </>
      )}

      <Chips label="Priority" options={PRIORITIES} value={draft.priority} onChange={v => set({priority: v})} />
      <Body muted>Urgent reminders still show during focus mode and ignore the notification cooldown.</Body>
      <Stepper label="Snooze for" value={draft.snooze} step={5} min={1} max={120} format={v => `${v} min`} onChange={v => set({snooze: v})} />
      <Chips label="Character action" options={ANIMATIONS} value={draft.animation} onChange={v => set({animation: v})} />
      <ToggleRow label="Sound" value={draft.sound} onChange={v => set({sound: v})} />
      <ToggleRow label="Vibration" value={draft.vibrate} onChange={v => set({vibrate: v})} />
      <ToggleRow label="Enabled" value={draft.enabled} onChange={v => set({enabled: v})} />

      {errors.length > 0 && (
        <View accessibilityLiveRegion="polite" style={{gap: 4}}>{errors.map(e => <Text key={e} style={[type.caption, {color: colors.danger}]}>• {e}</Text>)}</View>
      )}
      <View style={{flexDirection: 'row', gap: spacing.sm, flexWrap: 'wrap'}}>
        <Button label={busy ? 'Saving…' : 'Save'} onPress={save} disabled={busy} />
        {!isNew ? <Button label="Send test now" variant="ghost" onPress={async () => { const e = validateReminder(draft); setErrors(e); if (!e.length) { await onSave(draft); await onTest(draft); } }} /> : null}
        {!isNew && !draft.builtin ? <Button label="Delete" variant="danger" onPress={() => onDelete(draft)} /> : null}
      </View>
    </Sheet>
  );
}


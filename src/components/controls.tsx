import React from 'react';
import {Pressable, StyleSheet, Switch, Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {MIN_TOUCH, radius, spacing, type} from '../theme/tokens';

export function ToggleRow({label, hint, value, onChange}: {label: string; hint?: string; value: boolean; onChange: (v: boolean) => void}) {
  const {colors} = useTheme();
  return (
    <View style={styles.row}>
      <View style={{flex: 1}}>
        <Text style={[type.body, {color: colors.text}]}>{label}</Text>
        {hint ? <Text style={[type.caption, {color: colors.textMuted}]}>{hint}</Text> : null}
      </View>
      <Switch accessibilityLabel={label} value={value} onValueChange={onChange} />
    </View>
  );
}

export function Stepper({label, value, step, min, max, format, onChange}: {label: string; value: number; step: number; min: number; max: number; format?: (v: number) => string; onChange: (v: number) => void}) {
  const {colors} = useTheme();
  const set = (v: number) => onChange(Math.round(Math.min(max, Math.max(min, v)) * 100) / 100);
  const btn = (txt: string, a11y: string, to: number, off: boolean) => (
    <Pressable accessibilityRole="button" accessibilityLabel={a11y} disabled={off} onPress={() => set(to)}
      style={[styles.stepBtn, {backgroundColor: colors.surfaceAlt, opacity: off ? 0.4 : 1}]}>
      <Text style={[type.heading, {color: colors.primary}]}>{txt}</Text>
    </Pressable>
  );
  return (
    <View style={styles.row}>
      <Text style={[type.body, {color: colors.text, flex: 1}]}>{label}</Text>
      {btn('−', `Decrease ${label}`, value - step, value <= min)}
      <Text style={[type.body, {color: colors.text, minWidth: 56, textAlign: 'center'}]}>{format ? format(value) : String(value)}</Text>
      {btn('+', `Increase ${label}`, value + step, value >= max)}
    </View>
  );
}

export function Chips<T extends string | number>({label, options, value, onChange}: {label: string; options: {value: T; label: string}[]; value: T; onChange: (v: T) => void}) {
  const {colors} = useTheme();
  return (
    <View style={{gap: spacing.sm}}>
      <Text style={[type.body, {color: colors.text}]}>{label}</Text>
      <View style={styles.chips}>
        {options.map(o => {
          const on = o.value === value;
          return (
            <Pressable key={String(o.value)} accessibilityRole="button" accessibilityState={{selected: on}} onPress={() => onChange(o.value)}
              style={[styles.chip, {backgroundColor: on ? colors.primary : colors.surfaceAlt}]}>
              <Text style={[type.caption, {color: on ? colors.primaryText : colors.text}]}>{o.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: {flexDirection: 'row', alignItems: 'center', gap: spacing.sm, minHeight: MIN_TOUCH},
  stepBtn: {width: MIN_TOUCH, height: MIN_TOUCH, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center'},
  chips: {flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm},
  chip: {minHeight: 40, paddingHorizontal: spacing.md, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center'},
});

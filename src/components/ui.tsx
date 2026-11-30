import React from 'react';
import {Pressable, StyleSheet, Text, View, ViewStyle, StyleProp} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {MIN_TOUCH, radius, spacing, type} from '../theme/tokens';

export function Card({children, style}: {children: React.ReactNode; style?: StyleProp<ViewStyle>}) {
  const {colors} = useTheme();
  return (
    <View
      style={[
        styles.card,
        {backgroundColor: colors.surface, shadowColor: colors.shadow, borderColor: colors.border},
        style,
      ]}>
      {children}
    </View>
  );
}

interface BtnProps {
  label: string;
  onPress: () => void;
  variant?: 'primary' | 'ghost' | 'danger';
  disabled?: boolean;
}
export function Button({label, onPress, variant = 'primary', disabled}: BtnProps) {
  const {colors} = useTheme();
  const bg = variant === 'primary' ? colors.primary : variant === 'danger' ? colors.danger : 'transparent';
  const fg = variant === 'ghost' ? colors.primary : colors.primaryText;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{disabled: !!disabled}}
      disabled={disabled}
      onPress={onPress}
      style={({pressed}) => [
        styles.btn,
        {backgroundColor: bg, opacity: disabled ? 0.5 : 1, transform: [{scale: pressed ? 0.97 : 1}]},
        variant === 'ghost' && {borderWidth: 1.5, borderColor: colors.primary},
      ]}>
      <Text style={[type.body, {color: fg, fontWeight: '700'}]}>{label}</Text>
    </Pressable>
  );
}

export function Title({children}: {children: React.ReactNode}) {
  const {colors} = useTheme();
  return <Text style={[type.title, {color: colors.text}]}>{children}</Text>;
}
export function Body({children, muted}: {children: React.ReactNode; muted?: boolean}) {
  const {colors} = useTheme();
  return <Text style={[type.body, {color: muted ? colors.textMuted : colors.text}]}>{children}</Text>;
}

export function EmptyState({title, body}: {title: string; body: string}) {
  const {colors} = useTheme();
  return (
    <View style={styles.empty}>
      <Text style={[type.heading, {color: colors.text, textAlign: 'center'}]}>{title}</Text>
      <Text style={[type.body, {color: colors.textMuted, textAlign: 'center'}]}>{body}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderRadius: radius.lg,
    padding: spacing.md,
    borderWidth: StyleSheet.hairlineWidth,
    shadowOpacity: 0.08,
    shadowRadius: 12,
    shadowOffset: {width: 0, height: 4},
    elevation: 3,
    gap: spacing.sm,
  },
  btn: {
    minHeight: MIN_TOUCH,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  empty: {padding: spacing.xl, gap: spacing.sm, alignItems: 'center'},
});

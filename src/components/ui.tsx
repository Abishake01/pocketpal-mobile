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
  header: {flexDirection: 'row', alignItems: 'flex-end', paddingHorizontal: spacing.md, paddingBottom: spacing.md},
  tile: {borderRadius: radius.lg, padding: spacing.md, borderWidth: StyleSheet.hairlineWidth, gap: 4, minHeight: 124, shadowOpacity: 0.07, shadowRadius: 10, shadowOffset: {width: 0, height: 3}, elevation: 2},
  tileIcon: {width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center', marginBottom: 4},
});

// ---------------------------------------------------------------- layout & feedback components
import {ActivityIndicator, Modal, ScrollView, TextInput, KeyboardAvoidingView, Platform, RefreshControl} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {Icon, IconName} from './Icon';

/** Screen scaffold: safe-area top padding, a large title, scrolling content and optional pull-to-refresh. */
export function Screen({title, subtitle, right, children, onRefresh, refreshing, scroll = true}: {title: string; subtitle?: string; right?: React.ReactNode; children: React.ReactNode; onRefresh?: () => void; refreshing?: boolean; scroll?: boolean}) {
  const {colors} = useTheme();
  const insets = useSafeAreaInsets();
  const header = (
    <View style={[styles.header, {paddingTop: insets.top + spacing.md}]}>
      <View style={{flex: 1}}>
        <Text style={[type.title, {color: colors.text}]} accessibilityRole="header">{title}</Text>
        {subtitle ? <Text style={[type.body, {color: colors.textMuted, marginTop: 2}]}>{subtitle}</Text> : null}
      </View>
      {right}
    </View>
  );
  if (!scroll) return <View style={{flex: 1, backgroundColor: colors.bg}}>{header}{children}</View>;
  return (
    <ScrollView style={{backgroundColor: colors.bg}} contentContainerStyle={{paddingBottom: spacing.xl * 2}} keyboardShouldPersistTaps="handled"
      refreshControl={onRefresh ? <RefreshControl refreshing={!!refreshing} onRefresh={onRefresh} tintColor={colors.primary} /> : undefined}>
      {header}
      <View style={{paddingHorizontal: spacing.md, gap: spacing.md}}>{children}</View>
    </ScrollView>
  );
}

export function SectionTitle({children, action}: {children: React.ReactNode; action?: React.ReactNode}) {
  const {colors} = useTheme();
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: spacing.sm}}>
      <Text style={[type.heading, {color: colors.text}]} accessibilityRole="header">{children}</Text>
      {action}
    </View>
  );
}

/** A compact metric: icon, big value, caption. */
export function StatTile({icon, label, value, hint, tint, onPress}: {icon: IconName; label: string; value: string; hint?: string; tint?: string; onPress?: () => void}) {
  const {colors} = useTheme();
  const c = tint ?? colors.primary;
  const body = (
    <View style={[styles.tile, {backgroundColor: colors.surface, borderColor: colors.border, shadowColor: colors.shadow}]}>
      <View style={[styles.tileIcon, {backgroundColor: colors.surfaceAlt}]}><Icon name={icon} size={20} color={c} /></View>
      <Text style={[type.caption, {color: colors.textMuted}]}>{label}</Text>
      <Text style={[type.heading, {color: colors.text}]} numberOfLines={1} adjustsFontSizeToFit>{value}</Text>
      {hint ? <Text style={[type.caption, {color: colors.textMuted}]} numberOfLines={2}>{hint}</Text> : null}
    </View>
  );
  return onPress ? <Pressable accessibilityRole="button" accessibilityLabel={`${label}: ${value}`} onPress={onPress} style={{flex: 1}}>{body}</Pressable> : <View style={{flex: 1}}>{body}</View>;
}

export function LoadingState({label = 'Loading…'}: {label?: string}) {
  const {colors} = useTheme();
  return <View style={{padding: spacing.xl, alignItems: 'center', gap: spacing.sm}} accessibilityLiveRegion="polite"><ActivityIndicator color={colors.primary} /><Text style={[type.caption, {color: colors.textMuted}]}>{label}</Text></View>;
}

export function ErrorState({message, onRetry}: {message: string; onRetry?: () => void}) {
  const {colors} = useTheme();
  return (
    <Card style={{alignItems: 'center'}}>
      <Text style={[type.heading, {color: colors.danger}]}>Something went wrong</Text>
      <Text style={[type.body, {color: colors.textMuted, textAlign: 'center'}]}>{message}</Text>
      {onRetry ? <Button label="Try again" variant="ghost" onPress={onRetry} /> : null}
    </Card>
  );
}

/** Notice card for a missing permission: says why it is needed, what happens without it, and offers the action. */
export function PermissionCard({icon, title, why, without, action, onAction, secondary, onSecondary}: {icon: IconName; title: string; why: string; without: string; action: string; onAction: () => void; secondary?: string; onSecondary?: () => void}) {
  const {colors} = useTheme();
  return (
    <Card style={{borderColor: colors.warning, borderWidth: 1.5}}>
      <View style={{flexDirection: 'row', gap: spacing.sm, alignItems: 'center'}}><Icon name={icon} size={22} color={colors.warning} /><Text style={[type.heading, {color: colors.text, flex: 1}]}>{title}</Text></View>
      <Text style={[type.body, {color: colors.text}]}>{why}</Text>
      <Text style={[type.caption, {color: colors.textMuted}]}>{without}</Text>
      <View style={{flexDirection: 'row', gap: spacing.sm, flexWrap: 'wrap'}}>
        <Button label={action} onPress={onAction} />
        {secondary && onSecondary ? <Button label={secondary} variant="ghost" onPress={onSecondary} /> : null}
      </View>
    </Card>
  );
}

/** Bottom sheet modal that avoids the keyboard. */
export function Sheet({visible, title, onClose, children}: {visible: boolean; title: string; onClose: () => void; children: React.ReactNode}) {
  const {colors} = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <Modal visible={visible} animationType="slide" transparent onRequestClose={onClose}>
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{flex: 1, justifyContent: 'flex-end', backgroundColor: 'rgba(0,0,0,0.45)'}}>
        <Pressable style={{flex: 1}} onPress={onClose} accessibilityLabel="Close" />
        <View style={{backgroundColor: colors.bg, borderTopLeftRadius: radius.lg, borderTopRightRadius: radius.lg, maxHeight: '92%', paddingBottom: insets.bottom}}>
          <View style={{flexDirection: 'row', alignItems: 'center', padding: spacing.md, paddingBottom: spacing.sm}}>
            <Text style={[type.heading, {color: colors.text, flex: 1}]} accessibilityRole="header">{title}</Text>
            <Pressable accessibilityRole="button" accessibilityLabel="Close" onPress={onClose} style={{width: 44, height: 44, alignItems: 'center', justifyContent: 'center'}}><Icon name="x" size={22} color={colors.textMuted} /></Pressable>
          </View>
          <ScrollView contentContainerStyle={{padding: spacing.md, paddingTop: 0, gap: spacing.md}} keyboardShouldPersistTaps="handled">{children}</ScrollView>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

export function TextField({label, value, onChangeText, placeholder, multiline, maxLength}: {label: string; value: string; onChangeText: (t: string) => void; placeholder?: string; multiline?: boolean; maxLength?: number}) {
  const {colors} = useTheme();
  return (
    <View style={{gap: 6}}>
      <Text style={[type.caption, {color: colors.textMuted}]}>{label}</Text>
      <TextInput accessibilityLabel={label} value={value} onChangeText={onChangeText} placeholder={placeholder} placeholderTextColor={colors.textMuted} multiline={multiline} maxLength={maxLength}
        style={{minHeight: MIN_TOUCH, borderRadius: radius.md, borderWidth: 1, borderColor: colors.border, backgroundColor: colors.surface, color: colors.text, paddingHorizontal: spacing.md, paddingVertical: 10, fontSize: 16, textAlignVertical: multiline ? 'top' : 'center'}} />
    </View>
  );
}

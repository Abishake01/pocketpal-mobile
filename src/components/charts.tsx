import React, {useEffect, useRef} from 'react';
import {Animated, Easing, Text, View} from 'react-native';
import Svg, {Circle, G, Line, Rect, Text as SvgText} from 'react-native-svg';
import {useTheme} from '../theme/ThemeProvider';
import {usePrefs} from '../store/preferences';
import {type} from '../theme/tokens';

const AnimatedCircle = Animated.createAnimatedComponent(Circle);

/** Circular progress (0..1). Animates unless reduced motion is on. */
export function ProgressRing({value, size = 112, stroke = 12, color, label, sub}: {value: number; size?: number; stroke?: number; color?: string; label: string; sub?: string}) {
  const {colors} = useTheme();
  const reduced = usePrefs(s => s.reducedMotion);
  const v = Math.max(0, Math.min(1, value));
  const r = (size - stroke) / 2, c = 2 * Math.PI * r;
  const anim = useRef(new Animated.Value(reduced ? v : 0)).current;
  useEffect(() => {
    if (reduced) { anim.setValue(v); return; }
    Animated.timing(anim, {toValue: v, duration: 700, easing: Easing.out(Easing.cubic), useNativeDriver: false}).start();
  }, [v, reduced, anim]);
  return (
    <View style={{width: size, height: size, alignItems: 'center', justifyContent: 'center'}} accessible accessibilityLabel={`${label}${sub ? `, ${sub}` : ''}`}>
      <Svg width={size} height={size} style={{position: 'absolute', transform: [{rotate: '-90deg'}]}}>
        <Circle cx={size / 2} cy={size / 2} r={r} stroke={colors.surfaceAlt} strokeWidth={stroke} fill="none" />
        <AnimatedCircle cx={size / 2} cy={size / 2} r={r} stroke={color ?? colors.primary} strokeWidth={stroke} fill="none" strokeLinecap="round"
          strokeDasharray={`${c} ${c}`} strokeDashoffset={anim.interpolate({inputRange: [0, 1], outputRange: [c, 0]})} />
      </Svg>
      <Text style={[type.heading, {color: colors.text}]}>{label}</Text>
      {sub ? <Text style={[type.caption, {color: colors.textMuted}]}>{sub}</Text> : null}
    </View>
  );
}

export interface Bar { label: string; value: number; highlight?: boolean }

/** Vertical bar chart with value labels and an optional goal line. Values are in any unit; [format] renders the label above a bar. */
export function BarChart({bars, height = 140, format, goal}: {bars: Bar[]; height?: number; format: (v: number) => string; goal?: number}) {
  const {colors} = useTheme();
  const [w, setW] = React.useState(300);
  const max = Math.max(1, goal ?? 0, ...bars.map(b => b.value));
  const top = 18, bottom = 20, ch = height - top - bottom, bw = Math.min(34, (w / bars.length) * 0.58), gap = w / bars.length;
  return (
    <View onLayout={e => setW(e.nativeEvent.layout.width)} accessible accessibilityLabel={bars.map(b => `${b.label}: ${format(b.value)}`).join(', ')}>
      <Svg width={w} height={height}>
        {goal ? <Line x1={0} x2={w} y1={top + ch - (goal / max) * ch} y2={top + ch - (goal / max) * ch} stroke={colors.success} strokeDasharray="4 4" strokeWidth={1.5} /> : null}
        {bars.map((b, i) => {
          const h = Math.max(b.value > 0 ? 3 : 0, (b.value / max) * ch), x = i * gap + (gap - bw) / 2;
          return (
            <G key={i}>
              <Rect x={x} y={top + ch - h} width={bw} height={h} rx={8} fill={b.highlight ? colors.primary : colors.surfaceAlt} />
              {b.value > 0 ? <SvgText x={x + bw / 2} y={top + ch - h - 5} fontSize={10} fontWeight="600" fill={colors.textMuted} textAnchor="middle">{format(b.value)}</SvgText> : null}
              <SvgText x={x + bw / 2} y={height - 5} fontSize={11} fill={b.highlight ? colors.text : colors.textMuted} textAnchor="middle">{b.label}</SvgText>
            </G>
          );
        })}
      </Svg>
    </View>
  );
}

/** Horizontal bar with a label and a value (e.g. most-used apps). */
export function HBar({label, valueLabel, ratio}: {label: string; valueLabel: string; ratio: number}) {
  const {colors} = useTheme();
  return (
    <View style={{gap: 4}} accessible accessibilityLabel={`${label}, ${valueLabel}`}>
      <View style={{flexDirection: 'row', justifyContent: 'space-between'}}>
        <Text numberOfLines={1} style={[type.caption, {color: colors.text, flex: 1, marginRight: 8}]}>{label}</Text>
        <Text style={[type.caption, {color: colors.textMuted}]}>{valueLabel}</Text>
      </View>
      <View style={{height: 8, borderRadius: 4, backgroundColor: colors.surfaceAlt}}>
        <View style={{height: 8, borderRadius: 4, width: `${Math.max(2, Math.min(100, ratio * 100))}%`, backgroundColor: colors.primary}} />
      </View>
    </View>
  );
}

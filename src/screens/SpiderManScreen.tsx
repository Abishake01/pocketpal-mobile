import React, {useEffect, useRef, useState} from 'react';
import {ScrollView, StyleSheet, Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card} from '../components/ui';
import {Chips, Stepper, ToggleRow} from '../components/controls';
import {CompanionPreview, PreviewHandle} from '../components/CompanionPreview';
import {DisplayMode, MovementPrefs, usePrefs} from '../store/preferences';
import {CharacterReport, PocketPal} from '../native/PocketPalNative';
import {buildOverlayConfig} from '../native/overlayConfig';
import {spacing, type} from '../theme/tokens';

const MODES: {value: DisplayMode; label: string}[] = [
  {value: 'floating', label: 'Floating'}, {value: 'hanging', label: 'Hanging'}, {value: 'wall_crawler', label: 'Wall crawler'},
  {value: 'web_swing', label: 'Web swing'}, {value: 'free_roaming', label: 'Free roaming'}, {value: 'sleep', label: 'Sleep'},
];
const FREQ: {value: MovementPrefs['frequency']; label: string}[] = [
  {value: 'calm', label: 'Calm · 3–5 min'}, {value: 'normal', label: 'Normal · 60–120 s'}, {value: 'active', label: 'Active · 15–30 s'}, {value: 'manual', label: 'Manual'},
];
const WEB_COLORS = [{value: 0xfff2f4f8 | 0, label: 'White'}, {value: 0xff4ba3e3 | 0, label: 'Blue'}, {value: 0xffd8323a | 0, label: 'Red'}, {value: 0xffffd166 | 0, label: 'Gold'}, {value: 0xff7bd389 | 0, label: 'Green'}];
const ANIMS: [string, string][] = [
  ['walk', 'Walk'], ['hi', 'Say hi'], ['swing', 'Swing'], ['hang', 'Hang'], ['crawl', 'Crawl'], ['jump', 'Jump'], ['wave', 'Wave'], ['sit', 'Sit'], ['sleep', 'Sleep'],
  ['drink', 'Drink'], ['stretch', 'Stretch'], ['tired', 'Tired'], ['think', 'Think'], ['celebrate', 'Celebrate'], ['happy', 'Happy'],
  ['cute', 'Cute'], ['wink', 'Wink'], ['laugh', 'Laugh'], ['surprised', 'Surprised'], ['sad', 'Sad'], ['angry', 'Angry'], ['scared', 'Scared'], ['dizzy', 'Dizzy'],
];

export default function SpiderManScreen() {
  const {colors} = useTheme();
  const prefs = usePrefs();
  const m = prefs.movement;
  const preview = useRef<PreviewHandle>(null);
  const [report, setReport] = useState<CharacterReport | null>(null);

  useEffect(() => {
    if (PocketPal.isAvailable) PocketPal.getCharacterReport('spiderman').then(setReport).catch(() => {});
  }, []);

  /** Persist locally, then push to the running overlay (if any) so changes apply live. */
  const apply = async (patch: Parameters<typeof prefs.set>[0]) => {
    usePrefs.getState().set(patch);
    if (PocketPal.isAvailable && usePrefs.getState().overlayEnabled) {
      try { await PocketPal.updateOverlay(buildOverlayConfig(usePrefs.getState())); } catch {}
    }
  };
  const setMove = (p: Partial<MovementPrefs>) => apply({movement: p});

  return (
    <ScrollView style={{backgroundColor: colors.bg}} contentContainerStyle={styles.pad}>
      <Card>
        <Text style={[type.heading, {color: colors.text}]}>Live preview</Text>
        <CompanionPreview ref={preview} style={styles.preview} characterId="spiderman" movement={m} sizeDp={Math.min(prefs.characterSize, 96)} reducedMotion={prefs.reducedMotion} />
        <Body muted>Try each move here before turning the floating companion on. Tap Spider-Man to wave.</Body>
        <View style={styles.wrap}>
          {ANIMS.map(([id, label]) => (<View key={id}><Button label={label} variant="ghost" onPress={() => preview.current?.play(id)} /></View>))}
        </View>
      </Card>

      <Card>
        <Chips label="Display mode" options={MODES} value={prefs.displayMode} onChange={v => apply({displayMode: v})} />
        <Chips label="Autonomous movement" options={FREQ} value={m.frequency} onChange={v => setMove({frequency: v})} />
      </Card>

      <Card>
        <Stepper label="Size" value={prefs.characterSize} step={8} min={48} max={160} format={v => `${v} dp`} onChange={v => apply({characterSize: v})} />
        <Stepper label="Opacity" value={prefs.characterOpacity} step={0.1} min={0.2} max={1} format={v => `${Math.round(v * 100)}%`} onChange={v => apply({characterOpacity: v})} />
        <Stepper label="Movement speed" value={m.movementSpeed} step={0.1} min={0.3} max={2.5} format={v => `${v.toFixed(1)}×`} onChange={v => setMove({movementSpeed: v})} />
        <Stepper label="Swing speed" value={m.swingSpeed} step={0.1} min={0.4} max={2.5} format={v => `${v.toFixed(1)}×`} onChange={v => setMove({swingSpeed: v})} />
        <Stepper label="Web length" value={m.webLength} step={0.05} min={0.2} max={1} format={v => `${Math.round(v * 100)}%`} onChange={v => setMove({webLength: v})} />
        <Stepper label="Hanging depth" value={m.hangingDepth} step={0.05} min={0.1} max={0.6} format={v => `${Math.round(v * 100)}%`} onChange={v => setMove({hangingDepth: v})} />
        <Chips label="Web colour" options={WEB_COLORS} value={m.webColor} onChange={v => setMove({webColor: v})} />
      </Card>

      <Card>
        <ToggleRow label="Random animations" hint="Occasional waves, stretches and thinking poses." value={m.randomAnimations} onChange={v => setMove({randomAnimations: v})} />
        <ToggleRow label="Gesture movement" hint="Double-tap to swing, flick to jump or swing." value={m.gestureMovement} onChange={v => setMove({gestureMovement: v})} />
        <ToggleRow label="Reminder animations" hint="Swing in, hang or drink when a reminder appears." value={m.reminderAnimations} onChange={v => setMove({reminderAnimations: v})} />
        <ToggleRow label="Sound effects" hint="Saved, but no sound files are bundled yet." value={m.soundEffects} onChange={v => setMove({soundEffects: v})} />
        <ToggleRow label="Reduced motion" hint="No autonomous movement; poses change without travelling." value={prefs.reducedMotion} onChange={v => apply({reducedMotion: v})} />
      </Card>

      <Card>
        <Text style={[type.heading, {color: colors.text}]}>Animation assets</Text>
        {report ? (
          <>
            <Body>{report.proceduralCount} of {report.animationCount} animations are procedural placeholders; {report.fileAssetCount} use sprite files.</Body>
            {report.errors.map(e => (<Body key={e} muted>⚠ {e}</Body>))}
            {report.missing.length > 0 && <Body muted>{report.missing.length} missing entries (procedural fallback in use).</Body>}
          </>
        ) : (
          <Body muted>Asset report is available on Android.</Body>
        )}
        <Body muted>These are not production sprite animations. You can supply your own for personal use.</Body>
      </Card>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  pad: {padding: spacing.md, gap: spacing.md},
  preview: {height: 300, alignSelf: 'stretch'},
  wrap: {flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm},
});

import React, {useRef} from 'react';
import {Image, Pressable, ScrollView, Switch, Text, View} from 'react-native';
import {useTheme} from '../theme/ThemeProvider';
import {Body, Button, Card, SectionTitle, TextField} from '../components/ui';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {Chips, Stepper, ToggleRow} from '../components/controls';
import {CompanionPreview, PreviewHandle} from '../components/CompanionPreview';
import {Icon} from '../components/Icon';
import {CHARACTERS, CORE_CHARACTERS, MARVEL_HEROES, Capability} from '../characters/catalog';
import {PORTRAITS} from '../characters/portraits';
import {DisplayMode, MoveFrequency, usePrefs} from '../store/preferences';
import {PocketPal} from '../native/PocketPalNative';
import {applyOverlayConfig, setOverlay} from '../services/overlay';
import {usePermissions} from '../hooks';
import {radius, spacing, type} from '../theme/tokens';

const ANIMAL_MODES: {value: DisplayMode; label: string}[] = [{value: 'patrol', label: 'Walk & say hi'}, {value: 'floating', label: 'Stay put'}, {value: 'sleep', label: 'Sleep'}];
const HERO_MODES: {value: DisplayMode; label: string}[] = [
  {value: 'free_roaming', label: 'Free roaming'}, {value: 'patrol', label: 'Walk & say hi'}, {value: 'web_swing', label: 'Web swing'}, {value: 'wall_crawler', label: 'Wall crawler'},
  {value: 'hanging', label: 'Hanging'}, {value: 'floating', label: 'Stay put'}, {value: 'sleep', label: 'Sleep'},
];
const FREQ: {value: MoveFrequency; label: string}[] = [{value: 'calm', label: 'Calm'}, {value: 'normal', label: 'Normal'}, {value: 'active', label: 'Active'}, {value: 'manual', label: 'Only when I touch'}];
const WEB_COLORS = [{value: 0xfff2f4f8 | 0, label: 'White'}, {value: 0xff4ba3e3 | 0, label: 'Blue'}, {value: 0xffd8323a | 0, label: 'Red'}, {value: 0xffffd166 | 0, label: 'Gold'}, {value: 0xff7bd389 | 0, label: 'Green'}];
const TRY: [string, string][] = [['walk', 'Walk'], ['hi', 'Say hi'], ['jump', 'Jump'], ['wave', 'Wave'], ['sit', 'Sit'], ['sleep', 'Sleep'], ['drink', 'Drink'], ['stretch', 'Stretch'], ['celebrate', 'Celebrate'],
  ['smile', 'Smile'], ['cute', 'Cute'], ['wink', 'Wink'], ['laugh', 'Laugh'], ['surprised', 'Surprised'], ['sad', 'Sad'], ['angry', 'Angry'], ['scared', 'Scared'], ['dizzy', 'Dizzy']];
const HERO_TRY: [string, string][] = [['swing', 'Web swing'], ['hang', 'Hang'], ['crawl', 'Wall crawl']];
/** Power buttons per capability (ids are the engine's demo names). */
const POWER_TRY: [Capability, string, string][] = [
  ['CAN_FLY', 'fly', 'Fly'], ['CAN_WALK', 'land', 'Superhero landing'], ['CAN_SHOOT', 'shoot', 'Shoot'], ['CAN_THROW', 'throw', 'Throw'], ['CAN_FIGHT', 'fight', 'Fight'],
  ['CAN_SMASH', 'smash', 'Smash'], ['CAN_CAST', 'cast', 'Cast a portal'], ['CAN_SHRINK', 'shrink', 'Shrink'], ['CAN_FIGHT', 'flip', 'Flip'],
];
const MARVEL_MODES: {value: DisplayMode; label: string}[] = [{value: 'free_roaming', label: 'Free roaming + powers'}, {value: 'patrol', label: 'Walk & say hi'}, {value: 'floating', label: 'Stay put'}, {value: 'sleep', label: 'Sleep'}];

function Picker({items, activeId, onSelect}: {items: typeof CHARACTERS; activeId: string; onSelect: (id: string) => void}) {
  const {colors} = useTheme();
  return (
    <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{gap: spacing.sm, paddingVertical: 4}}>
      {items.map(c => {
        const on = c.id === activeId;
        return (
          <Pressable key={c.id} accessibilityRole="button" accessibilityLabel={`${c.name}${on ? ', selected' : ''}`} accessibilityState={{selected: on}} onPress={() => onSelect(c.id)}
            style={{width: 96, alignItems: 'center', padding: spacing.sm, borderRadius: radius.lg, backgroundColor: colors.surface, borderWidth: on ? 2.5 : 1, borderColor: on ? colors.primary : colors.border}}>
            <Image source={PORTRAITS[c.id]} style={{width: 72, height: 72}} resizeMode="contain" />
            <Text numberOfLines={1} style={[type.caption, {color: colors.text, marginTop: 2, fontWeight: on ? '700' : '500'}]}>{c.name}</Text>
            {on ? <View style={{position: 'absolute', top: 6, right: 6}}><Icon name="check" size={16} color={colors.primary} strokeWidth={3} /></View> : null}
          </Pressable>
        );
      })}
    </ScrollView>
  );
}

export default function CompanionsScreen() {
  const {colors} = useTheme();
  const insets = useSafeAreaInsets();
  const prefs = usePrefs();
  const preview = useRef<PreviewHandle>(null);
  const {status, refresh} = usePermissions();
  const character = CHARACTERS.find(c => c.id === prefs.activeCharacterId) ?? CHARACTERS[0];
  const swings = character.capabilities.includes('CAN_SWING');
  const marvel = character.group === 'marvel';
  const modes = marvel ? MARVEL_MODES : swings ? HERO_MODES : ANIMAL_MODES;
  const mode: DisplayMode = modes.some(m => m.value === prefs.displayMode) ? prefs.displayMode : swings || marvel ? 'free_roaming' : 'patrol';
  const m = prefs.movement;

  const apply = async (patch: Parameters<typeof prefs.set>[0]) => { usePrefs.getState().set(patch); await applyOverlayConfig(); };

  const select = async (id: string) => {
    const c = CHARACTERS.find(x => x.id === id)!;
    const s = c.capabilities.includes('CAN_SWING');
    // The web-slinger roams; the animals patrol the bottom of the screen, walking and saying hi.
    await apply({activeCharacterId: id, displayMode: s || c.group === 'marvel' ? 'free_roaming' : 'patrol'});
  };

  const powerList: [string, string][] = marvel ? [['power', '★ Signature move'], ...(character.id === 'thor' ? [['storm', 'Lightning storm'] as [string, string]] : []),
    ...POWER_TRY.filter(([cap]) => character.capabilities.includes(cap)).map(([, id, label]) => [id, label] as [string, string])] : [];
  const tryList = [...powerList, ...TRY, ...(swings ? HERO_TRY : [])];

  return (
    <View style={{flex: 1, backgroundColor: colors.bg}}>
      {/* The live stage stays pinned at the top so every animation you try is visible while you scroll the rest. */}
      <View style={{paddingTop: insets.top + spacing.xs, paddingHorizontal: spacing.md, paddingBottom: spacing.sm}}>
      <Card style={{backgroundColor: colors.hero, padding: 0, overflow: 'hidden'}}>
          <CompanionPreview ref={preview} style={{height: 220}} characterId={character.id} movement={m} sizeDp={Math.min(prefs.characterSize, 88)} reducedMotion={prefs.reducedMotion}
            mode={mode === 'bubble' ? 'floating' : mode} frequency={m.frequency} gestures={m.gestureMovement} />
          <View style={{padding: spacing.md, flexDirection: 'row', alignItems: 'center', gap: spacing.sm}}>
            <View style={{flex: 1}}>
              <Text style={[type.heading, {color: colors.heroText}]}>{character.name}</Text>
              <Text style={[type.caption, {color: colors.heroText, opacity: 0.8}]}>{character.blurb}</Text>
            </View>
            <View style={{alignItems: 'center'}}>
              <Switch accessibilityLabel="Show this companion on my screen" value={!!status?.overlayRunning} disabled={!PocketPal.isAvailable} onValueChange={async on => { await setOverlay(on); refresh(); }} />
              <Text style={[type.caption, {color: colors.heroText}]}>On screen</Text>
            </View>
          </View>
        </Card>
      </View>
      <ScrollView contentContainerStyle={{paddingHorizontal: spacing.md, paddingBottom: spacing.xl * 2, gap: spacing.md}} keyboardShouldPersistTaps="handled">
      <Picker items={CORE_CHARACTERS} activeId={character.id} onSelect={select} />

      <SectionTitle>Marvel heroes</SectionTitle>
      <Picker items={MARVEL_HEROES} activeId={character.id} onSelect={select} />
      {marvel ? (
        <Card>
          <Text style={[type.heading, {color: colors.text}]}>{character.name}'s power</Text>
          <Body muted>{character.power}</Body>
          <Body muted>Every Marvel hero comes down from the sky with a superhero landing. Pick one and they appear on your screen.</Body>
        </Card>
      ) : null}
      <Text style={[type.caption, {color: colors.textMuted ?? colors.text, opacity: 0.7}]}>Marvel characters are drawn as original personal-use art; names and likenesses belong to their owners.</Text>

      <SectionTitle>Try an animation</SectionTitle>
      <View style={{flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm}}>
        {tryList.map(([id, label]) => (
          <Pressable key={id} accessibilityRole="button" accessibilityLabel={`Play ${label}`} onPress={() => preview.current?.play(id)}
            style={{minHeight: 40, paddingHorizontal: spacing.md, borderRadius: radius.pill, backgroundColor: colors.surfaceAlt, alignItems: 'center', justifyContent: 'center'}}>
            <Text style={[type.caption, {color: colors.text}]}>{label}</Text>
          </Pressable>
        ))}
      </View>

      <SectionTitle>Make it yours</SectionTitle>
      <Card>
        <TextField label="Companion name" value={prefs.companionName} onChangeText={t => usePrefs.getState().set({companionName: t.slice(0, 20)})} placeholder="Pal" maxLength={20} />
        <Chips label="What should they do?" options={modes} value={mode} onChange={v => apply({displayMode: v})} />
        <Chips label="How often do they move on their own?" options={FREQ} value={m.frequency} onChange={v => apply({movement: {frequency: v}})} />
      </Card>
      <Card>
        <Stepper label="Size" value={prefs.characterSize} step={8} min={48} max={160} format={v => `${v} dp`} onChange={v => apply({characterSize: v})} />
        <Stepper label="Transparency" value={prefs.characterOpacity} step={0.1} min={0.2} max={1} format={v => `${Math.round(v * 100)}%`} onChange={v => apply({characterOpacity: v})} />
        <Stepper label="Walking speed" value={m.movementSpeed} step={0.1} min={0.3} max={2.5} format={v => `${v.toFixed(1)}×`} onChange={v => apply({movement: {movementSpeed: v}})} />
        {swings ? (
          <>
            <Stepper label="Swing speed" value={m.swingSpeed} step={0.1} min={0.4} max={2.5} format={v => `${v.toFixed(1)}×`} onChange={v => apply({movement: {swingSpeed: v}})} />
            <Stepper label="Web length" value={m.webLength} step={0.05} min={0.2} max={1} format={v => `${Math.round(v * 100)}%`} onChange={v => apply({movement: {webLength: v}})} />
            <Stepper label="Hanging depth" value={m.hangingDepth} step={0.05} min={0.1} max={0.6} format={v => `${Math.round(v * 100)}%`} onChange={v => apply({movement: {hangingDepth: v}})} />
            <Chips label="Web colour" options={WEB_COLORS} value={m.webColor} onChange={v => apply({movement: {webColor: v}})} />
          </>
        ) : null}
      </Card>
      <Card>
        <ToggleRow label="Random animations" hint="Waves, stretches and expressions now and then." value={m.randomAnimations} onChange={v => apply({movement: {randomAnimations: v}})} />
        <ToggleRow label="Touch reactions & flicks" hint="Double-tap, flick to jump or swing, tap for stars and tickles." value={m.gestureMovement} onChange={v => apply({movement: {gestureMovement: v}})} />
        <ToggleRow label="Act out reminders" hint="Swing in, drink or hang when a reminder appears." value={m.reminderAnimations} onChange={v => apply({movement: {reminderAnimations: v}})} />
        <ToggleRow label="Reduced motion" hint="No wandering; poses change without travelling." value={prefs.reducedMotion} onChange={v => apply({reducedMotion: v})} />
      </Card>
      <Body muted>Changes apply to the floating companion right away.</Body>
      <Button label="Reset this look" variant="ghost" onPress={() => apply({characterSize: 96, characterOpacity: 1, movement: {frequency: 'normal', movementSpeed: 1, swingSpeed: 1, webLength: 0.55, hangingDepth: 0.25}})} />
      </ScrollView>
    </View>
  );
}

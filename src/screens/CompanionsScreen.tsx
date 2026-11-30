import React from 'react';
import {FlatList, Pressable, StyleSheet, Text, View} from 'react-native';
import {useNavigation} from '@react-navigation/native';
import {useTheme} from '../theme/ThemeProvider';
import {Button, Card} from '../components/ui';
import {CHARACTERS, hasMovement} from '../characters/catalog';
import {DisplayMode, usePrefs} from '../store/preferences';
import {PocketPal} from '../native/PocketPalNative';
import {buildOverlayConfig} from '../native/overlayConfig';
import {spacing, type} from '../theme/tokens';

export default function CompanionsScreen() {
  const {colors} = useTheme();
  const nav = useNavigation<any>();
  const active = usePrefs(s => s.activeCharacterId);

  const select = async (id: string) => {
    const c = CHARACTERS.find(x => x.id === id)!;
    const s = usePrefs.getState();
    // Movement characters need a movement-capable mode; legacy characters keep the original bubble mode.
    // The web-slinger roams (swings, crawls, hangs); the animals patrol the bottom of the screen, walking and saying hi.
    const swings = c.capabilities.includes('CAN_SWING');
    const animalModes: DisplayMode[] = ['patrol', 'floating', 'sleep'];
    const mode: DisplayMode = swings
      ? ['bubble', 'hanging', 'walking', 'patrol'].includes(s.displayMode) ? 'free_roaming' : s.displayMode
      : animalModes.includes(s.displayMode) ? s.displayMode : 'patrol';
    void hasMovement;
    usePrefs.getState().set({activeCharacterId: id, displayMode: mode});
    if (PocketPal.isAvailable && usePrefs.getState().overlayEnabled) {
      try { await PocketPal.updateOverlay(buildOverlayConfig(usePrefs.getState())); } catch {}
    }
  };

  return (
    <FlatList
      style={{backgroundColor: colors.bg}}
      contentContainerStyle={styles.pad}
      data={CHARACTERS}
      keyExtractor={c => c.id}
      renderItem={({item}) => {
        const on = item.id === active;
        return (
          <Pressable accessibilityRole="button" accessibilityState={{selected: on}} onPress={() => select(item.id)}>
            <Card style={on ? {borderColor: colors.primary, borderWidth: 2} : undefined}>
              <View style={styles.row}>
                <Text style={{fontSize: 44}}>{item.emoji}</Text>
                <View style={{flex: 1}}>
                  <Text style={[type.heading, {color: colors.text}]}>{item.name}{on ? '  ✓' : ''}</Text>
                  <Text style={[type.caption, {color: colors.textMuted}]}>{item.blurb}</Text>
                </View>
              </View>
              {item.id === 'spiderman' && <Button label="Customize & preview" variant="ghost" onPress={() => nav.navigate('SpiderMan')} />}
            </Card>
          </Pressable>
        );
      }}
    />
  );
}

const styles = StyleSheet.create({pad: {padding: spacing.md, gap: spacing.md}, row: {flexDirection: 'row', alignItems: 'center', gap: spacing.md}});

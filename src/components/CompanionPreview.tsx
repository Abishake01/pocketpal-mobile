import React, {forwardRef, useImperativeHandle, useRef} from 'react';
import {findNodeHandle, Platform, requireNativeComponent, StyleProp, Text, UIManager, View, ViewStyle} from 'react-native';
import type {MovementPrefs} from '../store/preferences';

interface NativeProps {
  style?: StyleProp<ViewStyle>;
  characterId: string;
  sizeDp?: number;
  webColor?: number;
  movementSpeed?: number;
  swingSpeed?: number;
  webLength?: number;
  hangingDepth?: number;
  reducedMotion?: boolean;
  mode?: string;
  frequency?: string;
  gestures?: boolean;
}

const Native = Platform.OS === 'android' ? requireNativeComponent<NativeProps>('PocketPalCompanionPreview') : null;

export interface PreviewHandle {
  play(name: string): void;
  tap(): void;
}

interface Props {
  characterId: string;
  movement: MovementPrefs;
  sizeDp: number;
  reducedMotion: boolean;
  /** patrol (walks the bottom saying hi), floating, free_roaming, ... */
  mode?: string;
  frequency?: string;
  gestures?: boolean;
  style?: StyleProp<ViewStyle>;
}

/** Live preview driven by the same native simulation + renderer as the floating overlay. */
export const CompanionPreview = forwardRef<PreviewHandle, Props>(({characterId, movement, sizeDp, reducedMotion, mode, frequency, gestures, style}, ref) => {
  const inner = useRef<any>(null);
  const dispatch = (cmd: string, args: any[] = []) => {
    const tag = findNodeHandle(inner.current);
    // String command names are supported by the legacy-view interop layer; the typings only declare numeric ids.
    if (tag != null) (UIManager as any).dispatchViewManagerCommand(tag, cmd, args);
  };
  useImperativeHandle(ref, () => ({play: n => dispatch('play', [n]), tap: () => dispatch('tap')}));
  if (!Native) {
    return (
      <View style={[{alignItems: 'center', justifyContent: 'center'}, style]}>
        <Text>Live preview is only available on Android.</Text>
      </View>
    );
  }
  return (
    <Native
      ref={inner}
      style={style}
      characterId={characterId}
      sizeDp={sizeDp}
      webColor={movement.webColor}
      movementSpeed={movement.movementSpeed}
      swingSpeed={movement.swingSpeed}
      webLength={movement.webLength}
      hangingDepth={movement.hangingDepth}
      reducedMotion={reducedMotion}
      mode={mode}
      frequency={frequency}
      gestures={gestures}
    />
  );
});

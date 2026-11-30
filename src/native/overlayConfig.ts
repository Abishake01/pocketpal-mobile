import type {OverlayConfig} from './PocketPalNative';
import type {Prefs} from '../store/preferences';

/** Single place that turns stored preferences into the config the native overlay consumes. */
export function buildOverlayConfig(p: Prefs): OverlayConfig {
  return {
    characterId: p.activeCharacterId,
    sizeDp: p.characterSize,
    opacity: p.characterOpacity,
    displayMode: p.displayMode,
    snapToEdge: p.snapToEdge,
    reducedMotion: p.reducedMotion,
    batterySaver: p.batterySaver,
    ...p.movement,
  };
}

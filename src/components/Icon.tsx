import React from 'react';
import Svg, {Circle, Path} from 'react-native-svg';

export type IconName = 'home' | 'smile' | 'bell' | 'chart' | 'sliders' | 'plus' | 'drop' | 'clock' | 'check' | 'target' | 'coffee' | 'send' | 'trash' | 'chevron' | 'phone' | 'x' | 'moon' | 'shield';

/** Simple 24x24 line icons (no icon font, so nothing can render as a missing-glyph box). */
export function Icon({name, size = 24, color = '#000', strokeWidth = 2}: {name: IconName; size?: number; color?: string; strokeWidth?: number}) {
  const p = {stroke: color, strokeWidth, fill: 'none', strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const};
  return (
    <Svg width={size} height={size} viewBox="0 0 24 24" accessibilityElementsHidden importantForAccessibility="no">
      {name === 'home' && <Path {...p} d="M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z" />}
      {name === 'smile' && (<><Circle {...p} cx="12" cy="12" r="9" /><Path {...p} d="M8 14.5s1.4 2 4 2 4-2 4-2" /><Path {...p} d="M9 9.5h.01M15 9.5h.01" strokeWidth={strokeWidth + 1} /></>)}
      {name === 'bell' && <Path {...p} d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0" />}
      {name === 'chart' && <Path {...p} d="M5 20v-8M12 20V5M19 20v-5" />}
      {name === 'sliders' && (<><Path {...p} d="M4 7h9M17 7h3M4 12h3M11 12h9M4 17h11M19 17h1" /><Circle {...p} cx="15" cy="7" r="2" /><Circle {...p} cx="9" cy="12" r="2" /><Circle {...p} cx="17" cy="17" r="2" /></>)}
      {name === 'plus' && <Path {...p} d="M12 5v14M5 12h14" />}
      {name === 'drop' && <Path {...p} d="M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z" />}
      {name === 'clock' && (<><Circle {...p} cx="12" cy="12" r="9" /><Path {...p} d="M12 7v5l3 2" /></>)}
      {name === 'check' && <Path {...p} d="M5 12.5l5 5 9-10" />}
      {name === 'target' && (<><Circle {...p} cx="12" cy="12" r="9" /><Circle {...p} cx="12" cy="12" r="5" /><Circle {...p} cx="12" cy="12" r="1" /></>)}
      {name === 'coffee' && <Path {...p} d="M4 9h12v5a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4zM16 11h2a2 2 0 0 1 0 4h-2M8 3v2M12 3v2" />}
      {name === 'send' && <Path {...p} d="M21 3L3 10.5l7 3 3 7z" />}
      {name === 'trash' && <Path {...p} d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" />}
      {name === 'chevron' && <Path {...p} d="M9 6l6 6-6 6" />}
      {name === 'phone' && (<><Path {...p} d="M8 3h8a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z" /><Path {...p} d="M11 18h2" /></>)}
      {name === 'x' && <Path {...p} d="M6 6l12 12M18 6L6 18" />}
      {name === 'moon' && <Path {...p} d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z" />}
      {name === 'shield' && <Path {...p} d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z" />}
    </Svg>
  );
}

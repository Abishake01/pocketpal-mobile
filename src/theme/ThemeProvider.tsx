import React, {createContext, useContext, useMemo} from 'react';
import {useColorScheme} from 'react-native';
import {palettes, Palette, ThemeName} from './tokens';
import {usePrefs} from '../store/preferences';

interface ThemeCtx {
  name: ThemeName;
  colors: Palette;
}
const Ctx = createContext<ThemeCtx>({name: 'light', colors: palettes.light});

export function ThemeProvider({children}: {children: React.ReactNode}) {
  const system = useColorScheme();
  const pref = usePrefs(s => s.theme);
  const name: ThemeName = pref === 'system' ? (system === 'dark' ? 'dark' : 'light') : pref;
  const value = useMemo(() => ({name, colors: palettes[name]}), [name]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export const useTheme = () => useContext(Ctx);

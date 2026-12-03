export type ThemeName = 'light' | 'dark';

export interface Palette {
  bg: string;
  surface: string;
  surfaceAlt: string;
  text: string;
  textMuted: string;
  primary: string;
  primaryText: string;
  accent: string;
  success: string;
  warning: string;
  danger: string;
  border: string;
  shadow: string;
  hero: string;
  heroText: string;
}

export const palettes: Record<ThemeName, Palette> = {
  light: {
    bg: '#F2F9FF',
    surface: '#FFFFFF',
    surfaceAlt: '#E3F2FD',
    text: '#12263A',
    textMuted: '#5B7083',
    primary: '#4BA3E3',
    primaryText: '#FFFFFF',
    accent: '#FFB4A2',
    success: '#4CC38A',
    warning: '#F4B942',
    danger: '#E5605A',
    border: '#D5E6F5',
    shadow: '#1B4F7A',
    hero: '#DDF0FF',
    heroText: '#0B3A5E',
  },
  dark: {
    bg: '#0E1722',
    surface: '#172433',
    surfaceAlt: '#1E3247',
    text: '#EAF3FB',
    textMuted: '#93A9BC',
    primary: '#63B3F0',
    primaryText: '#08121C',
    accent: '#FFB4A2',
    success: '#5ED39A',
    warning: '#F4B942',
    danger: '#F27A74',
    border: '#27405A',
    shadow: '#000000',
    hero: '#16324A',
    heroText: '#EAF3FB',
  },
};

export const radius = {sm: 10, md: 16, lg: 24, pill: 999};
export const spacing = {xs: 4, sm: 8, md: 16, lg: 24, xl: 32};
/** Minimum touch target (dp) — Android accessibility guidance. */
export const MIN_TOUCH = 48;

export const type = {
  title: {fontSize: 28, fontWeight: '800' as const},
  heading: {fontSize: 20, fontWeight: '700' as const},
  body: {fontSize: 16, fontWeight: '400' as const},
  caption: {fontSize: 13, fontWeight: '500' as const},
};

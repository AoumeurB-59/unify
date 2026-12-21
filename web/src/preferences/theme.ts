export type ThemePreference = 'system' | 'light' | 'dark';
export type ResolvedTheme = 'light' | 'dark';

export const THEME_STORAGE_KEY = 'unify.theme';

export interface ThemePalette {
  background: string;
  surface: string;
  surfaceMuted: string;
  text: string;
  textMuted: string;
  primary: string;
  onPrimary: string;
  border: string;
  focus: string;
  dangerText: string;
  dangerSurface: string;
}

export const THEME_PALETTES: Record<ResolvedTheme, ThemePalette> = {
  light: {
    background: '#f4f7fb',
    surface: '#ffffff',
    surfaceMuted: '#e6eef7',
    text: '#10202f',
    textMuted: '#44596e',
    primary: '#1a5590',
    onPrimary: '#ffffff',
    border: '#6e879f',
    focus: '#0b4a86',
    dangerText: '#8c1d18',
    dangerSurface: '#fdecea',
  },
  dark: {
    background: '#0d151f',
    surface: '#162231',
    surfaceMuted: '#223347',
    text: '#eef4fa',
    textMuted: '#b5c7d8',
    primary: '#8fc3f5',
    onPrimary: '#0b1b2b',
    border: '#7d99b5',
    focus: '#9fd0ff',
    dangerText: '#ffb4ab',
    dangerSurface: '#4d1f1c',
  },
};

const CSS_VARIABLES: Record<keyof ThemePalette, string> = {
  background: '--color-background',
  surface: '--color-surface',
  surfaceMuted: '--color-surface-muted',
  text: '--color-text',
  textMuted: '--color-text-muted',
  primary: '--color-primary',
  onPrimary: '--color-on-primary',
  border: '--color-border',
  focus: '--color-focus',
  dangerText: '--color-danger-text',
  dangerSurface: '--color-danger-surface',
};

const PALETTE_KEYS: readonly (keyof ThemePalette)[] = [
  'background',
  'surface',
  'surfaceMuted',
  'text',
  'textMuted',
  'primary',
  'onPrimary',
  'border',
  'focus',
  'dangerText',
  'dangerSurface',
];

export function themeCssVariables(theme: ResolvedTheme): [string, string][] {
  const palette = THEME_PALETTES[theme];
  return PALETTE_KEYS.map((key) => [CSS_VARIABLES[key], palette[key]]);
}

export function applyTheme(theme: ResolvedTheme): void {
  const root = document.documentElement;
  root.dataset.theme = theme;
  root.style.colorScheme = theme;
  for (const [name, value] of themeCssVariables(theme)) {
    root.style.setProperty(name, value);
  }
}

function isThemePreference(value: string | null): value is ThemePreference {
  return value === 'system' || value === 'light' || value === 'dark';
}

export function readStoredTheme(
  storage: Pick<Storage, 'getItem'> = window.localStorage,
): ThemePreference {
  const stored = storage.getItem(THEME_STORAGE_KEY);
  return isThemePreference(stored) ? stored : 'system';
}

export function writeStoredTheme(
  preference: ThemePreference,
  storage: Pick<Storage, 'setItem'> = window.localStorage,
): void {
  storage.setItem(THEME_STORAGE_KEY, preference);
}

export function getSystemTheme(): ResolvedTheme {
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function resolveTheme(
  preference: ThemePreference,
  systemTheme: ResolvedTheme,
): ResolvedTheme {
  return preference === 'system' ? systemTheme : preference;
}

function parseHexColor(hex: string): [number, number, number] {
  const value = Number.parseInt(hex.replace('#', ''), 16);
  return [(value >> 16) & 0xff, (value >> 8) & 0xff, value & 0xff];
}

function channelLuminance(channel: number): number {
  const normalized = channel / 255;
  return normalized <= 0.03928 ? normalized / 12.92 : Math.pow((normalized + 0.055) / 1.055, 2.4);
}

export function relativeLuminance(hex: string): number {
  const [red, green, blue] = parseHexColor(hex);
  return (
    0.2126 * channelLuminance(red) +
    0.7152 * channelLuminance(green) +
    0.0722 * channelLuminance(blue)
  );
}

export function contrastRatio(first: string, second: string): number {
  const firstLuminance = relativeLuminance(first);
  const secondLuminance = relativeLuminance(second);
  const lighter = Math.max(firstLuminance, secondLuminance);
  const darker = Math.min(firstLuminance, secondLuminance);
  return (lighter + 0.05) / (darker + 0.05);
}

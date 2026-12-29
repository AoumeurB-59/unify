import { getActiveDesignSystem } from '../design-system/active';
import { applyDesignSystemTokens } from '../design-system/variables';
import { isLanguage } from '../i18n/translations';

export type ThemePreference = 'system' | 'light' | 'dark';
export type ResolvedTheme = 'light' | 'dark';

export const THEME_STORAGE_KEY = 'unify.theme';

export function applyTheme(theme: ResolvedTheme): void {
  const lang = document.documentElement.lang;
  const language = isLanguage(lang) ? lang : 'fr';
  applyDesignSystemTokens(getActiveDesignSystem(), theme, language);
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

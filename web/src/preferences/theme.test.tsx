import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { I18nProvider, applyLanguage, useI18n } from '../i18n/I18nProvider';
import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import {
  THEME_PALETTES,
  THEME_STORAGE_KEY,
  applyTheme,
  contrastRatio,
  getSystemTheme,
  readStoredTheme,
  resolveTheme,
  themeCssVariables,
  writeStoredTheme,
  type ThemePalette,
} from './theme';
import { useTheme } from './ThemeProvider';
import { PreferencesProvider } from './PreferencesProvider';

const CONTRAST_PAIRS: [keyof ThemePalette, keyof ThemePalette, number][] = [
  ['text', 'background', 4.5],
  ['text', 'surface', 4.5],
  ['text', 'surfaceMuted', 4.5],
  ['textMuted', 'background', 4.5],
  ['textMuted', 'surface', 4.5],
  ['textMuted', 'surfaceMuted', 4.5],
  ['primary', 'background', 4.5],
  ['primary', 'surface', 4.5],
  ['primary', 'surfaceMuted', 4.5],
  ['onPrimary', 'primary', 4.5],
  ['dangerText', 'dangerSurface', 4.5],
  ['dangerText', 'surface', 4.5],
  ['border', 'surface', 3],
  ['border', 'background', 3],
  ['focus', 'background', 3],
  ['focus', 'surface', 3],
];

function wrapper({ children }: { children: ReactNode }) {
  return <PreferencesProvider>{children}</PreferencesProvider>;
}

beforeEach(() => {
  window.localStorage.clear();
  delete document.documentElement.dataset.theme;
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('thèmes clair et sombre', () => {
  it('respecte les contrastes WCAG AA des textes, boutons et bordures', () => {
    for (const palette of Object.values(THEME_PALETTES)) {
      for (const [foreground, background, minimum] of CONTRAST_PAIRS) {
        expect(contrastRatio(palette[foreground], palette[background])).toBeGreaterThanOrEqual(
          minimum,
        );
      }
    }
  });

  it('calcule le contraste entre noir et blanc', () => {
    expect(contrastRatio('#000000', '#ffffff')).toBeCloseTo(21, 1);
  });

  it('suit le système par défaut et résout les préférences explicites', () => {
    expect(readStoredTheme()).toBe('system');
    expect(resolveTheme('system', 'dark')).toBe('dark');
    expect(resolveTheme('light', 'dark')).toBe('light');
    expect(resolveTheme('dark', 'light')).toBe('dark');
  });

  it('lit et écrit la préférence en la validant', () => {
    window.localStorage.setItem(THEME_STORAGE_KEY, 'dark');
    expect(readStoredTheme()).toBe('dark');

    window.localStorage.setItem(THEME_STORAGE_KEY, 'inconnu');
    expect(readStoredTheme()).toBe('system');

    writeStoredTheme('light');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
  });

  it('lit le thème du système via prefers-color-scheme', () => {
    const matchMedia = vi.fn(
      (query: string) =>
        ({
          matches: query === '(prefers-color-scheme: dark)',
          media: query,
          onchange: null,
          addEventListener: vi.fn(),
          removeEventListener: vi.fn(),
          dispatchEvent: vi.fn(() => false),
        }) as unknown as MediaQueryList,
    );
    vi.spyOn(window, 'matchMedia').mockImplementation(matchMedia);

    expect(getSystemTheme()).toBe('dark');
  });

  it('applique le thème et ses variables de couleur à la racine du document', () => {
    applyTheme('dark');

    const root = document.documentElement;
    expect(root.dataset.theme).toBe('dark');
    expect(root.style.colorScheme).toBe('dark');
    const variables = new Map(themeCssVariables('dark'));
    expect(root.style.getPropertyValue('--color-background')).toBe(
      variables.get('--color-background'),
    );
    expect(root.style.getPropertyValue('--color-text')).toBe(THEME_PALETTES.dark.text);
  });

  it('expose le thème résolu et bascule en préférence explicite conservée', () => {
    const { result, unmount } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.preference).toBe('system');
    expect(result.current.resolvedTheme).toBe('light');
    expect(document.documentElement.dataset.theme).toBe('light');

    act(() => {
      result.current.toggleTheme();
    });
    expect(result.current.preference).toBe('dark');
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');

    act(() => {
      result.current.setPreference('system');
    });
    expect(result.current.preference).toBe('system');
    unmount();
  });

  it('réagit aux changements du thème système lorsque la préférence suit le système', () => {
    const mediaListener: { current: ((event: MediaQueryListEvent) => void) | null } = {
      current: null,
    };
    vi.spyOn(window, 'matchMedia').mockImplementation(
      (query: string) =>
        ({
          matches: false,
          media: query,
          onchange: null,
          addEventListener: vi.fn((_type: string, callback: EventListenerOrEventListenerObject) => {
            mediaListener.current = callback as (event: MediaQueryListEvent) => void;
          }),
          removeEventListener: vi.fn(),
          dispatchEvent: vi.fn(() => false),
        }) as unknown as MediaQueryList,
    );

    const { result } = renderHook(() => useTheme(), { wrapper });
    expect(result.current.resolvedTheme).toBe('light');

    act(() => {
      mediaListener.current?.({ matches: true } as MediaQueryListEvent);
    });
    expect(result.current.resolvedTheme).toBe('dark');
    expect(document.documentElement.dataset.theme).toBe('dark');
  });
});

describe('langue et direction', () => {
  it('applique la langue, la direction RTL et la police arabe au document', () => {
    applyLanguage('ar');

    const root = document.documentElement;
    expect(root.lang).toBe('ar');
    expect(root.dir).toBe('rtl');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Noto Sans Arabic');

    applyLanguage('fr');
    expect(root.lang).toBe('fr');
    expect(root.dir).toBe('ltr');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Segoe UI');
  });

  it('refuse d’utiliser les contextes hors fournisseur', () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    expect(() => renderHook(() => useI18n())).toThrow('I18nProvider');
    expect(() => renderHook(() => useTheme())).toThrow('ThemeProvider');
    consoleError.mockRestore();
  });

  it('fournit les traductions et change de langue via le fournisseur', () => {
    const { result } = renderHook(() => useI18n(), {
      wrapper: ({ children }: { children: ReactNode }) => <I18nProvider>{children}</I18nProvider>,
    });

    expect(result.current.t('nav.dashboard')).toBe('Tableau de bord');
    act(() => {
      result.current.setLanguage('ar');
    });
    expect(result.current.t('nav.dashboard')).toBe('لوحة التحكم');
    expect(document.documentElement.dir).toBe('rtl');
  });
});

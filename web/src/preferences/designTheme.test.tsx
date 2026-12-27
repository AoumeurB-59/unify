import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  resetActiveDesignSystem,
  setActiveDesignSystem,
  setDesignSystemBootstrap,
  setDesignSystemCatalog,
} from '../design-system/active';
import { DESIGN_THEME_STORAGE_KEY } from '../design-system/selection';
import {
  AMETHYSTE_THEME,
  FORET_THEME,
  OCEAN_THEME,
  catalogTheme,
  makeCatalog,
  resolvedTheme,
} from '../test/designSystemCatalog';
import { useI18n } from '../i18n/I18nProvider';
import { PreferencesProvider } from './PreferencesProvider';
import { useTheme } from './ThemeProvider';
import { THEME_STORAGE_KEY } from './theme';

function wrapper({ children }: { children: ReactNode }) {
  return <PreferencesProvider>{children}</PreferencesProvider>;
}

function usePreferences() {
  return { theme: useTheme(), i18n: useI18n() };
}

function bootstrapThemes(themes = [OCEAN_THEME, FORET_THEME, AMETHYSTE_THEME]) {
  setDesignSystemBootstrap({
    fallbackConfig: resolvedTheme({ shape: { radius: 2 } }),
    catalog: makeCatalog(themes, 'ocean'),
  });
}

beforeEach(() => {
  window.localStorage.clear();
  resetActiveDesignSystem();
  document.documentElement.removeAttribute('data-theme');
  document.documentElement.removeAttribute('style');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
});

afterEach(() => {
  resetActiveDesignSystem();
  vi.restoreAllMocks();
});

describe('ThemeProvider et catalogue de thèmes', () => {
  it('expose le catalogue valide et applique le thème par défaut du catalogue au montage', () => {
    bootstrapThemes();

    const { result } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.themes.map((theme) => theme.key)).toEqual([
      'ocean',
      'foret',
      'amethyste',
    ]);
    expect(result.current.selectedThemeKey).toBeNull();
    expect(result.current.defaultThemeKey).toBe('ocean');
    expect(result.current.defaultThemeLabel).toBe('Océan');
    expect(document.documentElement.dataset.theme).toBe('light');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('0.5rem');
  });

  it('applique immédiatement le thème choisi, persiste le choix et conserve la bascule clair/sombre', () => {
    bootstrapThemes();
    const { result, unmount } = renderHook(() => useTheme(), { wrapper });

    act(() => {
      result.current.setThemeKey('foret');
    });

    expect(result.current.selectedThemeKey).toBe('foret');
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBe('foret');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('1rem');

    act(() => {
      result.current.toggleTheme();
    });

    expect(result.current.preference).toBe('dark');
    expect(result.current.resolvedTheme).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#86E0A0');

    act(() => {
      result.current.toggleTheme();
    });
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');

    unmount();
    const remounted = renderHook(() => useTheme(), { wrapper });
    expect(remounted.result.current.selectedThemeKey).toBe('foret');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
  });

  it('revenir au thème par défaut efface la préférence locale et réapplique le défaut', () => {
    window.localStorage.setItem(DESIGN_THEME_STORAGE_KEY, 'foret');
    bootstrapThemes();
    const { result } = renderHook(() => useTheme(), { wrapper });
    expect(result.current.selectedThemeKey).toBe('foret');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');

    act(() => {
      result.current.setThemeKey(null);
    });

    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(result.current.selectedThemeKey).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');

    act(() => {
      result.current.setThemeKey('theme-inconnu');
    });

    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(result.current.selectedThemeKey).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');
  });

  it('ignore un thème stocké inconnu ou supprimé et applique le thème par défaut', () => {
    window.localStorage.setItem(DESIGN_THEME_STORAGE_KEY, 'supprime');
    bootstrapThemes();

    const { result } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.selectedThemeKey).toBeNull();
    expect(result.current.defaultThemeKey).toBe('ocean');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');
  });

  it('applique le thème choisi en arabe RTL avec la police arabe du thème', () => {
    bootstrapThemes();
    const { result } = renderHook(() => usePreferences(), { wrapper });

    act(() => {
      result.current.theme.setThemeKey('amethyste');
      result.current.i18n.setLanguage('ar');
    });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#6D28D9');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Cairo',
    );
    expect(document.documentElement.style.getPropertyValue('--line-height-base')).toBe('1.7');

    act(() => {
      result.current.theme.setThemeKey('foret');
    });

    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
  });

  it('applique la surcharge de repli quand le catalogue ne contient aucun thème par défaut', () => {
    setDesignSystemBootstrap({
      fallbackConfig: resolvedTheme({ shape: { radius: 2 } }),
      catalog: makeCatalog([FORET_THEME], null),
    });

    const { result } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.themes).toHaveLength(1);
    expect(result.current.selectedThemeKey).toBeNull();
    expect(result.current.defaultThemeKey).toBeNull();
    expect(result.current.defaultThemeLabel).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#4338CA');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('2rem');
  });

  it('retombe sur les défauts du code sans catalogue ni surcharge', () => {
    setActiveDesignSystem(resolvedTheme({ shape: { radius: 1.5 } }));
    const { result } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.themes).toEqual([]);
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('0.75rem');
  });

  it('applique immédiatement un nouveau défaut aux utilisateurs qui suivent le défaut', () => {
    bootstrapThemes();
    const { result } = renderHook(() => useTheme(), { wrapper });
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');

    act(() => {
      setDesignSystemCatalog(
        makeCatalog(
          [
            { ...OCEAN_THEME, isDefault: false },
            { ...FORET_THEME, isDefault: true },
            AMETHYSTE_THEME,
          ],
          'foret',
        ),
      );
    });

    expect(result.current.defaultThemeKey).toBe('foret');
    expect(result.current.defaultThemeLabel).toBe('Forêt');
    expect(result.current.selectedThemeKey).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('1rem');
  });

  it('conserve le choix personnel quand le thème par défaut change', () => {
    window.localStorage.setItem(DESIGN_THEME_STORAGE_KEY, 'foret');
    bootstrapThemes();
    const { result } = renderHook(() => useTheme(), { wrapper });

    act(() => {
      setDesignSystemCatalog(
        makeCatalog(
          [
            { ...OCEAN_THEME, isDefault: false },
            FORET_THEME,
            { ...AMETHYSTE_THEME, isDefault: true },
          ],
          'amethyste',
        ),
      );
    });

    expect(result.current.defaultThemeKey).toBe('amethyste');
    expect(result.current.selectedThemeKey).toBe('foret');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
  });

  it('retombe sur le thème par défaut quand le thème choisi est supprimé du catalogue actif', () => {
    const imported = catalogTheme({
      key: 'importe',
      label: 'Importé',
      builtIn: false,
      config: resolvedTheme({
        shape: { radius: 2 },
        light: { brand: { primary: '#123456' } },
      }),
    });
    window.localStorage.setItem(DESIGN_THEME_STORAGE_KEY, 'importe');
    setDesignSystemBootstrap({
      fallbackConfig: resolvedTheme({ shape: { radius: 1.5 } }),
      catalog: makeCatalog([OCEAN_THEME, FORET_THEME, imported], 'ocean'),
    });
    const { result } = renderHook(() => useTheme(), { wrapper });
    expect(result.current.selectedThemeKey).toBe('importe');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#123456');

    act(() => {
      setDesignSystemCatalog(makeCatalog([OCEAN_THEME, FORET_THEME], 'ocean'));
    });

    expect(result.current.selectedThemeKey).toBeNull();
    expect(result.current.defaultThemeKey).toBe('ocean');
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('0.5rem');
  });
});

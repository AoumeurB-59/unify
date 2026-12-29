import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { I18nProvider, applyLanguage, readStoredLanguage, useI18n } from '../i18n/I18nProvider';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { resetActiveDesignSystem, setActiveDesignSystem } from '../design-system/active';
import { mergeDesignSystemOverride } from '../design-system/resolve';
import {
  THEME_STORAGE_KEY,
  applyTheme,
  getSystemTheme,
  readStoredTheme,
  resolveTheme,
  writeStoredTheme,
} from './theme';
import { useTheme } from './ThemeProvider';
import { PreferencesProvider } from './PreferencesProvider';

function wrapper({ children }: { children: ReactNode }) {
  return <PreferencesProvider>{children}</PreferencesProvider>;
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

describe('thèmes clair et sombre', () => {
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

  it('applique le thème et les variables du design system à la racine du document', () => {
    applyTheme('dark');

    const root = document.documentElement;
    expect(root.dataset.theme).toBe('dark');
    expect(root.style.colorScheme).toBe('dark');
    expect(root.style.getPropertyValue('--color-background')).toBe('#121110');
    expect(root.style.getPropertyValue('--color-surface')).toBe('#1B1A18');
    expect(root.style.getPropertyValue('--color-text')).toBe('#F5F3EF');
    expect(root.style.getPropertyValue('--color-primary')).toBe('#A5B4FC');
    expect(root.style.getPropertyValue('--color-on-primary')).toBe('#1E1B4B');
    expect(root.style.getPropertyValue('--color-border-strong')).toBe('#8A8478');
    expect(root.style.getPropertyValue('--color-focus')).toBe('#A5B4FC');
    expect(root.style.getPropertyValue('--color-danger')).toBe('#FDA29B');
    expect(root.style.getPropertyValue('--radius')).toBe('0.75rem');

    applyTheme('light');
    expect(root.dataset.theme).toBe('light');
    expect(root.style.colorScheme).toBe('light');
    expect(root.style.getPropertyValue('--color-background')).toBe('#F7F5F0');
    expect(root.style.getPropertyValue('--color-text')).toBe('#1C1917');
    expect(root.style.getPropertyValue('--color-accent')).toBe('#9A3412');
  });

  it('applique une surcharge active du design system aux variables de thème', () => {
    setActiveDesignSystem(
      mergeDesignSystemOverride({
        shape: { radius: 1 },
        typography: { latin: 'inter' },
        light: {
          brand: { primary: '#1E3A8A' },
          neutral: { background: '#FAFAF9' },
        },
      }),
    );

    applyTheme('light');

    const root = document.documentElement;
    expect(root.style.getPropertyValue('--color-background')).toBe('#FAFAF9');
    expect(root.style.getPropertyValue('--color-primary')).toBe('#1E3A8A');
    expect(root.style.getPropertyValue('--color-on-primary')).toBe('#FFFFFF');
    expect(root.style.getPropertyValue('--color-focus')).toBe('#1E3A8A');
    expect(root.style.getPropertyValue('--radius')).toBe('1rem');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Inter');
    expect(root.style.getPropertyValue('--color-text')).toBe('#1C1917');
  });

  it('expose le thème résolu et bascule en préférence explicite conservée', () => {
    const { result, unmount } = renderHook(() => useTheme(), { wrapper });

    expect(result.current.preference).toBe('system');
    expect(result.current.resolvedTheme).toBe('light');
    expect(document.documentElement.dataset.theme).toBe('light');
    expect(document.documentElement.style.getPropertyValue('--color-background')).toBe('#F7F5F0');

    act(() => {
      result.current.toggleTheme();
    });
    expect(result.current.preference).toBe('dark');
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.style.getPropertyValue('--color-background')).toBe('#121110');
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
    expect(document.documentElement.style.getPropertyValue('--color-background')).toBe('#121110');
  });
});

describe('langue et direction', () => {
  it('applique la langue, la direction RTL et la police arabe issue du design system', () => {
    applyLanguage('ar');

    const root = document.documentElement;
    expect(root.lang).toBe('ar');
    expect(root.dir).toBe('rtl');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('IBM Plex Sans Arabic');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Noto Sans Arabic');
    expect(root.style.getPropertyValue('--font-family-arabic')).toContain('IBM Plex Sans Arabic');
    expect(root.style.getPropertyValue('--line-height-base')).toBe('1.7');

    applyLanguage('fr');
    expect(root.lang).toBe('fr');
    expect(root.dir).toBe('ltr');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Geist');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Segoe UI');
    expect(root.style.getPropertyValue('--line-height-base')).toBe('1.5');
  });

  it('applique la typographie surchargée et conserve les variables du thème courant', () => {
    setActiveDesignSystem(
      mergeDesignSystemOverride({
        typography: { latin: 'inter', arabic: 'cairo', mono: 'geist-mono' },
      }),
    );
    applyTheme('dark');
    applyLanguage('ar');

    const root = document.documentElement;
    expect(root.dataset.theme).toBe('dark');
    expect(root.style.getPropertyValue('--color-background')).toBe('#121110');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Cairo');
    expect(root.style.getPropertyValue('--font-family-mono')).toContain('Geist Mono');

    applyLanguage('fr');
    expect(root.dataset.theme).toBe('dark');
    expect(root.style.getPropertyValue('--color-background')).toBe('#121110');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Inter');
  });

  it('refuse d’utiliser les contextes hors fournisseur', () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    expect(() => renderHook(() => useI18n())).toThrow('I18nProvider');
    expect(() => renderHook(() => useTheme())).toThrow('ThemeProvider');
    consoleError.mockRestore();
  });

  it('fournit les traductions, change de langue, conserve RTL et persiste le choix', () => {
    const { result } = renderHook(() => useI18n(), {
      wrapper: ({ children }: { children: ReactNode }) => <I18nProvider>{children}</I18nProvider>,
    });

    expect(result.current.t('nav.dashboard')).toBe('Tableau de bord');
    expect(result.current.language).toBe('fr');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Geist',
    );

    act(() => {
      result.current.setLanguage('ar');
    });
    expect(result.current.language).toBe('ar');
    expect(result.current.t('nav.dashboard')).toBe('لوحة التحكم');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'IBM Plex Sans Arabic',
    );
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ar');
  });

  it('applique l’anglais en LTR avec la pile latine et le préfère par défaut au français', () => {
    vi.spyOn(navigator, 'language', 'get').mockReturnValue('en-US');
    expect(readStoredLanguage()).toBe('fr');

    applyLanguage('en');
    const root = document.documentElement;
    expect(root.lang).toBe('en');
    expect(root.dir).toBe('ltr');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Geist');
    expect(root.style.getPropertyValue('--font-family-base')).not.toContain('Arabic');
    expect(root.style.getPropertyValue('--line-height-base')).toBe('1.5');

    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    expect(readStoredLanguage()).toBe('en');
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'de');
    expect(readStoredLanguage()).toBe('fr');
  });

  it('persiste le choix anglais et affiche les traductions anglaises', () => {
    const { result } = renderHook(() => useI18n(), {
      wrapper: ({ children }: { children: ReactNode }) => <I18nProvider>{children}</I18nProvider>,
    });

    act(() => {
      result.current.setLanguage('en');
    });

    expect(result.current.language).toBe('en');
    expect(result.current.t('nav.dashboard')).toBe('Dashboard');
    expect(result.current.t('dashboard.greeting', { name: 'Marie' })).toBe('Hello Marie');
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Geist',
    );
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('en');
  });
});

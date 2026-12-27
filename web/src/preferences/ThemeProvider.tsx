import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useLayoutEffect,
  useMemo,
  useState,
  useSyncExternalStore,
} from 'react';
import type { ReactNode } from 'react';
import {
  getDesignSystemBootstrap,
  setActiveDesignSystem,
  subscribeDesignSystemBootstrap,
} from '../design-system/active';
import {
  clearStoredThemeKey,
  readStoredThemeKey,
  resolveThemeSelection,
  writeStoredThemeKey,
} from '../design-system/selection';
import type { DesignSystemCatalogTheme } from '../design-system/types';
import {
  applyTheme,
  getSystemTheme,
  readStoredTheme,
  resolveTheme,
  writeStoredTheme,
  type ResolvedTheme,
  type ThemePreference,
} from './theme';

export interface ThemeContextValue {
  preference: ThemePreference;
  resolvedTheme: ResolvedTheme;
  setPreference: (preference: ThemePreference) => void;
  toggleTheme: () => void;
  themes: readonly DesignSystemCatalogTheme[];
  selectedThemeKey: string | null;
  defaultThemeKey: string | null;
  defaultThemeLabel: string | null;
  setThemeKey: (themeKey: string | null) => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export function ThemeProvider({ children }: { children: ReactNode }) {
  const bootstrap = useSyncExternalStore(
    subscribeDesignSystemBootstrap,
    getDesignSystemBootstrap,
    getDesignSystemBootstrap,
  );
  const [preference, setPreferenceState] = useState<ThemePreference>(() => readStoredTheme());
  const [systemTheme, setSystemTheme] = useState<ResolvedTheme>(() => getSystemTheme());
  const [storedThemeKey, setStoredThemeKeyState] = useState<string | null>(() =>
    readStoredThemeKey(),
  );
  const resolvedTheme = resolveTheme(preference, systemTheme);
  const selection = useMemo(
    () => resolveThemeSelection(bootstrap.catalog, bootstrap.fallbackConfig, storedThemeKey),
    [bootstrap, storedThemeKey],
  );

  useLayoutEffect(() => {
    setActiveDesignSystem(selection.config);
    applyTheme(resolvedTheme);
  }, [selection.config, resolvedTheme]);

  useEffect(() => {
    if (
      storedThemeKey !== null &&
      selection.themes.length > 0 &&
      !selection.themes.some((theme) => theme.key === storedThemeKey)
    ) {
      clearStoredThemeKey();
    }
  }, [selection.themes, storedThemeKey]);

  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const handleChange = (event: MediaQueryListEvent) => {
      setSystemTheme(event.matches ? 'dark' : 'light');
    };
    media.addEventListener('change', handleChange);
    return () => {
      media.removeEventListener('change', handleChange);
    };
  }, []);

  const setPreference = useCallback((next: ThemePreference) => {
    writeStoredTheme(next);
    setPreferenceState(next);
  }, []);

  const toggleTheme = useCallback(() => {
    setPreference(resolvedTheme === 'dark' ? 'light' : 'dark');
  }, [resolvedTheme, setPreference]);

  const setThemeKey = useCallback(
    (themeKey: string | null) => {
      const valid = themeKey !== null && selection.themes.some((theme) => theme.key === themeKey);
      if (valid) {
        writeStoredThemeKey(themeKey);
        setStoredThemeKeyState(themeKey);
      } else {
        clearStoredThemeKey();
        setStoredThemeKeyState(null);
      }
    },
    [selection.themes],
  );

  const value = useMemo<ThemeContextValue>(
    () => ({
      preference,
      resolvedTheme,
      setPreference,
      toggleTheme,
      themes: selection.themes,
      selectedThemeKey: selection.selectedThemeKey,
      defaultThemeKey: selection.defaultThemeKey,
      defaultThemeLabel: selection.defaultThemeLabel,
      setThemeKey,
    }),
    [preference, resolvedTheme, setPreference, toggleTheme, selection, setThemeKey],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme(): ThemeContextValue {
  const context = useContext(ThemeContext);
  if (context === null) {
    throw new Error('useTheme doit être utilisé dans un ThemeProvider');
  }
  return context;
}

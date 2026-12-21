import { createContext, useCallback, useContext, useLayoutEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import {
  LANGUAGE_STORAGE_KEY,
  isRtl,
  translate,
  type Language,
  type TranslationKey,
  type TranslationParams,
} from './translations';

export const FONT_FAMILIES: Record<Language, string> = {
  fr: "system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif",
  ar: "'Noto Sans Arabic', 'Noto Naskh Arabic', 'Segoe UI', Tahoma, Arial, sans-serif",
};

export interface I18nContextValue {
  language: Language;
  setLanguage: (language: Language) => void;
  t: (key: TranslationKey, params?: TranslationParams) => string;
}

const I18nContext = createContext<I18nContextValue | null>(null);

export function readStoredLanguage(
  storage: Pick<Storage, 'getItem'> = window.localStorage,
): Language {
  return storage.getItem(LANGUAGE_STORAGE_KEY) === 'ar' ? 'ar' : 'fr';
}

export function writeStoredLanguage(
  language: Language,
  storage: Pick<Storage, 'setItem'> = window.localStorage,
): void {
  storage.setItem(LANGUAGE_STORAGE_KEY, language);
}

export function applyLanguage(language: Language): void {
  const root = document.documentElement;
  root.lang = language;
  root.dir = isRtl(language) ? 'rtl' : 'ltr';
  root.style.setProperty('--font-family-base', FONT_FAMILIES[language]);
}

export function I18nProvider({ children }: { children: ReactNode }) {
  const [language, setLanguageState] = useState<Language>(() => readStoredLanguage());

  useLayoutEffect(() => {
    applyLanguage(language);
  }, [language]);

  const setLanguage = useCallback((next: Language) => {
    writeStoredLanguage(next);
    setLanguageState(next);
  }, []);

  const t = useCallback(
    (key: TranslationKey, params?: TranslationParams) => translate(language, key, params),
    [language],
  );

  const value = useMemo<I18nContextValue>(
    () => ({ language, setLanguage, t }),
    [language, setLanguage, t],
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nContextValue {
  const context = useContext(I18nContext);
  if (context === null) {
    throw new Error('useI18n doit être utilisé dans un I18nProvider');
  }
  return context;
}

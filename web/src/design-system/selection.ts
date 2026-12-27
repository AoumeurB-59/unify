import type { DesignSystemCatalog, DesignSystemCatalogTheme, ResolvedDesignSystem } from './types';

export const DESIGN_THEME_STORAGE_KEY = 'unify.designTheme';

export function readStoredThemeKey(
  storage: Pick<Storage, 'getItem'> = window.localStorage,
): string | null {
  const value = storage.getItem(DESIGN_THEME_STORAGE_KEY);
  return value === null || value.trim() === '' ? null : value;
}

export function writeStoredThemeKey(
  themeKey: string,
  storage: Pick<Storage, 'setItem'> = window.localStorage,
): void {
  storage.setItem(DESIGN_THEME_STORAGE_KEY, themeKey);
}

export function clearStoredThemeKey(
  storage: Pick<Storage, 'removeItem'> = window.localStorage,
): void {
  storage.removeItem(DESIGN_THEME_STORAGE_KEY);
}

export interface ResolvedThemeSelection {
  themes: readonly DesignSystemCatalogTheme[];
  selectedThemeKey: string | null;
  defaultThemeKey: string | null;
  defaultThemeLabel: string | null;
  activeThemeKey: string | null;
  config: ResolvedDesignSystem;
}

function findTheme(
  catalog: DesignSystemCatalog,
  key: string | null,
): DesignSystemCatalogTheme | undefined {
  if (key === null) {
    return undefined;
  }
  return catalog.themes.find((theme) => theme.key === key);
}

function findDefaultTheme(catalog: DesignSystemCatalog): DesignSystemCatalogTheme | undefined {
  const declared = findTheme(catalog, catalog.defaultThemeKey);
  if (declared !== undefined) {
    return declared;
  }
  return catalog.themes.find((theme) => theme.isDefault);
}

/**
 * Résout le thème effectif selon la priorité : choix personnel valide (`unify.designTheme`) >
 * thème par défaut valide du catalogue > surcharge de déploiement valide > défauts du code. Une
 * clé stockée inconnue ou supprimée est ignorée sans erreur.
 */
export function resolveThemeSelection(
  catalog: DesignSystemCatalog,
  fallbackConfig: ResolvedDesignSystem,
  storedThemeKey: string | null,
): ResolvedThemeSelection {
  const selectedTheme = findTheme(catalog, storedThemeKey);
  const defaultTheme = findDefaultTheme(catalog);
  const activeTheme = selectedTheme ?? defaultTheme;
  return {
    themes: catalog.themes,
    selectedThemeKey: selectedTheme === undefined ? null : selectedTheme.key,
    defaultThemeKey: defaultTheme === undefined ? null : defaultTheme.key,
    defaultThemeLabel: defaultTheme === undefined ? null : defaultTheme.label,
    activeThemeKey: activeTheme === undefined ? null : activeTheme.key,
    config: activeTheme === undefined ? fallbackConfig : activeTheme.config,
  };
}

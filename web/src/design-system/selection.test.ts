import { describe, expect, it } from 'vitest';
import {
  DESIGN_THEME_STORAGE_KEY,
  clearStoredThemeKey,
  readStoredThemeKey,
  resolveThemeSelection,
  writeStoredThemeKey,
} from './selection';
import { catalogTheme, makeCatalog, OCEAN_THEME, resolvedTheme } from '../test/designSystemCatalog';
import type { DesignSystemCatalog } from './types';

describe('préférence locale du thème', () => {
  it('lit, écrit et efface la clé sous unify.designTheme', () => {
    const storage = new Map<string, string>();
    const adapter = {
      getItem: (key: string) => storage.get(key) ?? null,
      setItem: (key: string, value: string) => {
        storage.set(key, value);
      },
      removeItem: (key: string) => {
        storage.delete(key);
      },
    };

    expect(readStoredThemeKey(adapter)).toBeNull();
    writeStoredThemeKey('ocean', adapter);
    expect(DESIGN_THEME_STORAGE_KEY).toBe('unify.designTheme');
    expect(storage.get('unify.designTheme')).toBe('ocean');
    expect(readStoredThemeKey(adapter)).toBe('ocean');
    adapter.setItem('unify.designTheme', '   ');
    expect(readStoredThemeKey(adapter)).toBeNull();
    clearStoredThemeKey(adapter);
    expect(storage.has('unify.designTheme')).toBe(false);
  });
});

describe('résolution du thème effectif', () => {
  const defaultTheme = OCEAN_THEME;
  const foret = catalogTheme({
    key: 'foret',
    label: 'Forêt',
    config: resolvedTheme({ shape: { radius: 1 }, light: { brand: { primary: '#166534' } } }),
  });
  const imported = catalogTheme({
    key: 'importe',
    label: 'Importé',
    builtIn: false,
    config: resolvedTheme({ shape: { radius: 2 } }),
  });
  const catalog = makeCatalog([defaultTheme, foret, imported], 'ocean');
  const fallbackConfig = resolvedTheme({ shape: { radius: 1.5 } });

  it('privilégie le choix personnel valide sur le thème par défaut du catalogue', () => {
    const selection = resolveThemeSelection(catalog, fallbackConfig, 'foret');

    expect(selection.themes).toEqual(catalog.themes);
    expect(selection.selectedThemeKey).toBe('foret');
    expect(selection.defaultThemeKey).toBe('ocean');
    expect(selection.defaultThemeLabel).toBe('Océan');
    expect(selection.activeThemeKey).toBe('foret');
    expect(selection.config.shape.radius).toBe(1);
    expect(selection.config.light.brand.primary).toBe('#166534');
  });

  it('applique le thème par défaut du catalogue sans choix personnel', () => {
    const selection = resolveThemeSelection(catalog, fallbackConfig, null);

    expect(selection.selectedThemeKey).toBeNull();
    expect(selection.defaultThemeKey).toBe('ocean');
    expect(selection.activeThemeKey).toBe('ocean');
    expect(selection.config.shape.radius).toBe(0.5);
    expect(selection.config.light.brand.primary).toBe('#0B6E99');
  });

  it('ignore une clé stockée inconnue ou supprimée et applique le défaut', () => {
    for (const stored of ['supprime', 'inconnu']) {
      const selection = resolveThemeSelection(catalog, fallbackConfig, stored);

      expect(selection.selectedThemeKey).toBeNull();
      expect(selection.activeThemeKey).toBe('ocean');
      expect(selection.config.light.brand.primary).toBe('#0B6E99');
    }
  });

  it('applique la surcharge de déploiement quand le catalogue n’a aucun thème par défaut valide', () => {
    const noDefault = makeCatalog([foret, imported], null);
    const selection = resolveThemeSelection(noDefault, fallbackConfig, null);

    expect(selection.selectedThemeKey).toBeNull();
    expect(selection.defaultThemeKey).toBeNull();
    expect(selection.defaultThemeLabel).toBeNull();
    expect(selection.activeThemeKey).toBeNull();
    expect(selection.config).toBe(fallbackConfig);
    expect(selection.config.shape.radius).toBe(1.5);
  });

  it('retrouve le thème par défaut marqué isDefault si la clé déclarée est absente', () => {
    const flagged = resolveThemeSelection(
      { defaultThemeKey: 'disparu', themes: [defaultTheme, foret], fonts: [] },
      fallbackConfig,
      null,
    );
    expect(flagged.defaultThemeKey).toBe('ocean');
    expect(flagged.defaultThemeLabel).toBe('Océan');
    expect(flagged.config.shape.radius).toBe(0.5);

    const missing = resolveThemeSelection(
      { defaultThemeKey: 'disparu', themes: [foret], fonts: [] },
      fallbackConfig,
      null,
    );
    expect(missing.defaultThemeKey).toBeNull();
    expect(missing.defaultThemeLabel).toBeNull();
    expect(missing.config).toBe(fallbackConfig);
  });

  it('utilise le choix personnel même sans thème par défaut', () => {
    const catalogWithoutDefault: DesignSystemCatalog = {
      defaultThemeKey: null,
      themes: [foret],
      fonts: [],
    };
    const selection = resolveThemeSelection(catalogWithoutDefault, fallbackConfig, 'foret');

    expect(selection.selectedThemeKey).toBe('foret');
    expect(selection.defaultThemeKey).toBeNull();
    expect(selection.activeThemeKey).toBe('foret');
    expect(selection.config.shape.radius).toBe(1);
  });
});

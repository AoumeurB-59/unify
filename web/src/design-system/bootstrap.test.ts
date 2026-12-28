import { afterEach, describe, expect, it, vi } from 'vitest';
import { bootstrapDesignSystem } from './bootstrap';
import { getActiveDesignSystem, getDesignSystemBootstrap, resetActiveDesignSystem } from './active';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import type { FetchLike } from './loader';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function catalogResponse(defaultKey: string, themes: unknown[]) {
  return {
    defaultThemeKey: defaultKey,
    themes,
  };
}

function theme(key: string, label: string, config: unknown, isDefault = false) {
  return { key, label, builtIn: true, isDefault, config };
}

function routedFetch(override: unknown, catalog: unknown): FetchLike {
  return vi.fn<FetchLike>((input) => {
    if (input.endsWith('/catalog')) {
      return Promise.resolve(jsonResponse(catalog));
    }
    return Promise.resolve(jsonResponse(override));
  });
}

afterEach(() => {
  resetActiveDesignSystem();
  vi.restoreAllMocks();
});

describe('amorçage du design system avant le montage React', () => {
  it('privilégie le thème par défaut du catalogue sur la surcharge design-system.json', async () => {
    const fetchImpl = routedFetch(
      { shape: { radius: 1 } },
      catalogResponse('ocean', [
        theme('ocean', 'Océan', { shape: { radius: 0.5 } }, true),
        theme('foret', 'Forêt', { shape: { radius: 2 } }),
      ]),
    );

    const result = await bootstrapDesignSystem({
      overrideUrl: '/base/design-system.json',
      catalogUrl: '/api/catalog',
      fetchImpl,
    });

    expect(result.override.status).toBe('applied');
    expect(result.catalog.status).toBe('applied');
    expect(result.selection.selectedThemeKey).toBeNull();
    expect(result.selection.config.shape.radius).toBe(0.5);
    expect(getActiveDesignSystem().shape.radius).toBe(0.5);
    expect(getDesignSystemBootstrap().fallbackConfig.shape.radius).toBe(1);
    expect(getDesignSystemBootstrap().catalog.themes).toHaveLength(2);
  });

  it('privilégie le choix personnel stocké sur le thème par défaut du catalogue', async () => {
    const getItem = vi.fn(() => 'foret');
    const fetchImpl = routedFetch(
      { shape: { radius: 1 } },
      catalogResponse('ocean', [
        theme('ocean', 'Océan', { shape: { radius: 0.5 } }, true),
        theme('foret', 'Forêt', { shape: { radius: 2 } }),
      ]),
    );

    const result = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl,
      storage: { getItem },
    });

    expect(getItem).toHaveBeenCalledWith('unify.designTheme');
    expect(result.selection.selectedThemeKey).toBe('foret');
    expect(result.selection.activeThemeKey).toBe('foret');
    expect(result.selection.config.shape.radius).toBe(2);
    expect(getActiveDesignSystem().shape.radius).toBe(2);
  });

  it('utilise la surcharge de déploiement quand le catalogue est indisponible', async () => {
    const fetchImpl = vi.fn<FetchLike>((input) => {
      if (input.endsWith('/catalog')) {
        return Promise.resolve(new Response(null, { status: 503 }));
      }
      return Promise.resolve(jsonResponse({ shape: { radius: 1 } }));
    });

    const result = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl,
    });

    expect(result.catalog.status).toBe('unavailable');
    expect(result.selection.config.shape.radius).toBe(1);
    expect(getActiveDesignSystem().shape.radius).toBe(1);
  });

  it('retombe sur les défauts du code si la surcharge et le catalogue sont invalides', async () => {
    const fetchImpl = routedFetch(
      { light: { neutral: { text: '#AAAAAA' } } },
      { themes: 'pas une liste' },
    );

    const result = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl,
    });

    expect(result.override.status).toBe('invalid');
    expect(result.catalog.status).toBe('invalid');
    expect(result.selection.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(getActiveDesignSystem()).toEqual(DEFAULT_DESIGN_SYSTEM);
  });

  it('borne les deux chargements en parallèle et retombe sur les défauts en cas de timeout', async () => {
    const fetchImpl = vi.fn<FetchLike>(() => new Promise<Response>(() => undefined));

    const result = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl,
      timeoutMs: 20,
    });

    expect(fetchImpl).toHaveBeenCalledTimes(2);
    expect(result.override.status).toBe('timeout');
    expect(result.catalog.status).toBe('timeout');
    expect(result.selection.config).toEqual(DEFAULT_DESIGN_SYSTEM);
  });

  it('lance les deux requêtes sans attendre la fin de la première', async () => {
    let resolveOverride: (response: Response) => void = () => undefined;
    let resolveCatalog: (response: Response) => void = () => undefined;
    const overridePromise = new Promise<Response>((resolve) => {
      resolveOverride = resolve;
    });
    const catalogPromise = new Promise<Response>((resolve) => {
      resolveCatalog = resolve;
    });
    const fetchImpl = vi.fn<FetchLike>((input) =>
      input.endsWith('/catalog') ? catalogPromise : overridePromise,
    );

    const pending = bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl,
      timeoutMs: 1000,
    });
    expect(fetchImpl).toHaveBeenCalledTimes(2);

    resolveOverride(jsonResponse({ shape: { radius: 1 } }));
    resolveCatalog(
      jsonResponse(
        catalogResponse('ocean', [theme('ocean', 'Océan', { shape: { radius: 0.5 } }, true)]),
      ),
    );
    const result = await pending;

    expect(result.selection.config.shape.radius).toBe(0.5);
  });

  it('valide le thème par défaut avec la police importée puis retombe sur la surcharge si elle disparaît', async () => {
    const manropeTheme = theme(
      'manrope-theme',
      'Manrope',
      { typography: { latin: 'manrope' }, shape: { radius: 0.5 } },
      true,
    );
    const manropeFont = {
      key: 'manrope',
      label: 'Manrope',
      category: 'latin',
      builtIn: false,
      version: '3f2a9c1b7de4',
    };
    const accepted = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl: routedFetch(
        { shape: { radius: 1 } },
        {
          defaultThemeKey: 'manrope-theme',
          themes: [manropeTheme],
          fonts: [manropeFont],
        },
      ),
    });

    expect(accepted.catalog.status).toBe('applied');
    expect(accepted.selection.defaultThemeKey).toBe('manrope-theme');
    expect(accepted.selection.config.typography.latin).toBe('manrope');
    expect(accepted.selection.config.shape.radius).toBe(0.5);

    const fallback = await bootstrapDesignSystem({
      overrideUrl: '/override.json',
      catalogUrl: '/catalog',
      fetchImpl: routedFetch(
        { shape: { radius: 1 } },
        {
          defaultThemeKey: 'manrope-theme',
          themes: [manropeTheme],
        },
      ),
    });

    expect(fallback.catalog.status).toBe('invalid');
    expect(fallback.selection.defaultThemeKey).toBeNull();
    expect(fallback.selection.config.shape.radius).toBe(1);
    expect(fallback.selection.config.typography.latin).toBe('geist');
    expect(getActiveDesignSystem().typography.latin).toBe('geist');
  });
});

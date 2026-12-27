import { describe, expect, it, vi } from 'vitest';
import { apiConfig } from '../api/config';
import {
  DESIGN_SYSTEM_CATALOG_PATH,
  EMPTY_DESIGN_SYSTEM_CATALOG,
  DESIGN_SYSTEM_CATALOG_TIMEOUT_MS,
  loadDesignSystemCatalog,
  parseDesignSystemCatalog,
  parseDesignSystemCatalogJson,
  type LoadDesignSystemCatalogOptions,
} from './catalog';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import type { FetchLike } from './loader';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function catalogBody(overrides: Record<string, unknown> = {}) {
  return {
    defaultThemeKey: 'ocean',
    themes: [
      {
        key: 'papier-encre',
        label: 'Papier & Encre',
        builtIn: true,
        isDefault: false,
        config: {},
      },
      {
        key: 'ocean',
        label: 'Océan',
        builtIn: true,
        isDefault: true,
        config: {
          schemaVersion: 1,
          shape: { radius: 0.5 },
          typography: { latin: 'inter' },
          light: { brand: { primary: '#0B6E99' } },
        },
      },
    ],
    ...overrides,
  };
}

describe('chargement du catalogue public des thèmes', () => {
  it('charge et valide chaque thème depuis l’URL par défaut de l’API', async () => {
    const fetchImpl = vi.fn<FetchLike>(() => Promise.resolve(jsonResponse(catalogBody())));

    const result = await loadDesignSystemCatalog({ fetchImpl });

    expect(result.status).toBe('applied');
    expect(result.issues).toEqual([]);
    expect(result.catalog.defaultThemeKey).toBe('ocean');
    expect(result.catalog.themes).toHaveLength(2);
    const papier = result.catalog.themes[0];
    expect(papier).toMatchObject({
      key: 'papier-encre',
      label: 'Papier & Encre',
      builtIn: true,
      isDefault: false,
    });
    expect(papier?.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    const ocean = result.catalog.themes[1];
    expect(ocean).toMatchObject({
      key: 'ocean',
      label: 'Océan',
      builtIn: true,
      isDefault: true,
    });
    expect(ocean?.config.shape.radius).toBe(0.5);
    expect(ocean?.config.typography.latin).toBe('inter');
    expect(ocean?.config.light.brand.primary).toBe('#0B6E99');
    expect(ocean?.config.light.brand.onPrimary).toBe('#FFFFFF');
    expect(ocean?.config.dark).toEqual(DEFAULT_DESIGN_SYSTEM.dark);
    expect(fetchImpl).toHaveBeenCalledTimes(1);
    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBe(`${apiConfig.baseUrl}${DESIGN_SYSTEM_CATALOG_PATH}`);
    expect(init?.signal).toBeInstanceOf(AbortSignal);
    expect(init?.headers).toEqual({ Accept: 'application/json' });
    expect(DESIGN_SYSTEM_CATALOG_TIMEOUT_MS).toBe(1500);
  });

  it('utilise l’URL et le délai fournis et applique la priorité de tri fournie', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(jsonResponse(catalogBody({ defaultThemeKey: 'papier-encre' }))),
    );

    const options: LoadDesignSystemCatalogOptions = {
      url: '/custom/catalog',
      fetchImpl,
      timeoutMs: 200,
    };
    const result = await loadDesignSystemCatalog(options);

    expect(result.status).toBe('applied');
    expect(result.catalog.defaultThemeKey).toBe('papier-encre');
    expect(fetchImpl.mock.calls[0]?.[0]).toBe('/custom/catalog');
  });

  it('retombe sur un catalogue vide en cas de timeout de la requête ou du corps', async () => {
    const hanging = vi.fn<FetchLike>(() => new Promise<Response>(() => undefined));
    const stalledResponse = {
      status: 200,
      ok: true,
      text: vi.fn(() => new Promise<string>(() => undefined)),
    } as unknown as Response;
    const stalled = vi.fn<FetchLike>(() => Promise.resolve(stalledResponse));

    await expect(loadDesignSystemCatalog({ fetchImpl: hanging, timeoutMs: 20 })).resolves.toEqual({
      catalog: EMPTY_DESIGN_SYSTEM_CATALOG,
      status: 'timeout',
      issues: [],
    });
    await expect(loadDesignSystemCatalog({ fetchImpl: stalled, timeoutMs: 20 })).resolves.toEqual({
      catalog: EMPTY_DESIGN_SYSTEM_CATALOG,
      status: 'timeout',
      issues: [],
    });
  });

  it('retombe sur un catalogue vide si l’API est indisponible ou répond une erreur HTTP', async () => {
    const networkError = vi.fn<FetchLike>(() => Promise.reject(new TypeError('Failed to fetch')));
    const notFound = vi.fn<FetchLike>(() => Promise.resolve(new Response(null, { status: 404 })));
    const serverError = vi.fn<FetchLike>(() =>
      Promise.resolve(new Response(null, { status: 500 })),
    );

    for (const fetchImpl of [networkError, notFound, serverError]) {
      await expect(loadDesignSystemCatalog({ fetchImpl })).resolves.toEqual({
        catalog: EMPTY_DESIGN_SYSTEM_CATALOG,
        status: 'unavailable',
        issues: [],
      });
    }
  });

  it('refuse un JSON malformé ou une enveloppe invalide', () => {
    const malformed = parseDesignSystemCatalogJson('{ "themes": ');
    expect(malformed.status).toBe('invalid');
    expect(malformed.catalog).toEqual(EMPTY_DESIGN_SYSTEM_CATALOG);
    expect(malformed.issues).toEqual([
      expect.objectContaining({ code: 'malformed-json', key: '$' }),
    ]);

    for (const raw of [[], null, 'texte', {}, { themes: {} }, { themes: [], defaultThemeKey: 5 }]) {
      const result = parseDesignSystemCatalog(raw);
      expect(result.status).toBe('invalid');
      expect(result.catalog.themes).toEqual([]);
      expect(result.issues[0]).toMatchObject({ code: 'invalid-root' });
    }
  });

  it('ignore les thèmes aux métadonnées ou à la configuration invalide et conserve les valides', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'ocean',
      themes: [
        {
          key: 'ocean',
          label: 'Océan',
          builtIn: true,
          isDefault: true,
          config: { light: { neutral: { text: '#AAAAAA' } } },
        },
        'pas un objet',
        { key: 'sans-label', builtIn: true, isDefault: false, config: {} },
        {
          key: 'config-texte',
          label: 'Config texte',
          builtIn: true,
          isDefault: false,
          config: 'texte',
        },
        {
          key: 'foret',
          label: '  Forêt  ',
          builtIn: true,
          isDefault: false,
          config: { shape: { radius: 1 } },
        },
      ],
    });

    expect(result.status).toBe('applied');
    expect(result.catalog.themes).toHaveLength(1);
    expect(result.catalog.themes[0]).toMatchObject({
      key: 'foret',
      label: 'Forêt',
      builtIn: true,
      isDefault: false,
    });
    expect(result.catalog.themes[0]?.config.shape.radius).toBe(1);
    expect(result.catalog.defaultThemeKey).toBeNull();
    expect(result.issues).toEqual(
      expect.arrayContaining([
        expect.objectContaining({ code: 'insufficient-contrast' }),
        expect.objectContaining({ code: 'invalid-type', key: 'themes[1]' }),
        expect.objectContaining({ code: 'invalid-type', key: 'themes[2]' }),
        expect.objectContaining({ code: 'invalid-root' }),
      ]),
    );
  });

  it('déduit le thème par défaut du drapeau isDefault quand la clé déclarée est absente ou ignorée', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'supprime',
      themes: [
        {
          key: 'foret',
          label: 'Forêt',
          builtIn: true,
          isDefault: true,
          config: {},
        },
      ],
    });

    expect(result.status).toBe('applied');
    expect(result.catalog.defaultThemeKey).toBe('foret');

    const withoutDefault = parseDesignSystemCatalog({
      themes: [
        {
          key: 'foret',
          label: 'Forêt',
          builtIn: true,
          isDefault: false,
          config: {},
        },
      ],
    });
    expect(withoutDefault.catalog.defaultThemeKey).toBeNull();

    const withoutFlag = parseDesignSystemCatalog({
      themes: [{ key: 'foret', label: 'Forêt', builtIn: true, config: {} }],
    });
    expect(withoutFlag.status).toBe('invalid');
    expect(withoutFlag.issues[0]).toMatchObject({ code: 'invalid-type' });
  });

  it('signale un catalogue invalide lorsque tous les thèmes sont ignorés', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'ocean',
      themes: [
        {
          key: 'ocean',
          label: 'Océan',
          builtIn: true,
          isDefault: true,
          config: { cleInconnue: true },
        },
      ],
    });

    expect(result.status).toBe('invalid');
    expect(result.catalog).toEqual(EMPTY_DESIGN_SYSTEM_CATALOG);
    expect(result.issues[0]).toMatchObject({ code: 'unknown-key', key: 'cleInconnue' });
  });
});

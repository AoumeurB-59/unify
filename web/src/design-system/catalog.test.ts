import { afterEach, describe, expect, it, vi } from 'vitest';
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
import {
  DESIGN_SYSTEM_FONT_FACE_STYLE_ID,
  getFontDefinition,
  isFontKey,
  resetFontRegistry,
} from './fonts';
import type { FetchLike } from './loader';

afterEach(() => {
  resetFontRegistry();
});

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

  it('enregistre les polices dynamiques avant de valider les thèmes qui les référencent', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'manrope-theme',
      fonts: [
        {
          key: 'manrope',
          label: 'Manrope',
          category: 'latin',
          builtIn: false,
          version: '3f2a9c1b7de4',
        },
      ],
      themes: [
        {
          key: 'manrope-theme',
          label: 'Manrope',
          builtIn: false,
          isDefault: true,
          config: { typography: { latin: 'manrope' } },
        },
      ],
    });

    expect(result.status).toBe('applied');
    expect(result.issues).toEqual([]);
    expect(result.catalog.defaultThemeKey).toBe('manrope-theme');
    expect(result.catalog.themes).toHaveLength(1);
    expect(result.catalog.themes[0]?.config.typography.latin).toBe('manrope');
    expect(result.catalog.fonts).toEqual([
      {
        key: 'manrope',
        label: 'Manrope',
        category: 'latin',
        builtIn: false,
        version: '3f2a9c1b7de4',
      },
    ]);
    expect(isFontKey('manrope')).toBe(true);
    expect(getFontDefinition('manrope')?.stack).toContain("'UnifyFont-manrope'");
  });

  it('injecte une règle @font-face versionnée par police importée et la retire au rechargement', () => {
    parseDesignSystemCatalog({
      themes: [],
      fonts: [
        {
          key: 'manrope',
          label: 'Manrope',
          category: 'latin',
          builtIn: false,
          version: '3f2a9c1b7de4',
        },
        {
          key: 'geist',
          label: 'Geist',
          category: 'latin',
          builtIn: true,
          version: '1',
        },
      ],
    });

    const style = document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID);
    expect(style).not.toBeNull();
    const css = style?.textContent ?? '';
    expect(css).toContain('@font-face {');
    expect(css).toContain("font-family: 'UnifyFont-manrope';");
    expect(css).toContain(
      `src: url("${apiConfig.baseUrl}/api/v1/design-system/fonts/manrope/file?v=3f2a9c1b7de4") format("woff2");`,
    );
    expect(css).toContain('font-weight: 100 900;');
    expect(css).toContain('font-display: swap;');
    expect(css).not.toContain('UnifyFont-geist');

    const reloaded = parseDesignSystemCatalog({ themes: [], fonts: [] });
    expect(reloaded.status).toBe('applied');
    expect(document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID)?.textContent).toBe('');
    expect(isFontKey('manrope')).toBe(false);
    expect(document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID)?.textContent).not.toContain(
      'manrope',
    );
  });

  it('refuse un thème en mauvaise catégorie et liste les polices importées dans unknown-font', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'ok',
      fonts: [
        {
          key: 'manrope',
          label: 'Manrope',
          category: 'latin',
          builtIn: false,
          version: '3f2a9c1b7de4',
        },
      ],
      themes: [
        { key: 'ok', label: 'Valide', builtIn: false, isDefault: true, config: {} },
        {
          key: 'mauvaise-categorie',
          label: 'Mauvaise catégorie',
          builtIn: false,
          isDefault: false,
          config: { typography: { arabic: 'manrope' } },
        },
        {
          key: 'absente',
          label: 'Absente',
          builtIn: false,
          isDefault: false,
          config: { typography: { latin: 'absente' } },
        },
      ],
    });

    expect(result.status).toBe('applied');
    expect(result.catalog.themes.map((theme) => theme.key)).toEqual(['ok']);
    expect(result.issues).toEqual(
      expect.arrayContaining([
        expect.objectContaining({ code: 'font-category-mismatch', key: 'typography.arabic' }),
        expect.objectContaining({
          code: 'unknown-font',
          key: 'typography.latin',
        }),
      ]),
    );
    expect(result.issues.find((issue) => issue.code === 'unknown-font')?.message).toContain(
      'manrope',
    );
  });

  it('ignore les entrées de polices invalides avec diagnostic sans casser les thèmes valides', () => {
    const result = parseDesignSystemCatalog({
      defaultThemeKey: 'ok',
      fonts: [
        'pas un objet',
        { key: 'Manrope', label: 'Majuscule', category: 'latin', builtIn: false, version: 'v' },
        { key: 'manrope', label: 'Manrope', category: 'inconnue', builtIn: false, version: 'v' },
        { key: 'manrope', label: 'Manrope', category: 'latin', builtIn: false, version: 'v' },
        { key: 'manrope', label: 'Doublon', category: 'latin', builtIn: false, version: 'v' },
        { key: 'geist', label: 'Pirate', category: 'latin', builtIn: false, version: 'v' },
      ],
      themes: [
        {
          key: 'ok',
          label: 'Valide',
          builtIn: false,
          isDefault: true,
          config: { typography: { latin: 'manrope' } },
        },
      ],
    });

    expect(result.status).toBe('applied');
    expect(result.catalog.themes).toHaveLength(1);
    expect(result.catalog.fonts).toEqual([
      { key: 'manrope', label: 'Manrope', category: 'latin', builtIn: false, version: 'v' },
    ]);
    expect(result.issues.filter((issue) => issue.key.startsWith('fonts['))).toHaveLength(5);
    expect(result.issues.every((issue) => issue.code === 'invalid-type')).toBe(true);
  });

  it('ignore un champ fonts qui n’est pas une liste avec un diagnostic', () => {
    const result = parseDesignSystemCatalog({
      fonts: 'pas-une-liste',
      themes: [{ key: 'ok', label: 'Valide', builtIn: true, isDefault: true, config: {} }],
    });

    expect(result.status).toBe('applied');
    expect(result.catalog.themes).toHaveLength(1);
    expect(result.catalog.fonts).toEqual([]);
    expect(result.issues).toEqual([
      expect.objectContaining({ code: 'invalid-type', key: 'fonts' }),
    ]);
  });

  it('ignore un thème dont la police disparaît au rechargement du catalogue', () => {
    const theme = {
      key: 'manrope-theme',
      label: 'Manrope',
      builtIn: false,
      isDefault: true,
      config: { typography: { latin: 'manrope' } },
    };
    const first = parseDesignSystemCatalog({
      defaultThemeKey: 'manrope-theme',
      fonts: [
        {
          key: 'manrope',
          label: 'Manrope',
          category: 'latin',
          builtIn: false,
          version: 'v1',
        },
      ],
      themes: [theme],
    });
    expect(first.catalog.themes).toHaveLength(1);

    const second = parseDesignSystemCatalog({
      defaultThemeKey: 'manrope-theme',
      themes: [theme],
    });

    expect(second.status).toBe('invalid');
    expect(second.catalog).toEqual(EMPTY_DESIGN_SYSTEM_CATALOG);
    expect(second.issues).toEqual([
      expect.objectContaining({ code: 'unknown-font', key: 'typography.latin' }),
    ]);
    expect(isFontKey('manrope')).toBe(false);
  });
});

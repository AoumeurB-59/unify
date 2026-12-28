import { describe, expect, it, vi } from 'vitest';
import {
  DESIGN_SYSTEM_CATALOG_PATH,
  DESIGN_SYSTEM_THEMES_PATH,
  DesignSystemApiError,
  HttpDesignSystemApi,
  parseDesignSystemCatalogResponse,
  parseDesignSystemFont,
  parseDesignSystemTheme,
  parseDesignSystemThemeList,
  type DesignSystemFont,
  type DesignSystemTheme,
  type FetchLike,
} from './designSystem';

const THEME: DesignSystemTheme = {
  key: 'ocean',
  label: 'Océan',
  builtIn: true,
  isDefault: false,
  config: { schemaVersion: 1, shape: { radius: 0.5 } },
};

const FONT: DesignSystemFont = {
  key: 'manrope',
  label: 'Manrope',
  category: 'latin',
  builtIn: false,
  version: '3f2a9c1b7de4',
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('parsing des thèmes du design system', () => {
  it('lit un thème et une liste de thèmes valides', () => {
    expect(parseDesignSystemTheme(THEME)).toEqual(THEME);
    expect(parseDesignSystemThemeList([THEME])).toEqual([THEME]);
  });

  it('lit un catalogue public avec clé par défaut nulle ou absente', () => {
    expect(parseDesignSystemCatalogResponse({ defaultThemeKey: 'ocean', themes: [THEME] })).toEqual(
      { defaultThemeKey: 'ocean', themes: [THEME] },
    );
    expect(parseDesignSystemCatalogResponse({ defaultThemeKey: null, themes: [] })).toEqual({
      defaultThemeKey: null,
      themes: [],
    });
  });

  it('lit les polices d’un catalogue enrichi et reste rétrocompatible sans champ fonts', () => {
    expect(parseDesignSystemFont(FONT)).toEqual(FONT);
    expect(
      parseDesignSystemCatalogResponse({
        defaultThemeKey: 'ocean',
        themes: [THEME],
        fonts: [FONT],
      }),
    ).toEqual({ defaultThemeKey: 'ocean', themes: [THEME], fonts: [FONT] });
    expect(() => parseDesignSystemFont({ ...FONT, category: 'cyrillique' })).toThrow(
      DesignSystemApiError,
    );
    expect(() => parseDesignSystemFont({ ...FONT, version: 1 })).toThrow(DesignSystemApiError);
    expect(
      parseDesignSystemCatalogResponse({
        defaultThemeKey: null,
        themes: [],
        fonts: [
          FONT,
          { ...FONT, key: 'Bad_Key' },
          { ...FONT, key: 'autre', category: 'cyrillique' },
          'pas un objet',
        ],
      }),
    ).toEqual({ defaultThemeKey: null, themes: [], fonts: [FONT] });
    expect(
      parseDesignSystemCatalogResponse({ defaultThemeKey: null, themes: [], fonts: {} }),
    ).toEqual({ defaultThemeKey: null, themes: [] });
  });

  it('rejette les formes invalides', () => {
    expect(() => parseDesignSystemTheme(null)).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemTheme({ ...THEME, key: 42 })).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemTheme({ ...THEME, label: null })).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemTheme({ ...THEME, builtIn: 'oui' })).toThrow(
      DesignSystemApiError,
    );
    expect(() => parseDesignSystemTheme({ ...THEME, isDefault: 1 })).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemTheme({ ...THEME, config: [] })).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemTheme({ ...THEME, config: null })).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemThemeList({})).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemThemeList([THEME, 'invalide'])).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemCatalogResponse('texte')).toThrow(DesignSystemApiError);
    expect(() => parseDesignSystemCatalogResponse({ defaultThemeKey: 42, themes: [] })).toThrow(
      DesignSystemApiError,
    );
    expect(() => parseDesignSystemCatalogResponse({ defaultThemeKey: null, themes: {} })).toThrow(
      DesignSystemApiError,
    );
  });
});

describe('HttpDesignSystemApi', () => {
  it('consulte le catalogue public sans jeton', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(
        jsonResponse({ defaultThemeKey: 'ocean', themes: [THEME], fonts: [FONT] }),
      );
    const api = new HttpDesignSystemApi('http://api.test/', fetchImpl);

    const catalog = await api.getCatalog();

    expect(catalog).toEqual({ defaultThemeKey: 'ocean', themes: [THEME], fonts: [FONT] });
    expect(fetchImpl).toHaveBeenCalledWith(`http://api.test${DESIGN_SYSTEM_CATALOG_PATH}`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
    });
  });

  it('liste les thèmes d’administration avec le jeton', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse([THEME]));
    const api = new HttpDesignSystemApi('http://api.test', fetchImpl);

    const themes = await api.listThemes('jeton-admin');

    expect(themes).toEqual([THEME]);
    expect(fetchImpl).toHaveBeenCalledWith(`http://api.test${DESIGN_SYSTEM_THEMES_PATH}`, {
      method: 'GET',
      headers: { Accept: 'application/json', Authorization: 'Bearer jeton-admin' },
    });
  });

  it('importe un thème en POST avec le corps attendu', async () => {
    const created: DesignSystemTheme = {
      key: '00000000-0000-7000-8000-000000000099',
      label: 'Thème perso',
      builtIn: false,
      isDefault: false,
      config: { schemaVersion: 1, shape: { radius: 1 } },
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(created, 201));
    const api = new HttpDesignSystemApi('http://api.test', fetchImpl);

    const result = await api.importTheme('jeton-admin', {
      label: 'Thème perso',
      config: created.config,
    });

    expect(result).toEqual(created);
    expect(fetchImpl).toHaveBeenCalledWith(`http://api.test${DESIGN_SYSTEM_THEMES_PATH}`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jeton-admin',
      },
      body: JSON.stringify({ label: 'Thème perso', config: created.config }),
    });
  });

  it('expose les erreurs API typées avec statut, code et détails', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'Champs invalides',
          details: [{ field: 'label', code: 'REQUIRED' }],
        },
        400,
      ),
    );
    const api = new HttpDesignSystemApi('http://api.test', fetchImpl);

    await expect(api.importTheme('jeton', { label: '', config: {} })).rejects.toMatchObject({
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'label', code: 'REQUIRED' }],
    });
  });

  it('expose le code de conflit et le statut 403', async () => {
    const conflict = new HttpDesignSystemApi(
      'http://api.test',
      vi
        .fn<FetchLike>()
        .mockResolvedValue(jsonResponse({ code: 'THEME_LABEL_ALREADY_EXISTS' }, 409)),
    );
    await expect(
      conflict.importTheme('jeton', { label: 'Océan', config: {} }),
    ).rejects.toMatchObject({ status: 409, code: 'THEME_LABEL_ALREADY_EXISTS', details: [] });

    const forbidden = new HttpDesignSystemApi(
      'http://api.test',
      vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ code: 'ACCESS_DENIED' }, 403)),
    );
    await expect(forbidden.listThemes('jeton')).rejects.toMatchObject({
      status: 403,
      code: 'ACCESS_DENIED',
    });
  });

  it('gère un corps d’erreur non JSON et une réponse invalide', async () => {
    const plainError = new HttpDesignSystemApi(
      'http://api.test',
      vi.fn<FetchLike>().mockResolvedValue(new Response('indisponible', { status: 503 })),
    );
    await expect(plainError.getCatalog()).rejects.toMatchObject({
      status: 503,
      code: null,
      details: [],
    });

    const badPayload = new HttpDesignSystemApi(
      'http://api.test',
      vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ themes: 'non' })),
    );
    await expect(badPayload.getCatalog()).rejects.toMatchObject({
      status: null,
      code: null,
    });
  });

  it('supprime un thème en DELETE sans corps et encode la clé', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new HttpDesignSystemApi('http://api.test/', fetchImpl);

    await expect(api.deleteTheme('jeton-admin', 'theme perso/1')).resolves.toBeUndefined();

    expect(fetchImpl).toHaveBeenCalledWith(
      `http://api.test${DESIGN_SYSTEM_THEMES_PATH}/theme%20perso%2F1`,
      {
        method: 'DELETE',
        headers: { Accept: 'application/json', Authorization: 'Bearer jeton-admin' },
      },
    );
  });

  it('désigne le thème par défaut en PUT sur /default', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new HttpDesignSystemApi('http://api.test', fetchImpl);

    await expect(api.setDefaultTheme('jeton-admin', 'ocean')).resolves.toBeUndefined();

    expect(fetchImpl).toHaveBeenCalledWith(
      `http://api.test${DESIGN_SYSTEM_THEMES_PATH}/ocean/default`,
      {
        method: 'PUT',
        headers: { Accept: 'application/json', Authorization: 'Bearer jeton-admin' },
      },
    );
  });

  it('expose les erreurs typées de suppression et de changement de défaut', async () => {
    const cases = [
      { status: 409, code: 'THEME_BUILT_IN' },
      { status: 409, code: 'THEME_DEFAULT' },
      { status: 404, code: 'DESIGN_SYSTEM_THEME_NOT_FOUND' },
      { status: 403, code: 'ACCESS_DENIED' },
      { status: 401, code: 'UNAUTHENTICATED' },
    ] as const;

    for (const { status, code } of cases) {
      const api = new HttpDesignSystemApi(
        'http://api.test',
        vi
          .fn<FetchLike>()
          .mockImplementation(() => Promise.resolve(jsonResponse({ code }, status))),
      );
      await expect(api.deleteTheme('jeton', 'ocean')).rejects.toMatchObject({ status, code });
      await expect(api.setDefaultTheme('jeton', 'ocean')).rejects.toMatchObject({ status, code });
    }
  });

  it('signale une erreur sans code JSON lors d’une suppression refusée', async () => {
    const api = new HttpDesignSystemApi(
      'http://api.test',
      vi.fn<FetchLike>().mockResolvedValue(new Response('refus', { status: 500 })),
    );

    await expect(api.deleteTheme('jeton', 'ocean')).rejects.toMatchObject({
      status: 500,
      code: null,
      details: [],
    });
    await expect(api.setDefaultTheme('jeton', 'ocean')).rejects.toMatchObject({
      status: 500,
      code: null,
      details: [],
    });
  });
});

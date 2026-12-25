import { describe, expect, it, vi } from 'vitest';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import {
  DESIGN_SYSTEM_OVERRIDE_FILE,
  DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS,
  loadDesignSystemConfig,
  parseDesignSystemOverrideJson,
  type FetchLike,
} from './loader';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function hangingFetch(): FetchLike {
  return vi.fn(() => new Promise<Response>(() => undefined));
}

describe('chargement de la surcharge JSON', () => {
  it('charge et applique une surcharge valide depuis la racine du build', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(
        jsonResponse({
          typography: { latin: 'inter', baseSize: 18 },
          shape: { radius: 1 },
          light: { brand: { primary: '#1E3A8A' } },
        }),
      ),
    );

    const result = await loadDesignSystemConfig({ fetchImpl });

    expect(result.status).toBe('applied');
    expect(result.issues).toEqual([]);
    expect(result.config.typography.latin).toBe('inter');
    expect(result.config.typography.baseSize).toBe(18);
    expect(result.config.shape.radius).toBe(1);
    expect(result.config.light.brand.primary).toBe('#1E3A8A');
    expect(result.config.light.brand.onPrimary).toBe('#FFFFFF');
    expect(result.config.dark).toEqual(DEFAULT_DESIGN_SYSTEM.dark);
    expect(fetchImpl).toHaveBeenCalledTimes(1);
    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBe(`/${DESIGN_SYSTEM_OVERRIDE_FILE}`);
    expect(init?.signal).toBeInstanceOf(AbortSignal);
    expect(DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS).toBeGreaterThan(0);
  });

  it('utilise l’URL et le délai fournis', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(jsonResponse({ shape: { radius: 1 } })),
    );

    const result = await loadDesignSystemConfig({
      fetchImpl,
      url: '/base/design-system.json',
      timeoutMs: 200,
    });

    expect(result.status).toBe('applied');
    expect(fetchImpl.mock.calls[0]?.[0]).toBe('/base/design-system.json');
  });

  it('applique silencieusement les défauts en cas de 404', async () => {
    const fetchImpl = vi.fn<FetchLike>(() => Promise.resolve(new Response(null, { status: 404 })));

    const result = await loadDesignSystemConfig({ fetchImpl });

    expect(result).toEqual({
      config: DEFAULT_DESIGN_SYSTEM,
      status: 'missing',
      issues: [],
    });
  });

  it('applique silencieusement les défauts en cas d’erreur réseau ou HTTP', async () => {
    const networkError = vi.fn<FetchLike>(() => Promise.reject(new TypeError('Failed to fetch')));
    const httpError = vi.fn<FetchLike>(() => Promise.resolve(new Response(null, { status: 500 })));

    await expect(loadDesignSystemConfig({ fetchImpl: networkError })).resolves.toEqual({
      config: DEFAULT_DESIGN_SYSTEM,
      status: 'unavailable',
      issues: [],
    });
    await expect(loadDesignSystemConfig({ fetchImpl: httpError })).resolves.toEqual({
      config: DEFAULT_DESIGN_SYSTEM,
      status: 'unavailable',
      issues: [],
    });
  });

  it('applique silencieusement les défauts lorsque le chargement dépasse le délai', async () => {
    const result = await loadDesignSystemConfig({
      fetchImpl: hangingFetch(),
      timeoutMs: 20,
    });

    expect(result).toEqual({
      config: DEFAULT_DESIGN_SYSTEM,
      status: 'timeout',
      issues: [],
    });
  });

  it('applique le délai à la lecture complète du corps de la réponse', async () => {
    const stalledResponse = {
      status: 200,
      ok: true,
      text: vi.fn(() => new Promise<string>(() => undefined)),
    } as unknown as Response;
    const fetchImpl = vi.fn<FetchLike>(() => Promise.resolve(stalledResponse));

    const result = await loadDesignSystemConfig({ fetchImpl, timeoutMs: 20 });

    expect(result).toEqual({
      config: DEFAULT_DESIGN_SYSTEM,
      status: 'timeout',
      issues: [],
    });
  });

  it('refuse un JSON malformé, applique les défauts et fournit un diagnostic', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(new Response('{ "shape": ', { status: 200 })),
    );

    const result = await loadDesignSystemConfig({ fetchImpl });

    expect(result.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(result.status).toBe('invalid');
    expect(result.issues).toEqual([expect.objectContaining({ code: 'malformed-json', key: '$' })]);
  });

  it('refuse en bloc une surcharge incohérente et expose les clés et ratios', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(
        jsonResponse({
          shape: { radius: 1 },
          light: { neutral: { text: '#AAAAAA' } },
          inconnu: true,
        }),
      ),
    );

    const result = await loadDesignSystemConfig({ fetchImpl });

    expect(result.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(result.status).toBe('invalid');
    expect(result.issues).toEqual([
      expect.objectContaining({ code: 'unknown-key', key: 'inconnu' }),
    ]);
  });

  it('refuse une surcharge aux contrastes insuffisants et retourne les défauts', async () => {
    const fetchImpl = vi.fn<FetchLike>(() =>
      Promise.resolve(
        jsonResponse({
          shape: { radius: 1 },
          light: { neutral: { text: '#AAAAAA' } },
        }),
      ),
    );

    const result = await loadDesignSystemConfig({ fetchImpl });

    expect(result.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(result.status).toBe('invalid');
    expect(result.issues.length).toBeGreaterThan(0);
    expect(result.issues[0]).toMatchObject({
      code: 'insufficient-contrast',
      key: 'light.neutral.text',
      minimum: 4.5,
    });
    expect(result.issues[0]?.ratio).toBeLessThan(4.5);
  });

  it('analyse un texte JSON directement', () => {
    expect(parseDesignSystemOverrideJson('{"shape":{"radius":1}}')).toMatchObject({
      status: 'applied',
      issues: [],
    });
    expect(parseDesignSystemOverrideJson('pas du json')).toMatchObject({
      status: 'invalid',
      issues: [expect.objectContaining({ code: 'malformed-json' })],
    });
    expect(parseDesignSystemOverrideJson('[]')).toMatchObject({
      status: 'invalid',
      issues: [expect.objectContaining({ code: 'invalid-root', key: '$' })],
    });
  });
});

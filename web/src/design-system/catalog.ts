import { apiConfig } from '../api/config';
import { fetchTextWithTimeout, type FetchLike } from './loader';
import { resolveDesignSystemOverride } from './resolve';
import type {
  DesignSystemCatalog,
  DesignSystemCatalogLoadResult,
  DesignSystemCatalogTheme,
  DesignSystemIssue,
} from './types';

export const DESIGN_SYSTEM_CATALOG_PATH = '/api/v1/design-system/catalog';
export const DESIGN_SYSTEM_CATALOG_TIMEOUT_MS = 1500;

export const EMPTY_DESIGN_SYSTEM_CATALOG: DesignSystemCatalog = {
  defaultThemeKey: null,
  themes: [],
};

export interface LoadDesignSystemCatalogOptions {
  url?: string;
  fetchImpl?: FetchLike;
  timeoutMs?: number;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function catalogUrl(): string {
  return `${apiConfig.baseUrl}${DESIGN_SYSTEM_CATALOG_PATH}`;
}

function invalidCatalog(issues: DesignSystemIssue[]): DesignSystemCatalogLoadResult {
  return { catalog: EMPTY_DESIGN_SYSTEM_CATALOG, status: 'invalid', issues };
}

function invalidEnvelope(key: string, message: string): DesignSystemCatalogLoadResult {
  return invalidCatalog([{ code: 'invalid-root', key, message }]);
}

function hasValidMetadata(entry: Record<string, unknown>): boolean {
  return (
    typeof entry.key === 'string' &&
    entry.key.trim().length > 0 &&
    typeof entry.label === 'string' &&
    entry.label.trim().length > 0 &&
    typeof entry.builtIn === 'boolean' &&
    typeof entry.isDefault === 'boolean'
  );
}

function parseTheme(
  entry: unknown,
  index: number,
  issues: DesignSystemIssue[],
): DesignSystemCatalogTheme | null {
  if (!isRecord(entry) || !hasValidMetadata(entry)) {
    issues.push({
      code: 'invalid-type',
      key: `themes[${String(index)}]`,
      message: 'Thème ignoré : métadonnées du catalogue invalides',
    });
    return null;
  }
  const resolution = resolveDesignSystemOverride(entry.config);
  if (!resolution.accepted) {
    issues.push(...resolution.issues);
    return null;
  }
  return {
    key: entry.key as string,
    label: (entry.label as string).trim(),
    builtIn: entry.builtIn as boolean,
    isDefault: entry.isDefault as boolean,
    config: resolution.config,
  };
}

function resolveDefaultThemeKey(
  declared: unknown,
  themes: readonly DesignSystemCatalogTheme[],
): string | null {
  if (typeof declared === 'string' && themes.some((theme) => theme.key === declared)) {
    return declared;
  }
  return themes.find((theme) => theme.isDefault)?.key ?? null;
}

/** Valide une réponse brute du catalogue public : chaque thème invalide est ignoré. */
export function parseDesignSystemCatalog(raw: unknown): DesignSystemCatalogLoadResult {
  if (!isRecord(raw)) {
    return invalidEnvelope('$', 'Le catalogue du design system doit être un objet JSON');
  }
  if (!Array.isArray(raw.themes)) {
    return invalidEnvelope(
      'themes',
      'Le catalogue du design system doit contenir une liste de thèmes',
    );
  }
  if (
    raw.defaultThemeKey !== undefined &&
    raw.defaultThemeKey !== null &&
    typeof raw.defaultThemeKey !== 'string'
  ) {
    return invalidEnvelope('defaultThemeKey', 'La clé du thème par défaut doit être une chaîne');
  }
  const issues: DesignSystemIssue[] = [];
  const themes: DesignSystemCatalogTheme[] = [];
  raw.themes.forEach((entry, index) => {
    const theme = parseTheme(entry, index, issues);
    if (theme !== null) {
      themes.push(theme);
    }
  });
  const catalog: DesignSystemCatalog = {
    defaultThemeKey: resolveDefaultThemeKey(raw.defaultThemeKey, themes),
    themes,
  };
  const status = themes.length === 0 && issues.length > 0 ? 'invalid' : 'applied';
  return { catalog, status, issues };
}

export function parseDesignSystemCatalogJson(text: string): DesignSystemCatalogLoadResult {
  let raw: unknown;
  try {
    raw = JSON.parse(text);
  } catch {
    return invalidCatalog([
      {
        code: 'malformed-json',
        key: '$',
        message: 'Le catalogue du design system n’est pas un JSON valide',
      },
    ]);
  }
  return parseDesignSystemCatalog(raw);
}

export async function loadDesignSystemCatalog(
  options: LoadDesignSystemCatalogOptions = {},
): Promise<DesignSystemCatalogLoadResult> {
  const url = options.url ?? catalogUrl();
  const timeoutMs = options.timeoutMs ?? DESIGN_SYSTEM_CATALOG_TIMEOUT_MS;
  const fetchImpl: FetchLike = options.fetchImpl ?? globalThis.fetch.bind(globalThis);
  const outcome = await fetchTextWithTimeout(
    fetchImpl,
    url,
    timeoutMs,
    'Design system catalog timeout',
  );
  if (outcome.status === 'ok') {
    return parseDesignSystemCatalogJson(outcome.text);
  }
  if (outcome.status === 'timeout') {
    return { catalog: EMPTY_DESIGN_SYSTEM_CATALOG, status: 'timeout', issues: [] };
  }
  return { catalog: EMPTY_DESIGN_SYSTEM_CATALOG, status: 'unavailable', issues: [] };
}

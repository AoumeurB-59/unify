import { apiConfig } from '../api/config';
import { FONT_CATALOG, applyCatalogFonts, isFontCategory, isValidFontKeySyntax } from './fonts';
import { fetchTextWithTimeout, type FetchLike } from './loader';
import { resolveDesignSystemOverride } from './resolve';
import type {
  DesignSystemCatalog,
  DesignSystemCatalogFont,
  DesignSystemCatalogLoadResult,
  DesignSystemCatalogTheme,
  DesignSystemIssue,
} from './types';

export const DESIGN_SYSTEM_CATALOG_PATH = '/api/v1/design-system/catalog';
export const DESIGN_SYSTEM_CATALOG_TIMEOUT_MS = 1500;

export const EMPTY_DESIGN_SYSTEM_CATALOG: DesignSystemCatalog = {
  defaultThemeKey: null,
  themes: [],
  fonts: [],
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

function fontIssue(index: number, message: string): DesignSystemIssue {
  return { code: 'invalid-type', key: `fonts[${String(index)}]`, message };
}

function hasValidFontMetadata(entry: Record<string, unknown>): entry is Record<string, unknown> & {
  key: string;
  label: string;
  category: 'latin' | 'arabic' | 'mono';
  builtIn: boolean;
  version: string;
} {
  return (
    typeof entry.key === 'string' &&
    isValidFontKeySyntax(entry.key) &&
    typeof entry.label === 'string' &&
    entry.label.trim().length > 0 &&
    isFontCategory(entry.category) &&
    typeof entry.builtIn === 'boolean' &&
    typeof entry.version === 'string' &&
    entry.version.trim().length > 0
  );
}

function parseCatalogFont(
  entry: unknown,
  index: number,
  issues: DesignSystemIssue[],
  seenKeys: Set<string>,
): DesignSystemCatalogFont | null {
  if (!isRecord(entry)) {
    issues.push(fontIssue(index, 'Police ignorée : entrée du catalogue invalide'));
    return null;
  }
  if (!hasValidFontMetadata(entry)) {
    issues.push(fontIssue(index, 'Police ignorée : métadonnées de la police invalides'));
    return null;
  }
  if (seenKeys.has(entry.key)) {
    issues.push(fontIssue(index, `Police ignorée : clé en double « ${entry.key} »`));
    return null;
  }
  if (entry.builtIn) {
    const builtIn = Object.hasOwn(FONT_CATALOG, entry.key) ? FONT_CATALOG[entry.key] : undefined;
    if (builtIn?.category !== entry.category) {
      issues.push(fontIssue(index, `Police livrée inconnue ou incohérente « ${entry.key} »`));
      return null;
    }
  } else if (Object.hasOwn(FONT_CATALOG, entry.key)) {
    issues.push(
      fontIssue(index, `Police ignorée : la clé « ${entry.key} » appartient aux polices livrées`),
    );
    return null;
  }
  seenKeys.add(entry.key);
  return {
    key: entry.key,
    label: entry.label.trim(),
    category: entry.category,
    builtIn: entry.builtIn,
    version: entry.version.trim(),
  };
}

function parseCatalogFonts(
  rawFonts: unknown,
  issues: DesignSystemIssue[],
): DesignSystemCatalogFont[] {
  if (rawFonts === undefined) {
    return [];
  }
  if (!Array.isArray(rawFonts)) {
    issues.push({
      code: 'invalid-type',
      key: 'fonts',
      message: 'Le catalogue du design system doit contenir une liste de polices',
    });
    return [];
  }
  const fonts: DesignSystemCatalogFont[] = [];
  const seenKeys = new Set<string>();
  rawFonts.forEach((entry, index) => {
    const font = parseCatalogFont(entry, index, issues, seenKeys);
    if (font !== null) {
      fonts.push(font);
    }
  });
  return fonts;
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

/** Valide une réponse brute du catalogue public : chaque thème ou police invalide est ignoré. */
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
  const fonts = parseCatalogFonts(raw.fonts, issues);
  // Les polices dynamiques doivent être enregistrées avant de valider les thèmes.
  applyCatalogFonts(fonts);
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
    fonts,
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

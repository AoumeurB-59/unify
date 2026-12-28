import { apiConfig } from '../api/config';
import type { DesignSystemCatalogFont, FontCategory, FontDefinition, FontKey } from './types';

/**
 * Catalogue des polices livrées auto-hébergées. Les clés sont les identifiants
 * acceptés dans la configuration ; chaque police est chargée par un paquet
 * installé avec l'application (aucun CDN).
 */
export const FONT_CATALOG: Record<string, FontDefinition> = {
  geist: {
    key: 'geist',
    label: 'Geist',
    category: 'latin',
    stack: "'Geist Variable', 'Geist', 'Segoe UI', system-ui, -apple-system, sans-serif",
    weights: [400, 500, 600, 700],
  },
  inter: {
    key: 'inter',
    label: 'Inter',
    category: 'latin',
    stack: "'Inter Variable', 'Inter', 'Segoe UI', system-ui, -apple-system, sans-serif",
    weights: [400, 500, 600, 700],
  },
  'ibm-plex-sans-arabic': {
    key: 'ibm-plex-sans-arabic',
    label: 'IBM Plex Sans Arabic',
    category: 'arabic',
    stack: "'IBM Plex Sans Arabic', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif",
    weights: [400, 500, 600, 700],
  },
  'noto-sans-arabic': {
    key: 'noto-sans-arabic',
    label: 'Noto Sans Arabic',
    category: 'arabic',
    stack: "'Noto Sans Arabic', 'Noto Naskh Arabic', 'Segoe UI', Tahoma, Arial, sans-serif",
    weights: [400, 500, 600, 700],
  },
  cairo: {
    key: 'cairo',
    label: 'Cairo',
    category: 'arabic',
    stack: "'Cairo Variable', 'Cairo', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif",
    weights: [400, 500, 600, 700],
  },
  'geist-mono': {
    key: 'geist-mono',
    label: 'Geist Mono',
    category: 'mono',
    stack:
      "'Geist Mono Variable', 'Geist Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace",
    weights: [400, 500, 600, 700],
  },
};

export const FONT_KEYS_BY_CATEGORY: Record<FontCategory, readonly FontKey[]> = {
  latin: ['geist', 'inter'],
  arabic: ['ibm-plex-sans-arabic', 'noto-sans-arabic', 'cairo'],
  mono: ['geist-mono'],
};

export const SUPPORTED_HEADING_WEIGHTS: readonly number[] = [400, 500, 600, 700];

export const DESIGN_SYSTEM_FONT_FACE_STYLE_ID = 'unify-design-system-font-faces';

const FONT_KEY_PATTERN = /^[a-z0-9][a-z0-9-]*$/;
const FONT_KEY_MAX_LENGTH = 100;
const DYNAMIC_FONT_WEIGHTS: readonly number[] = [400, 500, 600, 700];

export const DYNAMIC_FONT_FALLBACKS: Record<FontCategory, string> = {
  latin: "'Geist Variable', 'Geist', 'Segoe UI', system-ui, -apple-system, sans-serif",
  arabic: "'IBM Plex Sans Arabic', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif",
  mono: "'Geist Mono Variable', 'Geist Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace",
};

export interface FontLookup {
  get: (key: string) => FontDefinition | undefined;
  keys: () => readonly string[];
}

const dynamicFonts = new Map<string, FontDefinition>();

export function isFontCategory(value: unknown): value is FontCategory {
  return value === 'latin' || value === 'arabic' || value === 'mono';
}

export function isValidFontKeySyntax(value: string): boolean {
  return value.length > 0 && value.length <= FONT_KEY_MAX_LENGTH && FONT_KEY_PATTERN.test(value);
}

export function dynamicFontFamily(key: string): string {
  return `UnifyFont-${key}`;
}

export function dynamicFontStack(key: string, category: FontCategory): string {
  return `'${dynamicFontFamily(key)}', ${DYNAMIC_FONT_FALLBACKS[category]}`;
}

export function fontFileUrl(key: string, version: string): string {
  return `${apiConfig.baseUrl}/api/v1/design-system/fonts/${encodeURIComponent(key)}/file?v=${encodeURIComponent(version)}`;
}

export function getFontDefinition(key: string): FontDefinition | undefined {
  if (Object.hasOwn(FONT_CATALOG, key)) {
    return FONT_CATALOG[key];
  }
  return dynamicFonts.get(key);
}

const DEFAULT_BUILT_IN_KEYS: Record<FontCategory, string> = {
  latin: 'geist',
  arabic: 'ibm-plex-sans-arabic',
  mono: 'geist-mono',
};

export function getFontDefinitionOrDefault(key: string, category: FontCategory): FontDefinition {
  const definition = getFontDefinition(key) ?? getFontDefinition(DEFAULT_BUILT_IN_KEYS[category]);
  if (definition === undefined) {
    throw new Error(`Police par défaut introuvable pour la catégorie ${category}`);
  }
  return definition;
}

export function getKnownFontKeys(): readonly string[] {
  return [...Object.keys(FONT_CATALOG), ...dynamicFonts.keys()];
}

export const BUILT_IN_FONT_LOOKUP: FontLookup = {
  get: (key) => (Object.hasOwn(FONT_CATALOG, key) ? FONT_CATALOG[key] : undefined),
  keys: () => Object.keys(FONT_CATALOG),
};

export const MERGED_FONT_LOOKUP: FontLookup = {
  get: (key) => getFontDefinition(key),
  keys: () => getKnownFontKeys(),
};

export function isFontKey(value: string): boolean {
  return getFontDefinition(value) !== undefined;
}

export function isFontKeyForCategory(value: string, category: FontCategory): boolean {
  return getFontDefinition(value)?.category === category;
}

function fontFaceRule(font: DesignSystemCatalogFont): string {
  return [
    '@font-face {',
    `  font-family: '${dynamicFontFamily(font.key)}';`,
    `  src: url("${fontFileUrl(font.key, font.version)}") format("woff2");`,
    '  font-weight: 100 900;',
    '  font-display: swap;',
    '}',
  ].join('\n');
}

function syncFontFaceSheet(fonts: readonly DesignSystemCatalogFont[]): void {
  if (typeof document === 'undefined') {
    return;
  }
  let style = document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID);
  if (style?.tagName.toLowerCase() !== 'style') {
    style = document.createElement('style');
    style.id = DESIGN_SYSTEM_FONT_FACE_STYLE_ID;
    document.head.appendChild(style);
  }
  style.textContent = fonts.map(fontFaceRule).join('\n');
}

/**
 * Fusionne les polices livrées et les polices dynamiques du catalogue public.
 * Les polices dynamiques reçoivent une famille générée `UnifyFont-<key>` et une
 * pile de repli par catégorie, sans pile fournie par l'utilisateur. Les polices
 * retirées du catalogue disparaissent du registre et de la feuille `@font-face`.
 */
export function applyCatalogFonts(fonts: readonly DesignSystemCatalogFont[]): void {
  dynamicFonts.clear();
  const stylesheetFonts: DesignSystemCatalogFont[] = [];
  for (const font of fonts) {
    if (font.builtIn) {
      continue;
    }
    if (!isValidFontKeySyntax(font.key) || !isFontCategory(font.category)) {
      continue;
    }
    if (Object.hasOwn(FONT_CATALOG, font.key) || dynamicFonts.has(font.key)) {
      continue;
    }
    if (typeof font.version !== 'string' || font.version.trim() === '') {
      continue;
    }
    dynamicFonts.set(font.key, {
      key: font.key,
      label: font.label.trim() === '' ? font.key : font.label.trim(),
      category: font.category,
      stack: dynamicFontStack(font.key, font.category),
      weights: DYNAMIC_FONT_WEIGHTS,
    });
    stylesheetFonts.push(font);
  }
  syncFontFaceSheet(stylesheetFonts);
}

/** Réinitialise le registre dynamique et retire la feuille `@font-face` (tests). */
export function resetFontRegistry(): void {
  dynamicFonts.clear();
  if (typeof document !== 'undefined') {
    document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID)?.remove();
  }
}

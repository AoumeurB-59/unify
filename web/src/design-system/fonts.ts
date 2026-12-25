import type { FontCategory, FontDefinition, FontKey } from './types';

/**
 * Catalogue fermé de polices auto-hébergées. Les clés sont les identifiants
 * acceptés dans la configuration ; chaque police est chargée par un paquet
 * installé avec l'application (aucun CDN).
 */
export const FONT_CATALOG: Record<FontKey, FontDefinition> = {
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

export function isFontKey(value: string): value is FontKey {
  return Object.hasOwn(FONT_CATALOG, value);
}

export function isFontKeyForCategory(value: string, category: FontCategory): boolean {
  return (FONT_KEYS_BY_CATEGORY[category] as readonly string[]).includes(value);
}

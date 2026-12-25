import { existsSync, readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { contrastRatio } from '../design-system/color';

// Les scripts npm Vitest s'exécutent depuis `web/` ; les ressources du thème sont dans `infra/`.
const THEME_DIR = resolve(process.cwd(), '../infra/keycloak/themes/unify/login');
const RESOURCES_DIR = join(THEME_DIR, 'resources');
const CSS_PATH = join(RESOURCES_DIR, 'css/unify.css');

function readThemeFile(...parts: string[]): string {
  return readFileSync(join(THEME_DIR, ...parts), 'utf8');
}

function cssBlock(css: string, selector: string): string {
  const start = css.indexOf(`${selector} {`);
  expect(start).toBeGreaterThanOrEqual(0);
  const end = css.indexOf('}', start);
  expect(end).toBeGreaterThan(start);
  return css.slice(start, end);
}

function customProperties(block: string): Record<string, string> {
  const result: Record<string, string> = {};
  for (const line of block.split('\n')) {
    const trimmed = line.trim();
    if (!trimmed.startsWith('--')) {
      continue;
    }
    const separator = trimmed.indexOf(':');
    const name = trimmed.slice(0, separator).trim();
    const value = trimmed
      .slice(separator + 1)
      .replace(/;$/, '')
      .trim();
    result[name] = value;
  }
  return result;
}

const LIGHT_DEFAULTS: Record<string, string> = {
  '--color-background': '#F7F5F0',
  '--color-surface': '#FFFFFF',
  '--color-surface-muted': '#EFEBE3',
  '--color-text': '#1C1917',
  '--color-text-muted': '#57534E',
  '--color-border': '#E2DDD3',
  '--color-border-strong': '#8C8477',
  '--color-primary': '#4338CA',
  '--color-on-primary': '#FFFFFF',
  '--color-secondary': '#0F766E',
  '--color-on-secondary': '#FFFFFF',
  '--color-accent': '#9A3412',
  '--color-on-accent': '#FFFFFF',
  '--color-focus': '#4338CA',
  '--color-danger': '#B42318',
  '--color-danger-surface': '#FEF3F2',
  '--color-success': '#067647',
  '--color-success-surface': '#ECFDF3',
  '--color-warning': '#B54708',
  '--color-warning-surface': '#FFFAEB',
  '--color-info': '#175CD3',
  '--color-info-surface': '#EFF8FF',
  '--radius': '0.75rem',
};

const DARK_DEFAULTS: Record<string, string> = {
  '--color-background': '#121110',
  '--color-surface': '#1B1A18',
  '--color-surface-muted': '#262421',
  '--color-text': '#F5F3EF',
  '--color-text-muted': '#B8B2A7',
  '--color-border': '#35322D',
  '--color-border-strong': '#8A8478',
  '--color-primary': '#A5B4FC',
  '--color-on-primary': '#000000',
  '--color-secondary': '#5EEAD4',
  '--color-on-secondary': '#000000',
  '--color-accent': '#F0B27A',
  '--color-on-accent': '#000000',
  '--color-focus': '#A5B4FC',
  '--color-danger': '#FDA29B',
  '--color-danger-surface': '#3A1D1A',
  '--color-success': '#6CE9A6',
  '--color-success-surface': '#12331F',
  '--color-warning': '#FEC84B',
  '--color-warning-surface': '#3B2A08',
  '--color-info': '#93C5FD',
  '--color-info-surface': '#10243E',
};

const BRAND_TEXT_PAIRS = [
  ['--color-primary', '--color-on-primary'],
  ['--color-secondary', '--color-on-secondary'],
  ['--color-accent', '--color-on-accent'],
] as const;

const SEMANTIC_PAIRS = [
  ['--color-danger', '--color-danger-surface'],
  ['--color-success', '--color-success-surface'],
  ['--color-warning', '--color-warning-surface'],
  ['--color-info', '--color-info-surface'],
] as const;

const READABILITY_PAIRS: [string, string, number][] = [
  ['--color-text', '--color-background', 4.5],
  ['--color-text', '--color-surface', 4.5],
  ['--color-text', '--color-surface-muted', 4.5],
  ['--color-text-muted', '--color-background', 4.5],
  ['--color-text-muted', '--color-surface', 4.5],
  ['--color-text-muted', '--color-surface-muted', 4.5],
  ['--color-focus', '--color-background', 3],
  ['--color-focus', '--color-surface', 3],
  ['--color-border-strong', '--color-background', 3],
  ['--color-border-strong', '--color-surface', 3],
];

function colorPairRatio(
  properties: Record<string, string>,
  foreground: string,
  background: string,
): number {
  return contrastRatio(properties[foreground] ?? '', properties[background] ?? '');
}

describe('ressources statiques du thème de connexion Keycloak', () => {
  it('résout les feuilles de style, le logo et les polices auto-hébergées du thème', () => {
    const properties = readThemeFile('theme.properties');
    const stylesLine = /^styles=(.+)$/m.exec(properties)?.[1] ?? '';
    const styles = stylesLine.trim().split(/\s+/).filter(Boolean);
    expect(styles.length).toBeGreaterThan(0);
    for (const style of styles) {
      expect(existsSync(join(RESOURCES_DIR, style))).toBe(true);
    }
    expect(existsSync(join(RESOURCES_DIR, 'img/unify-logo.svg'))).toBe(true);
    expect(readThemeFile('template.ftl')).toContain('unify-logo.svg');
  });

  it('déclare Geist et IBM Plex Sans Arabic avec swap et des fichiers locaux existants', () => {
    const css = readFileSync(CSS_PATH, 'utf8');
    const fontFaces = [...css.matchAll(/@font-face\s*\{([^}]*)\}/g)].map((match) => match[1] ?? '');
    expect(fontFaces.length).toBeGreaterThan(0);

    for (const block of fontFaces) {
      expect(block).toMatch(/font-display:\s*swap\s*;/);
      const source = /url\(\s*['"]?([^'")]+)['"]?\s*\)/.exec(block)?.[1];
      expect(source).toBeTruthy();
      if (!source) {
        continue;
      }
      const resolved = resolve(dirname(CSS_PATH), source);
      expect(existsSync(resolved)).toBe(true);
      expect(resolved.startsWith(join(RESOURCES_DIR, 'fonts'))).toBe(true);
    }

    const declaresFace = (family: string, weight: string): boolean =>
      fontFaces.some(
        (block) =>
          new RegExp(`font-family:\\s*['"]?${family}['"]?\\s*;`).test(block) &&
          new RegExp(`font-weight:\\s*${weight}\\s*;`).test(block),
      );
    for (const weight of ['400', '500', '600']) {
      expect(declaresFace('Geist', weight)).toBe(true);
    }
    for (const weight of ['400', '500', '600', '700']) {
      expect(declaresFace('IBM Plex Sans Arabic', weight)).toBe(true);
    }

    expect(css).not.toMatch(/https?:\/\//i);
    expect(css).not.toContain('node_modules');
  });

  it('applique les défauts clairs et sombres, les bordures, le rayon et les contrastes AA', () => {
    const css = readFileSync(CSS_PATH, 'utf8');
    const light = customProperties(cssBlock(css, ':root'));
    const dark = customProperties(cssBlock(css, ':root.pf-v5-theme-dark'));

    for (const [name, value] of Object.entries(LIGHT_DEFAULTS)) {
      expect(light[name]).toBe(value);
    }
    for (const [name, value] of Object.entries(DARK_DEFAULTS)) {
      expect(dark[name]).toBe(value);
    }

    // Alias PatternFly ré-évalués par composant : ils doivent pointer sur les jalons Unify.
    expect(light['--pf-v5-global--Color--dark-100']).toBe('var(--color-text)');
    expect(light['--pf-v5-global--BorderColor--dark-100']).toBe('var(--color-border)');
    expect(light['--pf-v5-global--primary-color--dark-100']).toBe('var(--color-primary)');
    expect(light['--pf-v5-global--active-color--100']).toBe('var(--color-primary)');
    expect(light['--pf-v5-global--FontFamily--text']).toBe('var(--font-family-base)');

    for (const theme of [light, dark]) {
      for (const [foreground, background, minimum] of READABILITY_PAIRS) {
        expect(colorPairRatio(theme, foreground, background)).toBeGreaterThanOrEqual(minimum);
      }
      for (const [brand, onBrand] of BRAND_TEXT_PAIRS) {
        const background = theme[brand] ?? '';
        const foreground = theme[onBrand] ?? '';
        expect(background).toMatch(/^#[0-9A-F]{6}$/);
        const whiteContrast = contrastRatio(background, '#FFFFFF');
        const blackContrast = contrastRatio(background, '#000000');
        expect(foreground).toBe(whiteContrast >= blackContrast ? '#FFFFFF' : '#000000');
        expect(contrastRatio(background, foreground)).toBeGreaterThanOrEqual(4.5);
      }
      for (const [foreground, background] of SEMANTIC_PAIRS) {
        expect(colorPairRatio(theme, foreground, background)).toBeGreaterThanOrEqual(4.5);
      }
    }
  });

  it('applique la police arabe et le sens RTL au thème', () => {
    const css = readFileSync(CSS_PATH, 'utf8');
    expect(css).toMatch(/--font-family-arabic:[\s\S]*?'IBM Plex Sans Arabic'/);
    expect(css).toMatch(
      /html\[lang='ar'\][\s\S]*?--font-family-base:\s*var\(--font-family-arabic\)/,
    );
    expect(css).toMatch(/\[dir='rtl'\]/);
    expect(css).toMatch(/line-height:\s*1\.7/);
    expect(css).toMatch(/\.pf-v5-c-tile::before\s*\{[^}]*border-radius:\s*var\(--radius\)/);
  });
});

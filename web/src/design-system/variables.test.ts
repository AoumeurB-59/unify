import { afterEach, describe, expect, it } from 'vitest';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import { applyCatalogFonts, resetFontRegistry } from './fonts';
import { mergeDesignSystemOverride } from './resolve';
import { applyDesignSystemTokens, designSystemCssVariables } from './variables';

function variablesFor(
  config: Parameters<typeof designSystemCssVariables>[0],
  theme: Parameters<typeof designSystemCssVariables>[1],
  language: Parameters<typeof designSystemCssVariables>[2],
): Map<string, string> {
  return new Map(designSystemCssVariables(config, theme, language));
}

afterEach(() => {
  document.documentElement.removeAttribute('data-theme');
  document.documentElement.removeAttribute('style');
  resetFontRegistry();
});

describe('variables CSS du design system', () => {
  it('expose les tokens de palette claire en français', () => {
    const variables = variablesFor(DEFAULT_DESIGN_SYSTEM, 'light', 'fr');

    expect(variables.get('--color-background')).toBe('#F7F5F0');
    expect(variables.get('--color-surface')).toBe('#FFFFFF');
    expect(variables.get('--color-surface-muted')).toBe('#EFEBE3');
    expect(variables.get('--color-text')).toBe('#1C1917');
    expect(variables.get('--color-text-muted')).toBe('#57534E');
    expect(variables.get('--color-border')).toBe('#E2DDD3');
    expect(variables.get('--color-border-strong')).toBe('#8C8477');
    expect(variables.get('--color-primary')).toBe('#4338CA');
    expect(variables.get('--color-secondary')).toBe('#0F766E');
    expect(variables.get('--color-accent')).toBe('#9A3412');
    expect(variables.get('--color-on-primary')).toBe('#FFFFFF');
    expect(variables.get('--color-on-secondary')).toBe('#FFFFFF');
    expect(variables.get('--color-on-accent')).toBe('#FFFFFF');
    expect(variables.get('--color-focus')).toBe('#4338CA');
    expect(variables.get('--color-danger')).toBe('#B42318');
    expect(variables.get('--color-danger-surface')).toBe('#FEF3F2');
    expect(variables.get('--color-success')).toBe('#067647');
    expect(variables.get('--color-success-surface')).toBe('#ECFDF3');
    expect(variables.get('--color-warning')).toBe('#B54708');
    expect(variables.get('--color-warning-surface')).toBe('#FFFAEB');
    expect(variables.get('--color-info')).toBe('#175CD3');
    expect(variables.get('--color-info-surface')).toBe('#EFF8FF');
  });

  it('expose les tokens sombres, la police arabe et l’interlignage RTL', () => {
    const variables = variablesFor(DEFAULT_DESIGN_SYSTEM, 'dark', 'ar');

    expect(variables.get('--color-background')).toBe('#121110');
    expect(variables.get('--color-text')).toBe('#F5F3EF');
    expect(variables.get('--color-primary')).toBe('#A5B4FC');
    expect(variables.get('--color-on-primary')).toBe('#1E1B4B');
    expect(variables.get('--color-accent')).toBe('#F0B27A');
    expect(variables.get('--color-danger')).toBe('#FDA29B');
    expect(variables.get('--font-family-base')).toContain('IBM Plex Sans Arabic');
    expect(variables.get('--font-family-base')).toContain('Noto Sans Arabic');
    expect(variables.get('--line-height-base')).toBe('1.7');
  });

  it('sélectionne la police latine par défaut et laisse la police arabe en repli', () => {
    const variables = variablesFor(DEFAULT_DESIGN_SYSTEM, 'light', 'fr');

    expect(variables.get('--font-family-base')).toContain('Geist');
    expect(variables.get('--font-family-base')).toContain('Segoe UI');
    expect(variables.get('--font-family-latin')).toContain('Geist');
    expect(variables.get('--font-family-arabic')).toContain('IBM Plex Sans Arabic');
    expect(variables.get('--font-family-mono')).toContain('Geist Mono');
    expect(variables.get('--font-size-base')).toBe('16px');
    expect(variables.get('--font-weight-heading')).toBe('600');
    expect(variables.get('--line-height-base')).toBe('1.5');
    expect(variables.get('--radius')).toBe('0.75rem');
  });

  it('reflète une surcharge de typographie, de rayon et de palette', () => {
    const config = mergeDesignSystemOverride({
      typography: {
        latin: 'inter',
        arabic: 'cairo',
        mono: 'geist-mono',
        baseSize: 18,
        headingWeight: 500,
      },
      shape: { radius: 1 },
      light: { neutral: { background: '#FAFAF9' } },
    });

    expect(variablesFor(config, 'light', 'fr').get('--font-family-base')).toContain('Inter');
    expect(variablesFor(config, 'light', 'ar').get('--font-family-base')).toContain('Cairo');
    expect(variablesFor(config, 'light', 'fr').get('--font-size-base')).toBe('18px');
    expect(variablesFor(config, 'light', 'fr').get('--font-weight-heading')).toBe('500');
    expect(variablesFor(config, 'light', 'fr').get('--radius')).toBe('1rem');
    expect(variablesFor(config, 'light', 'fr').get('--color-background')).toBe('#FAFAF9');
  });

  it('applique les variables, le thème et color-scheme à la racine', () => {
    const root = document.documentElement;
    applyDesignSystemTokens(DEFAULT_DESIGN_SYSTEM, 'dark', 'ar');

    expect(root.dataset.theme).toBe('dark');
    expect(root.style.colorScheme).toBe('dark');
    expect(root.style.getPropertyValue('--color-background')).toBe('#121110');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('IBM Plex Sans Arabic');

    applyDesignSystemTokens(DEFAULT_DESIGN_SYSTEM, 'light', 'fr');
    expect(root.dataset.theme).toBe('light');
    expect(root.style.colorScheme).toBe('light');
    expect(root.style.getPropertyValue('--color-background')).toBe('#F7F5F0');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Segoe UI');
  });

  it('applique les piles des polices importées en clair comme en sombre, en français comme en arabe', () => {
    applyCatalogFonts([
      {
        key: 'manrope',
        label: 'Manrope',
        category: 'latin',
        builtIn: false,
        version: '3f2a9c1b7de4',
      },
      {
        key: 'nawar',
        label: 'Nawar',
        category: 'arabic',
        builtIn: false,
        version: 'abc123def456',
      },
      {
        key: 'code',
        label: 'Code',
        category: 'mono',
        builtIn: false,
        version: '0123456789ab',
      },
    ]);
    const config = mergeDesignSystemOverride({
      typography: { latin: 'manrope', arabic: 'nawar', mono: 'code' },
    });

    for (const theme of ['light', 'dark'] as const) {
      const french = variablesFor(config, theme, 'fr');
      expect(french.get('--font-family-base')).toContain("'UnifyFont-manrope'");
      expect(french.get('--font-family-base')).toContain('Segoe UI');
      expect(french.get('--font-family-latin')).toContain("'UnifyFont-manrope'");
      expect(french.get('--font-family-arabic')).toContain("'UnifyFont-nawar'");
      expect(french.get('--font-family-arabic')).toContain('Noto Sans Arabic');
      expect(french.get('--font-family-mono')).toContain("'UnifyFont-code'");
      expect(french.get('--font-family-mono')).toContain('monospace');

      const arabic = variablesFor(config, theme, 'ar');
      expect(arabic.get('--font-family-base')).toContain("'UnifyFont-nawar'");
      expect(arabic.get('--line-height-base')).toBe('1.7');
    }
  });

  it('retombe sur les piles par défaut si une configuration référence une police absente', () => {
    const config = mergeDesignSystemOverride({
      typography: { latin: 'absente', arabic: 'absente', mono: 'absente' },
    });

    const french = variablesFor(config, 'light', 'fr');
    expect(french.get('--font-family-latin')).toContain('Geist');
    expect(french.get('--font-family-arabic')).toContain('IBM Plex Sans Arabic');
    expect(french.get('--font-family-mono')).toContain('Geist Mono');
    expect(french.get('--font-family-base')).toContain('Geist');
  });

  it('utilise la pile latine et l’interlignage LTR pour l’anglais comme pour le français', () => {
    const english = variablesFor(DEFAULT_DESIGN_SYSTEM, 'light', 'en');

    expect(english.get('--font-family-base')).toContain('Geist');
    expect(english.get('--font-family-base')).not.toContain('Arabic');
    expect(english.get('--line-height-base')).toBe('1.5');
    expect(english).toEqual(variablesFor(DEFAULT_DESIGN_SYSTEM, 'light', 'fr'));
  });
});

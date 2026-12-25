import { describe, expect, it } from 'vitest';
import { contrastRatio } from './color';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import { mergeDesignSystemOverride, resolveDesignSystemOverride } from './resolve';

describe('résolution et fusion de la surcharge', () => {
  it('fusionne en profondeur une surcharge partielle avec les défauts', () => {
    const resolved = mergeDesignSystemOverride({
      shape: { radius: 1 },
      typography: { baseSize: 18 },
      light: { neutral: { text: '#111111' }, brand: { primary: '#1E3A8A' } },
    });

    expect(resolved.shape.radius).toBe(1);
    expect(resolved.typography.baseSize).toBe(18);
    expect(resolved.typography.latin).toBe(DEFAULT_DESIGN_SYSTEM.typography.latin);
    expect(resolved.typography.headingWeight).toBe(DEFAULT_DESIGN_SYSTEM.typography.headingWeight);
    expect(resolved.light.neutral.text).toBe('#111111');
    expect(resolved.light.neutral.background).toBe('#F7F5F0');
    expect(resolved.light.neutral.surfaceMuted).toBe('#EFEBE3');
    expect(resolved.light.semantic).toEqual(DEFAULT_DESIGN_SYSTEM.light.semantic);
    expect(resolved.light.brand.secondary).toBe('#0F766E');
    expect(resolved.dark).toEqual(DEFAULT_DESIGN_SYSTEM.dark);
  });

  it('dérive onPrimary/onSecondary/onAccent par luminance et focus depuis primary', () => {
    const resolved = mergeDesignSystemOverride({
      light: {
        brand: {
          primary: '#0B1F3A',
          secondary: '#A7F3D0',
          accent: '#FDE68A',
        },
      },
      dark: { brand: { primary: '#1E3A8A' } },
    });

    expect(resolved.light.brand.onPrimary).toBe('#FFFFFF');
    expect(resolved.light.brand.onSecondary).toBe('#000000');
    expect(resolved.light.brand.onAccent).toBe('#000000');
    expect(resolved.dark.brand.onPrimary).toBe('#FFFFFF');
    expect(resolved.dark.brand.onSecondary).toBe('#042F2E');
    expect(resolved.light.brand.focus).toBe('#0B1F3A');
    expect(resolved.dark.brand.focus).toBe('#1E3A8A');
  });

  it('conserve les couleurs dérivées surchargeables individuellement', () => {
    const resolved = mergeDesignSystemOverride({
      light: { brand: { primary: '#1E3A8A', onPrimary: '#F0F9FF', focus: '#B91C1C' } },
    });

    expect(resolved.light.brand.onPrimary).toBe('#F0F9FF');
    expect(resolved.light.brand.focus).toBe('#B91C1C');
    expect(resolved.dark).toEqual(DEFAULT_DESIGN_SYSTEM.dark);
  });

  it('refuse en bloc une surcharge invalide et retourne les défauts avec diagnostic', () => {
    const result = resolveDesignSystemOverride({
      shape: { radius: 1 },
      light: { neutral: { text: '#BBBBBB' } },
    });

    expect(result.accepted).toBe(false);
    expect(result.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(result.issues).toHaveLength(3);
    const contrastIssue = result.issues[0];
    expect(contrastIssue).toMatchObject({
      code: 'insufficient-contrast',
      key: 'light.neutral.text',
      comparedWith: 'light.neutral.background',
      minimum: 4.5,
    });
    expect(contrastIssue?.ratio).toBeLessThan(4.5);
    expect(contrastIssue?.ratio).toBeCloseTo(contrastRatio('#BBBBBB', '#F7F5F0'), 10);
    expect(contrastIssue?.message).toContain('light.neutral.text');
    expect(contrastIssue?.message).toContain('4.5:1');
  });

  it('rejette les erreurs de forme sans tenter de fusion partielle', () => {
    const result = resolveDesignSystemOverride({
      shape: { radius: 1 },
      typography: { latin: 'papyrus' },
    });

    expect(result.accepted).toBe(false);
    expect(result.config).toEqual(DEFAULT_DESIGN_SYSTEM);
    expect(result.issues).toEqual([
      expect.objectContaining({ code: 'unknown-font', key: 'typography.latin' }),
    ]);
  });

  it('accepte une surcharge vide ou un changement de typographie valide', () => {
    expect(resolveDesignSystemOverride({}).accepted).toBe(true);

    const result = resolveDesignSystemOverride({
      typography: { latin: 'inter', arabic: 'cairo', mono: 'geist-mono', headingWeight: 700 },
      shape: { radius: 0 },
      dark: { brand: { primary: '#818CF8' } },
    });

    expect(result.accepted).toBe(true);
    expect(result.issues).toEqual([]);
    expect(result.config.typography).toMatchObject({
      latin: 'inter',
      arabic: 'cairo',
      mono: 'geist-mono',
      headingWeight: 700,
    });
    expect(result.config.shape.radius).toBe(0);
    expect(result.config.dark.brand.onPrimary).toBe('#000000');
  });
});

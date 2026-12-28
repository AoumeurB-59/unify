import { afterEach, describe, expect, it } from 'vitest';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import { applyCatalogFonts, resetFontRegistry } from './fonts';
import { parseDesignSystemOverrideJson } from './loader';
import { mergeDesignSystemOverride } from './resolve';
import { validateDesignSystemConfig, validateDesignSystemOverride } from './validation';

afterEach(() => {
  resetFontRegistry();
});

describe('validation structurelle de la surcharge', () => {
  it('refuse une racine qui n’est pas un objet JSON', () => {
    for (const raw of [null, [], 'texte', 42, true]) {
      const result = validateDesignSystemOverride(raw);
      expect(result.valid).toBe(false);
      expect(result.issues).toEqual([expect.objectContaining({ code: 'invalid-root', key: '$' })]);
    }
  });

  it('signale toutes les clés inconnues avec leur chemin', () => {
    const result = validateDesignSystemOverride({
      extra: true,
      typography: { famille: 'x' },
      light: { brand: { red: '#FF0000' } },
      dark: { neutral: { outline: '#000000' } },
    });

    expect(result.valid).toBe(false);
    expect(result.issues.map((issue) => issue.key).sort()).toEqual([
      'dark.neutral.outline',
      'extra',
      'light.brand.red',
      'typography.famille',
    ]);
    expect(result.issues.every((issue) => issue.code === 'unknown-key')).toBe(true);
  });

  it('valide le champ de version de schéma facultatif', () => {
    expect(validateDesignSystemOverride({ schemaVersion: 1 }).valid).toBe(true);
    expect(validateDesignSystemOverride({ schemaVersion: 2 }).issues).toEqual([
      expect.objectContaining({ code: 'unsupported-schema-version', key: 'schemaVersion' }),
    ]);
    expect(validateDesignSystemOverride({ schemaVersion: '1' }).issues).toEqual([
      expect.objectContaining({ code: 'invalid-type', key: 'schemaVersion' }),
    ]);
  });

  it('refuse les couleurs non hexadécimales et les mauvais types', () => {
    const result = validateDesignSystemOverride({
      light: {
        brand: { primary: '#12345', secondary: 'teal' },
        neutral: { text: 42, background: '#FFF' },
        semantic: { danger: '#B4231' },
      },
      dark: { brand: { accent: '#GGGGGG' } },
    });

    expect(result.valid).toBe(false);
    const byKey = new Map(result.issues.map((issue) => [issue.key, issue]));
    expect(byKey.get('light.brand.primary')?.code).toBe('invalid-color');
    expect(byKey.get('light.brand.secondary')?.code).toBe('invalid-color');
    expect(byKey.get('light.neutral.text')?.code).toBe('invalid-type');
    expect(byKey.get('light.neutral.background')?.code).toBe('invalid-color');
    expect(byKey.get('light.semantic.danger')?.code).toBe('invalid-color');
    expect(byKey.get('dark.brand.accent')?.code).toBe('invalid-color');
  });

  it('accepte uniquement les polices du catalogue et de la bonne catégorie', () => {
    expect(
      validateDesignSystemOverride({
        typography: {
          latin: 'inter',
          arabic: 'cairo',
          mono: 'geist-mono',
        },
      }).valid,
    ).toBe(true);
    expect(validateDesignSystemOverride({ typography: { arabic: 'noto-sans-arabic' } }).valid).toBe(
      true,
    );

    const result = validateDesignSystemOverride({
      typography: {
        latin: 'papyrus',
        arabic: 'geist',
        mono: 'inter',
      },
    });
    expect(result.valid).toBe(false);
    expect(result.issues).toEqual([
      expect.objectContaining({ code: 'unknown-font', key: 'typography.latin' }),
      expect.objectContaining({ code: 'font-category-mismatch', key: 'typography.arabic' }),
      expect.objectContaining({ code: 'font-category-mismatch', key: 'typography.mono' }),
    ]);
    expect(result.issues[0]?.message).toContain('papyrus');
    expect(validateDesignSystemOverride({ typography: { latin: 12 } }).issues[0]?.code).toBe(
      'invalid-type',
    );
  });

  it('borne la taille de base, la graisse des titres et le rayon', () => {
    for (const baseSize of [12, 16, 24]) {
      expect(validateDesignSystemOverride({ typography: { baseSize } }).valid).toBe(true);
    }
    for (const baseSize of [11.9, 24.1]) {
      expect(validateDesignSystemOverride({ typography: { baseSize } }).issues[0]).toMatchObject({
        code: 'out-of-range',
        key: 'typography.baseSize',
      });
    }
    expect(
      validateDesignSystemOverride({ typography: { baseSize: '16' } }).issues[0],
    ).toMatchObject({
      code: 'invalid-type',
      key: 'typography.baseSize',
    });

    for (const headingWeight of [400, 500, 600, 700]) {
      expect(validateDesignSystemOverride({ typography: { headingWeight } }).valid).toBe(true);
    }
    expect(
      validateDesignSystemOverride({ typography: { headingWeight: 800 } }).issues[0],
    ).toMatchObject({
      code: 'unsupported-weight',
      key: 'typography.headingWeight',
    });
    expect(
      validateDesignSystemOverride({ typography: { headingWeight: '600' } }).issues[0],
    ).toMatchObject({ code: 'invalid-type', key: 'typography.headingWeight' });

    for (const radius of [0, 0.75, 2]) {
      expect(validateDesignSystemOverride({ shape: { radius } }).valid).toBe(true);
    }
    for (const radius of [-0.1, 2.1]) {
      expect(validateDesignSystemOverride({ shape: { radius } }).issues[0]).toMatchObject({
        code: 'out-of-range',
        key: 'shape.radius',
      });
    }
    expect(validateDesignSystemOverride({ shape: { radius: '1' } }).issues[0]).toMatchObject({
      code: 'invalid-type',
      key: 'shape.radius',
    });
    expect(validateDesignSystemOverride({ shape: { round: 1 } }).issues[0]).toMatchObject({
      code: 'unknown-key',
      key: 'shape.round',
    });
  });

  it('refuse les groupes qui ne sont pas des objets', () => {
    const result = validateDesignSystemOverride({
      typography: null,
      shape: [],
      light: 'light',
      dark: 3,
    });
    expect(result.issues.map((issue) => issue.key).sort()).toEqual([
      'dark',
      'light',
      'shape',
      'typography',
    ]);
    expect(result.issues.every((issue) => issue.code === 'invalid-type')).toBe(true);

    const nested = validateDesignSystemOverride({
      light: { brand: null, neutral: [], semantic: 'rouge' },
    });
    expect(nested.issues.map((issue) => issue.key).sort()).toEqual([
      'light.brand',
      'light.neutral',
      'light.semantic',
    ]);
    expect(nested.issues.every((issue) => issue.code === 'invalid-type')).toBe(true);
  });

  it('retourne la surcharge normalisée quand elle est valide', () => {
    const result = validateDesignSystemOverride({
      schemaVersion: 1,
      typography: { latin: 'inter' },
      shape: { radius: 1 },
      light: { brand: { primary: '#1E3A8A' } },
    });

    expect(result.valid).toBe(true);
    expect(result.issues).toEqual([]);
    expect(result.override).toEqual({
      schemaVersion: 1,
      typography: { latin: 'inter' },
      shape: { radius: 1 },
      light: { brand: { primary: '#1E3A8A' } },
    });
  });
});

describe('validation des thèmes contre le registre de polices fusionné', () => {
  it('accepte une police importée dans sa catégorie et refuse une mauvaise catégorie', () => {
    applyCatalogFonts([
      {
        key: 'manrope',
        label: 'Manrope',
        category: 'latin',
        builtIn: false,
        version: '3f2a9c1b7de4',
      },
    ]);

    const accepted = validateDesignSystemOverride({
      typography: { latin: 'manrope', arabic: 'cairo', mono: 'geist-mono' },
    });
    expect(accepted.valid).toBe(true);
    expect(accepted.override.typography).toEqual({
      latin: 'manrope',
      arabic: 'cairo',
      mono: 'geist-mono',
    });

    const mismatch = validateDesignSystemOverride({ typography: { arabic: 'manrope' } });
    expect(mismatch.valid).toBe(false);
    expect(mismatch.issues).toEqual([
      expect.objectContaining({ code: 'font-category-mismatch', key: 'typography.arabic' }),
    ]);
  });

  it('cite les polices importées dans la liste des polices connues du diagnostic', () => {
    applyCatalogFonts([
      {
        key: 'manrope',
        label: 'Manrope',
        category: 'latin',
        builtIn: false,
        version: '3f2a9c1b7de4',
      },
    ]);

    const result = validateDesignSystemOverride({ typography: { latin: 'absente' } });

    expect(result.issues).toEqual([
      expect.objectContaining({
        code: 'unknown-font',
        key: 'typography.latin',
      }),
    ]);
    expect(result.issues[0]?.message).toContain('manrope');
    expect(result.issues[0]?.message).toContain('geist');
  });

  it('garde la surcharge de déploiement validée contre les seules polices livrées', () => {
    applyCatalogFonts([
      {
        key: 'manrope',
        label: 'Manrope',
        category: 'latin',
        builtIn: false,
        version: '3f2a9c1b7de4',
      },
    ]);

    expect(validateDesignSystemOverride({ typography: { latin: 'manrope' } }).valid).toBe(true);
    const deployment = parseDesignSystemOverrideJson(
      JSON.stringify({ typography: { latin: 'manrope' } }),
    );
    expect(deployment.status).toBe('invalid');
    expect(deployment.issues).toEqual([
      expect.objectContaining({ code: 'unknown-font', key: 'typography.latin' }),
    ]);
    expect(
      parseDesignSystemOverrideJson(JSON.stringify({ typography: { latin: 'geist' } })).status,
    ).toBe('applied');
  });
});

describe('validation des contrastes WCAG AA', () => {
  it('accepte les défauts et une surcharge valide', () => {
    expect(validateDesignSystemConfig(DEFAULT_DESIGN_SYSTEM)).toEqual([]);
    const config = mergeDesignSystemOverride({
      light: { brand: { primary: '#5B21B6' }, neutral: { surface: '#FFFDF9' } },
    });
    expect(validateDesignSystemConfig(config)).toEqual([]);
  });

  it('signale les contrastes insuffisants avec clés, ratios et minima', () => {
    const config = mergeDesignSystemOverride({
      light: {
        neutral: { borderStrong: '#F0ECE5' },
        brand: { focus: '#F7F5F0', onPrimary: '#4338CA' },
        semantic: { dangerSurface: '#B42318' },
      },
      dark: { neutral: { text: '#101010' } },
    });

    const issues = validateDesignSystemConfig(config);
    const find = (key: string, comparedWith: string) =>
      issues.find((issue) => issue.key === key && issue.comparedWith === comparedWith);

    const border = find('light.neutral.borderStrong', 'light.neutral.background');
    expect(border).toMatchObject({
      code: 'insufficient-contrast',
      key: 'light.neutral.borderStrong',
      comparedWith: 'light.neutral.background',
      minimum: 3,
    });
    expect(border?.ratio).toBeLessThan(3);
    expect(border?.message).toContain('light.neutral.borderStrong');
    expect(border?.message).toContain('light.neutral.background');

    const focus = find('light.brand.focus', 'light.neutral.surface');
    expect(focus).toMatchObject({ minimum: 3 });
    expect(focus?.ratio).toBeLessThan(3);

    const onPrimary = find('light.brand.onPrimary', 'light.brand.primary');
    expect(onPrimary).toMatchObject({ minimum: 4.5 });
    expect(onPrimary?.ratio).toBeCloseTo(1, 5);

    const danger = find('light.semantic.danger', 'light.semantic.dangerSurface');
    expect(danger).toMatchObject({ minimum: 4.5 });
    expect(danger?.ratio).toBeCloseTo(1, 5);

    const darkText = find('dark.neutral.text', 'dark.neutral.background');
    expect(darkText).toMatchObject({ minimum: 4.5 });
    expect(darkText?.ratio).toBeLessThan(4.5);
  });
});

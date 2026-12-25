import { describe, expect, it } from 'vitest';
import { contrastRatio } from './color';
import { DEFAULT_DESIGN_SYSTEM, DEFAULT_TYPOGRAPHY, DEFAULT_SHAPE } from './defaults';
import type { ThemeTokens } from './types';
import { validateDesignSystemConfig } from './validation';

const LIGHT_PALETTE: ThemeTokens = {
  brand: {
    primary: '#4338CA',
    secondary: '#0F766E',
    accent: '#9A3412',
    onPrimary: '#FFFFFF',
    onSecondary: '#FFFFFF',
    onAccent: '#FFFFFF',
    focus: '#4338CA',
  },
  neutral: {
    background: '#F7F5F0',
    surface: '#FFFFFF',
    surfaceMuted: '#EFEBE3',
    text: '#1C1917',
    textMuted: '#57534E',
    border: '#E2DDD3',
    borderStrong: '#8C8477',
  },
  semantic: {
    danger: '#B42318',
    dangerSurface: '#FEF3F2',
    success: '#067647',
    successSurface: '#ECFDF3',
    warning: '#B54708',
    warningSurface: '#FFFAEB',
    info: '#175CD3',
    infoSurface: '#EFF8FF',
  },
};

const DARK_PALETTE: ThemeTokens = {
  brand: {
    primary: '#A5B4FC',
    secondary: '#5EEAD4',
    accent: '#F0B27A',
    onPrimary: '#1E1B4B',
    onSecondary: '#042F2E',
    onAccent: '#3B1F05',
    focus: '#A5B4FC',
  },
  neutral: {
    background: '#121110',
    surface: '#1B1A18',
    surfaceMuted: '#262421',
    text: '#F5F3EF',
    textMuted: '#B8B2A7',
    border: '#35322D',
    borderStrong: '#8A8478',
  },
  semantic: {
    danger: '#FDA29B',
    dangerSurface: '#3A1D1A',
    success: '#6CE9A6',
    successSurface: '#12331F',
    warning: '#FEC84B',
    warningSurface: '#3B2A08',
    info: '#93C5FD',
    infoSurface: '#10243E',
  },
};

describe('défauts « Papier & Encre »', () => {
  it('porte les palettes claire et sombre explicites exactes de la spec', () => {
    expect(DEFAULT_DESIGN_SYSTEM.light).toEqual(LIGHT_PALETTE);
    expect(DEFAULT_DESIGN_SYSTEM.dark).toEqual(DARK_PALETTE);
  });

  it('porte la typographie et la forme par défaut', () => {
    expect(DEFAULT_DESIGN_SYSTEM.typography).toEqual(DEFAULT_TYPOGRAPHY);
    expect(DEFAULT_DESIGN_SYSTEM.shape).toEqual(DEFAULT_SHAPE);
    expect(DEFAULT_TYPOGRAPHY).toEqual({
      latin: 'geist',
      arabic: 'ibm-plex-sans-arabic',
      mono: 'geist-mono',
      baseSize: 16,
      headingWeight: 600,
    });
    expect(DEFAULT_SHAPE).toEqual({ radius: 0.75 });
  });

  it('respecte les seuils WCAG AA sur toutes les combinaisons critiques', () => {
    expect(validateDesignSystemConfig(DEFAULT_DESIGN_SYSTEM)).toEqual([]);

    for (const palette of [DEFAULT_DESIGN_SYSTEM.light, DEFAULT_DESIGN_SYSTEM.dark]) {
      const { neutral, brand, semantic } = palette;
      for (const surface of [neutral.background, neutral.surface, neutral.surfaceMuted]) {
        expect(contrastRatio(neutral.text, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(neutral.textMuted, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(brand.primary, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(brand.secondary, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(brand.accent, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(semantic.danger, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(semantic.success, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(semantic.warning, surface)).toBeGreaterThanOrEqual(4.5);
        expect(contrastRatio(semantic.info, surface)).toBeGreaterThanOrEqual(4.5);
      }
      expect(contrastRatio(semantic.danger, semantic.dangerSurface)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(semantic.success, semantic.successSurface)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(semantic.warning, semantic.warningSurface)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(semantic.info, semantic.infoSurface)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(brand.onPrimary, brand.primary)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(brand.onSecondary, brand.secondary)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(brand.onAccent, brand.accent)).toBeGreaterThanOrEqual(4.5);
      expect(contrastRatio(neutral.borderStrong, neutral.background)).toBeGreaterThanOrEqual(3);
      expect(contrastRatio(neutral.borderStrong, neutral.surface)).toBeGreaterThanOrEqual(3);
      expect(contrastRatio(brand.focus, neutral.background)).toBeGreaterThanOrEqual(3);
      expect(contrastRatio(brand.focus, neutral.surface)).toBeGreaterThanOrEqual(3);
    }
  });
});

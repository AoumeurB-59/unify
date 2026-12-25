import type { ResolvedDesignSystem, ShapeTokens, ThemeTokens, TypographyTokens } from './types';

export const DESIGN_SYSTEM_SCHEMA_VERSION = 1;

export const DEFAULT_TYPOGRAPHY: TypographyTokens = {
  latin: 'geist',
  arabic: 'ibm-plex-sans-arabic',
  mono: 'geist-mono',
  baseSize: 16,
  headingWeight: 600,
};

export const DEFAULT_SHAPE: ShapeTokens = {
  radius: 0.75,
};

export const DEFAULT_LIGHT_TOKENS: ThemeTokens = {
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

export const DEFAULT_DARK_TOKENS: ThemeTokens = {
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

export const DEFAULT_DESIGN_SYSTEM: ResolvedDesignSystem = {
  typography: DEFAULT_TYPOGRAPHY,
  shape: DEFAULT_SHAPE,
  light: DEFAULT_LIGHT_TOKENS,
  dark: DEFAULT_DARK_TOKENS,
};

import { DEFAULT_TYPOGRAPHY } from './defaults';
import { getFontDefinition } from './fonts';
import type { DesignSystemLanguage, ResolvedDesignSystem, ThemeName, ThemeTokens } from './types';

export type CssVariable = [name: string, value: string];

const PALETTE_VARIABLES: readonly [string, (tokens: ThemeTokens) => string][] = [
  ['--color-background', (tokens) => tokens.neutral.background],
  ['--color-surface', (tokens) => tokens.neutral.surface],
  ['--color-surface-muted', (tokens) => tokens.neutral.surfaceMuted],
  ['--color-text', (tokens) => tokens.neutral.text],
  ['--color-text-muted', (tokens) => tokens.neutral.textMuted],
  ['--color-border', (tokens) => tokens.neutral.border],
  ['--color-border-strong', (tokens) => tokens.neutral.borderStrong],
  ['--color-primary', (tokens) => tokens.brand.primary],
  ['--color-secondary', (tokens) => tokens.brand.secondary],
  ['--color-accent', (tokens) => tokens.brand.accent],
  ['--color-on-primary', (tokens) => tokens.brand.onPrimary],
  ['--color-on-secondary', (tokens) => tokens.brand.onSecondary],
  ['--color-on-accent', (tokens) => tokens.brand.onAccent],
  ['--color-focus', (tokens) => tokens.brand.focus],
  ['--color-danger', (tokens) => tokens.semantic.danger],
  ['--color-danger-surface', (tokens) => tokens.semantic.dangerSurface],
  ['--color-success', (tokens) => tokens.semantic.success],
  ['--color-success-surface', (tokens) => tokens.semantic.successSurface],
  ['--color-warning', (tokens) => tokens.semantic.warning],
  ['--color-warning-surface', (tokens) => tokens.semantic.warningSurface],
  ['--color-info', (tokens) => tokens.semantic.info],
  ['--color-info-surface', (tokens) => tokens.semantic.infoSurface],
];

function fontStack(key: string, fallbackKey: string): string {
  return getFontDefinition(key)?.stack ?? getFontDefinition(fallbackKey)?.stack ?? 'sans-serif';
}

function typographyVariables(
  config: ResolvedDesignSystem,
  language: DesignSystemLanguage,
): CssVariable[] {
  const { typography } = config;
  const latinStack = fontStack(typography.latin, DEFAULT_TYPOGRAPHY.latin);
  const arabicStack = fontStack(typography.arabic, DEFAULT_TYPOGRAPHY.arabic);
  const monoStack = fontStack(typography.mono, DEFAULT_TYPOGRAPHY.mono);
  return [
    ['--font-family-base', language === 'ar' ? arabicStack : latinStack],
    ['--font-family-latin', latinStack],
    ['--font-family-arabic', arabicStack],
    ['--font-family-mono', monoStack],
    ['--font-size-base', `${String(typography.baseSize)}px`],
    ['--font-weight-heading', String(typography.headingWeight)],
    ['--letter-spacing-heading', '-0.02em'],
    ['--line-height-base', language === 'ar' ? '1.7' : '1.5'],
  ];
}

export function designSystemCssVariables(
  config: ResolvedDesignSystem,
  theme: ThemeName,
  language: DesignSystemLanguage,
): CssVariable[] {
  const palette = config[theme];
  return [
    ...PALETTE_VARIABLES.map(([name, read]): CssVariable => [name, read(palette)]),
    ...typographyVariables(config, language),
    ['--radius', `${String(config.shape.radius)}rem`],
  ];
}

export function applyDesignSystemTokens(
  config: ResolvedDesignSystem,
  theme: ThemeName,
  language: DesignSystemLanguage,
  root: HTMLElement = document.documentElement,
): void {
  root.dataset.theme = theme;
  root.style.colorScheme = theme;
  for (const [name, value] of designSystemCssVariables(config, theme, language)) {
    root.style.setProperty(name, value);
  }
}

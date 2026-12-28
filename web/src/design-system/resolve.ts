import { deriveOnColor } from './color';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import type {
  BrandOverride,
  BrandTokens,
  DesignSystemIssue,
  DesignSystemOverride,
  ResolvedDesignSystem,
  ThemeOverride,
  ThemeTokens,
} from './types';
import {
  validateDesignSystemConfig,
  validateDesignSystemOverride,
  type ValidationOptions,
} from './validation';

function resolveOnToken(
  baseColor: string,
  colorChanged: boolean,
  explicit: string | undefined,
  fallback: string,
): string {
  if (explicit !== undefined) {
    return explicit;
  }
  return colorChanged ? deriveOnColor(baseColor) : fallback;
}

function resolveBrandTokens(base: BrandTokens, override?: BrandOverride): BrandTokens {
  const resolved: BrandTokens = { ...base, ...override };
  const primaryChanged = override?.primary !== undefined;
  resolved.onPrimary = resolveOnToken(
    resolved.primary,
    primaryChanged,
    override?.onPrimary,
    base.onPrimary,
  );
  resolved.onSecondary = resolveOnToken(
    resolved.secondary,
    override?.secondary !== undefined,
    override?.onSecondary,
    base.onSecondary,
  );
  resolved.onAccent = resolveOnToken(
    resolved.accent,
    override?.accent !== undefined,
    override?.onAccent,
    base.onAccent,
  );
  resolved.focus = override?.focus ?? (primaryChanged ? resolved.primary : base.focus);
  return resolved;
}

function resolveThemeTokens(base: ThemeTokens, override?: ThemeOverride): ThemeTokens {
  return {
    brand: resolveBrandTokens(base.brand, override?.brand),
    neutral: { ...base.neutral, ...override?.neutral },
    semantic: { ...base.semantic, ...override?.semantic },
  };
}

export function mergeDesignSystemOverride(
  override: DesignSystemOverride = {},
): ResolvedDesignSystem {
  return {
    typography: { ...DEFAULT_DESIGN_SYSTEM.typography, ...override.typography },
    shape: { ...DEFAULT_DESIGN_SYSTEM.shape, ...override.shape },
    light: resolveThemeTokens(DEFAULT_DESIGN_SYSTEM.light, override.light),
    dark: resolveThemeTokens(DEFAULT_DESIGN_SYSTEM.dark, override.dark),
  };
}

export interface OverrideResolution {
  config: ResolvedDesignSystem;
  accepted: boolean;
  issues: DesignSystemIssue[];
}

export function resolveDesignSystemOverride(
  raw: unknown,
  options: ValidationOptions = {},
): OverrideResolution {
  const validation = validateDesignSystemOverride(raw, options);
  if (!validation.valid) {
    return { config: DEFAULT_DESIGN_SYSTEM, accepted: false, issues: validation.issues };
  }
  const config = mergeDesignSystemOverride(validation.override);
  const issues = validateDesignSystemConfig(config);
  if (issues.length > 0) {
    return { config: DEFAULT_DESIGN_SYSTEM, accepted: false, issues };
  }
  return { config, accepted: true, issues: [] };
}

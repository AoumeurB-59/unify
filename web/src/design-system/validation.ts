import { contrastRatio, isHexColor } from './color';
import { DESIGN_SYSTEM_SCHEMA_VERSION } from './defaults';
import { MERGED_FONT_LOOKUP, SUPPORTED_HEADING_WEIGHTS, type FontLookup } from './fonts';
import type {
  BrandOverride,
  DesignSystemIssue,
  DesignSystemOverride,
  FontKey,
  NeutralOverride,
  ResolvedDesignSystem,
  SemanticOverride,
  ShapeOverride,
  ThemeOverride,
  ThemeTokens,
  TypographyOverride,
} from './types';

export const BASE_SIZE_RANGE = { min: 12, max: 24 } as const;
export const RADIUS_RANGE = { min: 0, max: 2 } as const;

const TOP_LEVEL_KEYS = ['schemaVersion', 'typography', 'shape', 'light', 'dark'] as const;
const THEME_KEYS = ['brand', 'neutral', 'semantic'] as const;
const BRAND_KEYS: readonly (keyof BrandOverride)[] = [
  'primary',
  'secondary',
  'accent',
  'onPrimary',
  'onSecondary',
  'onAccent',
  'focus',
];
const NEUTRAL_KEYS: readonly (keyof NeutralOverride)[] = [
  'background',
  'surface',
  'surfaceMuted',
  'text',
  'textMuted',
  'border',
  'borderStrong',
];
const SEMANTIC_KEYS: readonly (keyof SemanticOverride)[] = [
  'danger',
  'dangerSurface',
  'success',
  'successSurface',
  'warning',
  'warningSurface',
  'info',
  'infoSurface',
];
const TYPOGRAPHY_KEYS = ['latin', 'arabic', 'mono', 'baseSize', 'headingWeight'] as const;
const FONT_FIELDS = ['latin', 'arabic', 'mono'] as const;

export interface ValidationResult {
  valid: boolean;
  override: DesignSystemOverride;
  issues: DesignSystemIssue[];
}

export interface ValidationOptions {
  fonts?: FontLookup;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

function issue(
  code: DesignSystemIssue['code'],
  key: string,
  message: string,
  params?: Record<string, string | number>,
): DesignSystemIssue {
  return params === undefined ? { code, key, message } : { code, key, message, params };
}

function collectUnknownKeys(
  record: Record<string, unknown>,
  allowed: readonly string[],
  path: string,
  issues: DesignSystemIssue[],
): void {
  for (const key of Object.keys(record)) {
    if (!allowed.includes(key)) {
      const keyPath = path.length > 0 ? `${path}.${key}` : key;
      issues.push(issue('unknown-key', keyPath, `Clé inconnue : ${keyPath}`));
    }
  }
}

function validateHexFields<K extends string>(
  record: Record<string, unknown>,
  keys: readonly K[],
  path: string,
  issues: DesignSystemIssue[],
): Partial<Record<K, string>> {
  const values: Partial<Record<K, string>> = {};
  for (const key of keys) {
    if (!Object.hasOwn(record, key)) {
      continue;
    }
    const keyPath = `${path}.${key}`;
    const value = record[key];
    if (typeof value !== 'string') {
      issues.push(
        issue('invalid-type', keyPath, `${keyPath} doit être une chaîne hexadécimale`, {
          expected: 'hex-string',
        }),
      );
      continue;
    }
    if (!isHexColor(value)) {
      issues.push(issue('invalid-color', keyPath, `${keyPath} doit respecter le format #RRGGBB`));
      continue;
    }
    values[key] = value;
  }
  return values;
}

function validateColorGroup<K extends string>(
  raw: unknown,
  path: string,
  keys: readonly K[],
  issues: DesignSystemIssue[],
): Partial<Record<K, string>> | undefined {
  if (raw === undefined) {
    return undefined;
  }
  if (!isRecord(raw)) {
    issues.push(issue('invalid-type', path, `${path} doit être un objet`, { expected: 'object' }));
    return undefined;
  }
  collectUnknownKeys(raw, keys, path, issues);
  return validateHexFields(raw, keys, path, issues);
}

function validateBrand(raw: unknown, path: string, issues: DesignSystemIssue[]) {
  return validateColorGroup(raw, path, BRAND_KEYS, issues);
}

function validateNeutral(raw: unknown, path: string, issues: DesignSystemIssue[]) {
  return validateColorGroup(raw, path, NEUTRAL_KEYS, issues);
}

function validateSemantic(raw: unknown, path: string, issues: DesignSystemIssue[]) {
  return validateColorGroup(raw, path, SEMANTIC_KEYS, issues);
}

function validateThemeOverride(
  raw: unknown,
  path: string,
  issues: DesignSystemIssue[],
): ThemeOverride | undefined {
  if (raw === undefined) {
    return undefined;
  }
  if (!isRecord(raw)) {
    issues.push(issue('invalid-type', path, `${path} doit être un objet`, { expected: 'object' }));
    return undefined;
  }
  collectUnknownKeys(raw, THEME_KEYS, path, issues);
  const result: ThemeOverride = {};
  const brand = validateBrand(raw.brand, `${path}.brand`, issues);
  if (brand !== undefined) {
    result.brand = brand;
  }
  const neutral = validateNeutral(raw.neutral, `${path}.neutral`, issues);
  if (neutral !== undefined) {
    result.neutral = neutral;
  }
  const semantic = validateSemantic(raw.semantic, `${path}.semantic`, issues);
  if (semantic !== undefined) {
    result.semantic = semantic;
  }
  return result;
}

function validateFontField(
  record: Record<string, unknown>,
  field: (typeof FONT_FIELDS)[number],
  issues: DesignSystemIssue[],
  fonts: FontLookup,
): FontKey | undefined {
  if (!Object.hasOwn(record, field)) {
    return undefined;
  }
  const keyPath = `typography.${field}`;
  const value = record[field];
  if (typeof value !== 'string') {
    issues.push(
      issue('invalid-type', keyPath, `${keyPath} doit être une clé de police`, {
        expected: 'font-key',
      }),
    );
    return undefined;
  }
  const definition = fonts.get(value);
  if (definition === undefined) {
    const known = fonts.keys().join(', ');
    issues.push(
      issue(
        'unknown-font',
        keyPath,
        `${keyPath} : police inconnue « ${value} » (catalogue : ${known})`,
        { value, known },
      ),
    );
    return undefined;
  }
  if (definition.category !== field) {
    issues.push(
      issue(
        'font-category-mismatch',
        keyPath,
        `${keyPath} : la police « ${value} » n'appartient pas à la catégorie ${field}`,
        { value, category: field },
      ),
    );
    return undefined;
  }
  return value;
}

function validateBoundedNumber(
  record: Record<string, unknown>,
  key: string,
  path: string,
  range: { readonly min: number; readonly max: number },
  issues: DesignSystemIssue[],
): number | undefined {
  if (!Object.hasOwn(record, key)) {
    return undefined;
  }
  const keyPath = `${path}.${key}`;
  const value = record[key];
  if (!isFiniteNumber(value)) {
    issues.push(
      issue('invalid-type', keyPath, `${keyPath} doit être un nombre`, {
        expected: 'number',
      }),
    );
    return undefined;
  }
  if (value < range.min || value > range.max) {
    issues.push(
      issue(
        'out-of-range',
        keyPath,
        `${keyPath} doit être compris entre ${String(range.min)} et ${String(range.max)}`,
        { min: range.min, max: range.max },
      ),
    );
    return undefined;
  }
  return value;
}

function validateHeadingWeight(
  record: Record<string, unknown>,
  issues: DesignSystemIssue[],
): number | undefined {
  if (!Object.hasOwn(record, 'headingWeight')) {
    return undefined;
  }
  const keyPath = 'typography.headingWeight';
  const value = record.headingWeight;
  if (!isFiniteNumber(value)) {
    issues.push(
      issue('invalid-type', keyPath, `${keyPath} doit être un nombre`, {
        expected: 'number',
      }),
    );
    return undefined;
  }
  if (!SUPPORTED_HEADING_WEIGHTS.includes(value)) {
    issues.push(
      issue(
        'unsupported-weight',
        keyPath,
        `${keyPath} doit être parmi ${SUPPORTED_HEADING_WEIGHTS.join(', ')}`,
        { weights: SUPPORTED_HEADING_WEIGHTS.join(', ') },
      ),
    );
    return undefined;
  }
  return value;
}

function validateTypography(
  raw: unknown,
  issues: DesignSystemIssue[],
  fonts: FontLookup,
): TypographyOverride | undefined {
  if (raw === undefined) {
    return undefined;
  }
  if (!isRecord(raw)) {
    issues.push(
      issue('invalid-type', 'typography', 'typography doit être un objet', {
        expected: 'object',
      }),
    );
    return undefined;
  }
  collectUnknownKeys(raw, TYPOGRAPHY_KEYS, 'typography', issues);
  const result: TypographyOverride = {};
  for (const field of FONT_FIELDS) {
    const value = validateFontField(raw, field, issues, fonts);
    if (value !== undefined) {
      result[field] = value;
    }
  }
  const baseSize = validateBoundedNumber(raw, 'baseSize', 'typography', BASE_SIZE_RANGE, issues);
  if (baseSize !== undefined) {
    result.baseSize = baseSize;
  }
  const headingWeight = validateHeadingWeight(raw, issues);
  if (headingWeight !== undefined) {
    result.headingWeight = headingWeight;
  }
  return result;
}

function validateShape(raw: unknown, issues: DesignSystemIssue[]): ShapeOverride | undefined {
  if (raw === undefined) {
    return undefined;
  }
  if (!isRecord(raw)) {
    issues.push(
      issue('invalid-type', 'shape', 'shape doit être un objet', {
        expected: 'object',
      }),
    );
    return undefined;
  }
  collectUnknownKeys(raw, ['radius'], 'shape', issues);
  const result: ShapeOverride = {};
  const radius = validateBoundedNumber(raw, 'radius', 'shape', RADIUS_RANGE, issues);
  if (radius !== undefined) {
    result.radius = radius;
  }
  return result;
}

function validateSchemaVersion(
  raw: Record<string, unknown>,
  override: DesignSystemOverride,
  issues: DesignSystemIssue[],
): void {
  if (!Object.hasOwn(raw, 'schemaVersion')) {
    return;
  }
  const value = raw.schemaVersion;
  if (!isFiniteNumber(value)) {
    issues.push(
      issue('invalid-type', 'schemaVersion', 'schemaVersion doit être un nombre', {
        expected: 'number',
      }),
    );
    return;
  }
  if (value !== DESIGN_SYSTEM_SCHEMA_VERSION) {
    issues.push(
      issue(
        'unsupported-schema-version',
        'schemaVersion',
        `Version de schéma non prise en charge : ${String(value)} (attendu ${String(DESIGN_SYSTEM_SCHEMA_VERSION)})`,
        { value, expected: DESIGN_SYSTEM_SCHEMA_VERSION },
      ),
    );
    return;
  }
  override.schemaVersion = value;
}

export function validateDesignSystemOverride(
  raw: unknown,
  options: ValidationOptions = {},
): ValidationResult {
  const issues: DesignSystemIssue[] = [];
  if (!isRecord(raw)) {
    issues.push(issue('invalid-root', '$', 'La surcharge doit être un objet JSON'));
    return { valid: false, override: {}, issues };
  }
  const fonts = options.fonts ?? MERGED_FONT_LOOKUP;
  collectUnknownKeys(raw, TOP_LEVEL_KEYS, '', issues);
  const override: DesignSystemOverride = {};
  validateSchemaVersion(raw, override, issues);
  const typography = validateTypography(raw.typography, issues, fonts);
  if (typography !== undefined) {
    override.typography = typography;
  }
  const shape = validateShape(raw.shape, issues);
  if (shape !== undefined) {
    override.shape = shape;
  }
  const light = validateThemeOverride(raw.light, 'light', issues);
  if (light !== undefined) {
    override.light = light;
  }
  const dark = validateThemeOverride(raw.dark, 'dark', issues);
  if (dark !== undefined) {
    override.dark = dark;
  }
  return { valid: issues.length === 0, override, issues };
}

export interface ContrastCheck {
  foregroundKey: string;
  foreground: string;
  backgroundKey: string;
  background: string;
  minimum: number;
}

interface NamedColor {
  key: string;
  value: string;
}

function surfaceForegroundChecks(themeName: string, theme: ThemeTokens): ContrastCheck[] {
  const prefix = `${themeName}.`;
  const surfaces: NamedColor[] = [
    { key: `${prefix}neutral.background`, value: theme.neutral.background },
    { key: `${prefix}neutral.surface`, value: theme.neutral.surface },
    { key: `${prefix}neutral.surfaceMuted`, value: theme.neutral.surfaceMuted },
  ];
  const foregrounds: NamedColor[] = [
    { key: `${prefix}neutral.text`, value: theme.neutral.text },
    { key: `${prefix}neutral.textMuted`, value: theme.neutral.textMuted },
    { key: `${prefix}brand.primary`, value: theme.brand.primary },
    { key: `${prefix}brand.secondary`, value: theme.brand.secondary },
    { key: `${prefix}brand.accent`, value: theme.brand.accent },
    { key: `${prefix}semantic.danger`, value: theme.semantic.danger },
    { key: `${prefix}semantic.success`, value: theme.semantic.success },
    { key: `${prefix}semantic.warning`, value: theme.semantic.warning },
    { key: `${prefix}semantic.info`, value: theme.semantic.info },
  ];
  return foregrounds.flatMap((foreground) =>
    surfaces.map((background) => ({
      foregroundKey: foreground.key,
      foreground: foreground.value,
      backgroundKey: background.key,
      background: background.value,
      minimum: 4.5,
    })),
  );
}

function semanticSurfaceChecks(themeName: string, theme: ThemeTokens): ContrastCheck[] {
  const prefix = `${themeName}.semantic.`;
  return (
    [
      ['danger', 'dangerSurface'],
      ['success', 'successSurface'],
      ['warning', 'warningSurface'],
      ['info', 'infoSurface'],
    ] as const
  ).map(([foreground, background]) => ({
    foregroundKey: `${prefix}${foreground}`,
    foreground: theme.semantic[foreground],
    backgroundKey: `${prefix}${background}`,
    background: theme.semantic[background],
    minimum: 4.5,
  }));
}

function brandAndStructuralChecks(themeName: string, theme: ThemeTokens): ContrastCheck[] {
  const prefix = `${themeName}.`;
  return [
    {
      foregroundKey: `${prefix}brand.onPrimary`,
      foreground: theme.brand.onPrimary,
      backgroundKey: `${prefix}brand.primary`,
      background: theme.brand.primary,
      minimum: 4.5,
    },
    {
      foregroundKey: `${prefix}brand.onSecondary`,
      foreground: theme.brand.onSecondary,
      backgroundKey: `${prefix}brand.secondary`,
      background: theme.brand.secondary,
      minimum: 4.5,
    },
    {
      foregroundKey: `${prefix}brand.onAccent`,
      foreground: theme.brand.onAccent,
      backgroundKey: `${prefix}brand.accent`,
      background: theme.brand.accent,
      minimum: 4.5,
    },
    {
      foregroundKey: `${prefix}neutral.borderStrong`,
      foreground: theme.neutral.borderStrong,
      backgroundKey: `${prefix}neutral.background`,
      background: theme.neutral.background,
      minimum: 3,
    },
    {
      foregroundKey: `${prefix}neutral.borderStrong`,
      foreground: theme.neutral.borderStrong,
      backgroundKey: `${prefix}neutral.surface`,
      background: theme.neutral.surface,
      minimum: 3,
    },
    {
      foregroundKey: `${prefix}brand.focus`,
      foreground: theme.brand.focus,
      backgroundKey: `${prefix}neutral.background`,
      background: theme.neutral.background,
      minimum: 3,
    },
    {
      foregroundKey: `${prefix}brand.focus`,
      foreground: theme.brand.focus,
      backgroundKey: `${prefix}neutral.surface`,
      background: theme.neutral.surface,
      minimum: 3,
    },
  ];
}

export function validateDesignSystemConfig(config: ResolvedDesignSystem): DesignSystemIssue[] {
  const checks = [
    ...surfaceForegroundChecks('light', config.light),
    ...semanticSurfaceChecks('light', config.light),
    ...brandAndStructuralChecks('light', config.light),
    ...surfaceForegroundChecks('dark', config.dark),
    ...semanticSurfaceChecks('dark', config.dark),
    ...brandAndStructuralChecks('dark', config.dark),
  ];
  return checks.flatMap((check) => {
    const ratio = contrastRatio(check.foreground, check.background);
    if (ratio >= check.minimum) {
      return [];
    }
    return [
      {
        code: 'insufficient-contrast' as const,
        key: check.foregroundKey,
        params: {
          foreground: check.foreground,
          background: check.background,
        },
        comparedWith: check.backgroundKey,
        ratio,
        minimum: check.minimum,
        message: `Contraste insuffisant entre ${check.foregroundKey} (${check.foreground}) et ${check.backgroundKey} (${check.background}) : ${ratio.toFixed(2)}:1 < ${String(check.minimum)}:1`,
      },
    ];
  });
}

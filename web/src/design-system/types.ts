export type ThemeName = 'light' | 'dark';

export type DesignSystemLanguage = 'fr' | 'ar' | 'en';

export type FontCategory = 'latin' | 'arabic' | 'mono';

export type FontKey = string;

export interface FontDefinition {
  key: FontKey;
  label: string;
  category: FontCategory;
  stack: string;
  weights: readonly number[];
}

/** Police du catalogue public : livrée, ou importée et servie dynamiquement par le backend. */
export interface DesignSystemCatalogFont {
  key: string;
  label: string;
  category: FontCategory;
  builtIn: boolean;
  version: string;
}

export interface BrandTokens {
  primary: string;
  secondary: string;
  accent: string;
  onPrimary: string;
  onSecondary: string;
  onAccent: string;
  focus: string;
}

export interface NeutralTokens {
  background: string;
  surface: string;
  surfaceMuted: string;
  text: string;
  textMuted: string;
  border: string;
  borderStrong: string;
}

export interface SemanticTokens {
  danger: string;
  dangerSurface: string;
  success: string;
  successSurface: string;
  warning: string;
  warningSurface: string;
  info: string;
  infoSurface: string;
}

export interface ThemeTokens {
  brand: BrandTokens;
  neutral: NeutralTokens;
  semantic: SemanticTokens;
}

export interface TypographyTokens {
  latin: FontKey;
  arabic: FontKey;
  mono: FontKey;
  baseSize: number;
  headingWeight: number;
}

export interface ShapeTokens {
  radius: number;
}

export interface ResolvedDesignSystem {
  typography: TypographyTokens;
  shape: ShapeTokens;
  light: ThemeTokens;
  dark: ThemeTokens;
}

export interface BrandOverride {
  primary?: string;
  secondary?: string;
  accent?: string;
  onPrimary?: string;
  onSecondary?: string;
  onAccent?: string;
  focus?: string;
}

export interface NeutralOverride {
  background?: string;
  surface?: string;
  surfaceMuted?: string;
  text?: string;
  textMuted?: string;
  border?: string;
  borderStrong?: string;
}

export interface SemanticOverride {
  danger?: string;
  dangerSurface?: string;
  success?: string;
  successSurface?: string;
  warning?: string;
  warningSurface?: string;
  info?: string;
  infoSurface?: string;
}

export interface ThemeOverride {
  brand?: BrandOverride;
  neutral?: NeutralOverride;
  semantic?: SemanticOverride;
}

export interface TypographyOverride {
  latin?: FontKey;
  arabic?: FontKey;
  mono?: FontKey;
  baseSize?: number;
  headingWeight?: number;
}

export interface ShapeOverride {
  radius?: number;
}

export interface DesignSystemOverride {
  schemaVersion?: number;
  typography?: TypographyOverride;
  shape?: ShapeOverride;
  light?: ThemeOverride;
  dark?: ThemeOverride;
}

export type DesignSystemIssueCode =
  | 'malformed-json'
  | 'invalid-root'
  | 'unknown-key'
  | 'unsupported-schema-version'
  | 'invalid-type'
  | 'invalid-color'
  | 'unknown-font'
  | 'font-category-mismatch'
  | 'out-of-range'
  | 'unsupported-weight'
  | 'insufficient-contrast';

export interface DesignSystemIssue {
  code: DesignSystemIssueCode;
  key: string;
  message: string;
  params?: Record<string, string | number>;
  comparedWith?: string;
  ratio?: number;
  minimum?: number;
}

export type DesignSystemLoadStatus = 'applied' | 'invalid' | 'missing' | 'unavailable' | 'timeout';

export interface DesignSystemLoadResult {
  config: ResolvedDesignSystem;
  status: DesignSystemLoadStatus;
  issues: DesignSystemIssue[];
}

/** Thème validé du catalogue public, avec sa configuration résolue complète. */
export interface DesignSystemCatalogTheme {
  key: string;
  label: string;
  builtIn: boolean;
  isDefault: boolean;
  config: ResolvedDesignSystem;
}

export interface DesignSystemCatalog {
  defaultThemeKey: string | null;
  themes: DesignSystemCatalogTheme[];
  fonts: DesignSystemCatalogFont[];
}

export type DesignSystemCatalogLoadStatus = 'applied' | 'invalid' | 'unavailable' | 'timeout';

export interface DesignSystemCatalogLoadResult {
  catalog: DesignSystemCatalog;
  status: DesignSystemCatalogLoadStatus;
  issues: DesignSystemIssue[];
}

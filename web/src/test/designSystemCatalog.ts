import { mergeDesignSystemOverride } from '../design-system/resolve';
import type {
  DesignSystemCatalog,
  DesignSystemCatalogFont,
  DesignSystemCatalogTheme,
  DesignSystemOverride,
  ResolvedDesignSystem,
} from '../design-system/types';

export function resolvedTheme(override: DesignSystemOverride = {}): ResolvedDesignSystem {
  return mergeDesignSystemOverride(override);
}

export function catalogTheme(options: {
  key: string;
  label: string;
  builtIn?: boolean;
  isDefault?: boolean;
  config?: ResolvedDesignSystem;
}): DesignSystemCatalogTheme {
  return {
    key: options.key,
    label: options.label,
    builtIn: options.builtIn ?? true,
    isDefault: options.isDefault ?? false,
    config: options.config ?? resolvedTheme(),
  };
}

export function makeCatalog(
  themes: DesignSystemCatalogTheme[],
  defaultThemeKey: string | null = themes.find((theme) => theme.isDefault)?.key ?? null,
  fonts: DesignSystemCatalogFont[] = [],
): DesignSystemCatalog {
  return { defaultThemeKey, themes, fonts };
}

export const OCEAN_THEME = catalogTheme({
  key: 'ocean',
  label: 'Océan',
  isDefault: true,
  config: resolvedTheme({
    shape: { radius: 0.5 },
    typography: { latin: 'inter', arabic: 'cairo' },
    light: { brand: { primary: '#0B6E99' } },
    dark: { brand: { primary: '#5CC8F0' } },
  }),
});

export const FORET_THEME = catalogTheme({
  key: 'foret',
  label: 'Forêt',
  config: resolvedTheme({
    shape: { radius: 1 },
    typography: { latin: 'geist', arabic: 'noto-sans-arabic' },
    light: { brand: { primary: '#166534' } },
    dark: { brand: { primary: '#86E0A0' } },
  }),
});

export const AMETHYSTE_THEME = catalogTheme({
  key: 'amethyste',
  label: 'Améthyste',
  config: resolvedTheme({
    shape: { radius: 0.75 },
    typography: { latin: 'inter', arabic: 'cairo' },
    light: { brand: { primary: '#6D28D9' } },
    dark: { brand: { primary: '#C4A7FF' } },
  }),
});

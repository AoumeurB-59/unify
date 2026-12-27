import { setActiveDesignSystem, setDesignSystemBootstrap } from './active';
import { loadDesignSystemCatalog, type LoadDesignSystemCatalogOptions } from './catalog';
import { loadDesignSystemConfig, type FetchLike, type LoadDesignSystemOptions } from './loader';
import {
  readStoredThemeKey,
  resolveThemeSelection,
  type ResolvedThemeSelection,
} from './selection';
import type { DesignSystemCatalogLoadResult, DesignSystemLoadResult } from './types';

export interface DesignSystemBootstrapOptions {
  overrideUrl?: string;
  catalogUrl?: string;
  fetchImpl?: FetchLike;
  timeoutMs?: number;
  storage?: Pick<Storage, 'getItem'>;
}

export interface DesignSystemBootstrapResult {
  override: DesignSystemLoadResult;
  catalog: DesignSystemCatalogLoadResult;
  selection: ResolvedThemeSelection;
}

/**
 * Charge en parallèle la surcharge de déploiement et le catalogue public (chacun borné par un
 * délai), enregistre les thèmes valides et résout le thème effectif avant le montage React.
 */
export async function bootstrapDesignSystem(
  options: DesignSystemBootstrapOptions = {},
): Promise<DesignSystemBootstrapResult> {
  const overrideOptions: LoadDesignSystemOptions = {
    url: options.overrideUrl,
    fetchImpl: options.fetchImpl,
    timeoutMs: options.timeoutMs,
  };
  const catalogOptions: LoadDesignSystemCatalogOptions = {
    url: options.catalogUrl,
    fetchImpl: options.fetchImpl,
    timeoutMs: options.timeoutMs,
  };
  const [override, catalog] = await Promise.all([
    loadDesignSystemConfig(overrideOptions),
    loadDesignSystemCatalog(catalogOptions),
  ]);
  setDesignSystemBootstrap({
    fallbackConfig: override.config,
    catalog: catalog.catalog,
  });
  const selection = resolveThemeSelection(
    catalog.catalog,
    override.config,
    readStoredThemeKey(options.storage),
  );
  setActiveDesignSystem(selection.config);
  return { override, catalog, selection };
}

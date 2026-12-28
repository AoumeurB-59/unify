import { EMPTY_DESIGN_SYSTEM_CATALOG } from './catalog';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import { applyCatalogFonts, resetFontRegistry } from './fonts';
import type { DesignSystemCatalog, ResolvedDesignSystem } from './types';

export interface DesignSystemBootstrapState {
  fallbackConfig: ResolvedDesignSystem;
  catalog: DesignSystemCatalog;
}

export type DesignSystemBootstrapListener = () => void;

const DEFAULT_BOOTSTRAP_STATE: DesignSystemBootstrapState = {
  fallbackConfig: DEFAULT_DESIGN_SYSTEM,
  catalog: EMPTY_DESIGN_SYSTEM_CATALOG,
};

let activeDesignSystem: ResolvedDesignSystem = DEFAULT_DESIGN_SYSTEM;
let bootstrapState: DesignSystemBootstrapState = DEFAULT_BOOTSTRAP_STATE;
const bootstrapListeners = new Set<DesignSystemBootstrapListener>();

function notifyBootstrapListeners(): void {
  for (const listener of bootstrapListeners) {
    listener();
  }
}

export function getActiveDesignSystem(): ResolvedDesignSystem {
  return activeDesignSystem;
}

export function setActiveDesignSystem(config: ResolvedDesignSystem): void {
  activeDesignSystem = config;
}

export function getDesignSystemBootstrap(): DesignSystemBootstrapState {
  return bootstrapState;
}

export function setDesignSystemBootstrap(state: DesignSystemBootstrapState): void {
  bootstrapState = state;
  applyCatalogFonts(state.catalog.fonts);
  notifyBootstrapListeners();
}

/** Remplace le catalogue actif en mémoire et notifie les abonnés (ThemeProvider). */
export function setDesignSystemCatalog(catalog: DesignSystemCatalog): void {
  bootstrapState = { ...bootstrapState, catalog };
  applyCatalogFonts(catalog.fonts);
  notifyBootstrapListeners();
}

export function subscribeDesignSystemBootstrap(
  listener: DesignSystemBootstrapListener,
): () => void {
  bootstrapListeners.add(listener);
  return () => {
    bootstrapListeners.delete(listener);
  };
}

export function resetActiveDesignSystem(): void {
  activeDesignSystem = DEFAULT_DESIGN_SYSTEM;
  bootstrapState = DEFAULT_BOOTSTRAP_STATE;
  resetFontRegistry();
}

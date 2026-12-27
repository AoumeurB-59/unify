import { EMPTY_DESIGN_SYSTEM_CATALOG } from './catalog';
import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import type { DesignSystemCatalog, ResolvedDesignSystem } from './types';

export interface DesignSystemBootstrapState {
  fallbackConfig: ResolvedDesignSystem;
  catalog: DesignSystemCatalog;
}

const DEFAULT_BOOTSTRAP_STATE: DesignSystemBootstrapState = {
  fallbackConfig: DEFAULT_DESIGN_SYSTEM,
  catalog: EMPTY_DESIGN_SYSTEM_CATALOG,
};

let activeDesignSystem: ResolvedDesignSystem = DEFAULT_DESIGN_SYSTEM;
let bootstrapState: DesignSystemBootstrapState = DEFAULT_BOOTSTRAP_STATE;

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
}

export function resetActiveDesignSystem(): void {
  activeDesignSystem = DEFAULT_DESIGN_SYSTEM;
  bootstrapState = DEFAULT_BOOTSTRAP_STATE;
}

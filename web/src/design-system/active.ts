import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import type { ResolvedDesignSystem } from './types';

let activeDesignSystem: ResolvedDesignSystem = DEFAULT_DESIGN_SYSTEM;

export function getActiveDesignSystem(): ResolvedDesignSystem {
  return activeDesignSystem;
}

export function setActiveDesignSystem(config: ResolvedDesignSystem): void {
  activeDesignSystem = config;
}

export function resetActiveDesignSystem(): void {
  activeDesignSystem = DEFAULT_DESIGN_SYSTEM;
}

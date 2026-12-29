import type { EffectivePermission } from '../api/profile';

export function hasEffectivePermission(
  permissions: readonly EffectivePermission[],
  module: string,
  feature: string,
  action: string,
): boolean {
  return permissions.some(
    (permission) =>
      permission.module === module &&
      permission.feature === feature &&
      permission.action === action,
  );
}

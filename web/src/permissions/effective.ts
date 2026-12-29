import type { EffectivePermission } from '../api/profile';

export interface PermissionRequirement {
  module: string;
  feature: string;
  action: string;
}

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

export function hasAnyEffectivePermission(
  permissions: readonly EffectivePermission[],
  requirements: readonly PermissionRequirement[],
): boolean {
  return requirements.some((requirement) =>
    hasEffectivePermission(
      permissions,
      requirement.module,
      requirement.feature,
      requirement.action,
    ),
  );
}

export function canReadPersons(permissions: readonly EffectivePermission[]): boolean {
  return hasAnyEffectivePermission(permissions, [
    { module: 'person', feature: 'person', action: 'READ' },
    { module: 'identity', feature: 'account', action: 'READ' },
  ]);
}

export function canReadPermissions(permissions: readonly EffectivePermission[]): boolean {
  return hasEffectivePermission(permissions, 'identity', 'permission-matrix', 'READ');
}

export function canReadProfiles(permissions: readonly EffectivePermission[]): boolean {
  return hasEffectivePermission(permissions, 'identity', 'profile', 'READ');
}

export function canReadAudit(permissions: readonly EffectivePermission[]): boolean {
  return hasEffectivePermission(permissions, 'identity', 'audit', 'READ');
}

export function canReadDesignSystem(permissions: readonly EffectivePermission[]): boolean {
  return hasEffectivePermission(permissions, 'identity', 'design-system', 'READ');
}

import { describe, expect, it } from 'vitest';
import type { EffectivePermission } from '../api/profile';
import {
  canReadAudit,
  canReadDesignSystem,
  canReadPermissions,
  canReadPersons,
  canReadProfiles,
  hasAnyEffectivePermission,
  hasEffectivePermission,
} from './effective';

function permission(
  module: string,
  feature: string,
  action: EffectivePermission['action'],
): EffectivePermission {
  return { module, feature, action };
}

describe('permissions effectives', () => {
  it('reconnaît une permission exacte et ignore les autres actions ou fonctionnalités', () => {
    const permissions = [permission('person', 'person', 'READ')];

    expect(hasEffectivePermission(permissions, 'person', 'person', 'READ')).toBe(true);
    expect(hasEffectivePermission(permissions, 'person', 'person', 'CREATE')).toBe(false);
    expect(hasEffectivePermission(permissions, 'identity', 'account', 'READ')).toBe(false);
    expect(hasEffectivePermission([], 'person', 'person', 'READ')).toBe(false);
  });

  it('vérifie qu’au moins une des permissions requises est détenue', () => {
    const permissions = [permission('identity', 'account', 'READ')];

    expect(
      hasAnyEffectivePermission(permissions, [
        permission('person', 'person', 'READ'),
        permission('identity', 'account', 'READ'),
      ]),
    ).toBe(true);
    expect(hasAnyEffectivePermission(permissions, [permission('person', 'person', 'READ')])).toBe(
      false,
    );
    expect(hasAnyEffectivePermission([], [])).toBe(false);
  });

  it('ouvre les Personnes avec person/person/READ ou identity/account/READ', () => {
    expect(canReadPersons([permission('person', 'person', 'READ')])).toBe(true);
    expect(canReadPersons([permission('identity', 'account', 'READ')])).toBe(true);
    expect(canReadPersons([permission('person', 'person', 'CREATE')])).toBe(false);
    expect(canReadPersons([])).toBe(false);
  });

  it('expose les prédicats de lecture de chaque écran d’administration', () => {
    expect(canReadPermissions([permission('identity', 'permission-matrix', 'READ')])).toBe(true);
    expect(canReadPermissions([permission('identity', 'permission-matrix', 'UPDATE')])).toBe(false);
    expect(canReadProfiles([permission('identity', 'profile', 'READ')])).toBe(true);
    expect(canReadProfiles([])).toBe(false);
    expect(canReadAudit([permission('identity', 'audit', 'READ')])).toBe(true);
    expect(canReadAudit([])).toBe(false);
    expect(canReadDesignSystem([permission('identity', 'design-system', 'READ')])).toBe(true);
    expect(canReadDesignSystem([permission('identity', 'design-system', 'UPDATE')])).toBe(false);
  });
});

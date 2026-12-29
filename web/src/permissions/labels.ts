import type { PermissionAction, PermissionTarget } from '../api/permissions';
import type { Translate, TranslationKey } from '../i18n/translations';

const MODULE_LABEL_KEYS: Record<string, TranslationKey> = {
  identity: 'permissions.module.identity',
  person: 'permissions.module.person',
};

const FEATURE_LABEL_KEYS: Record<string, TranslationKey> = {
  'identity/account': 'permissions.feature.identity.account',
  'identity/audit': 'permissions.feature.identity.audit',
  'identity/profile': 'permissions.feature.identity.profile',
  'identity/permission-matrix': 'permissions.feature.identity.permission-matrix',
  'identity/design-system': 'permissions.feature.identity.design-system',
  'person/person': 'permissions.feature.person.person',
};

const ACTION_LABEL_KEYS: Record<PermissionAction, TranslationKey> = {
  READ: 'permissions.action.READ',
  CREATE: 'permissions.action.CREATE',
  UPDATE: 'permissions.action.UPDATE',
  DELETE: 'permissions.action.DELETE',
  VALIDATE: 'permissions.action.VALIDATE',
  EXPORT: 'permissions.action.EXPORT',
};

function moduleLabel(t: Translate, module: string): string {
  const key = MODULE_LABEL_KEYS[module];
  return key === undefined ? module : t(key);
}

function featureLabel(t: Translate, module: string, feature: string): string {
  const key = FEATURE_LABEL_KEYS[`${module}/${feature}`];
  return key === undefined ? feature : t(key);
}

export function permissionLabel(t: Translate, permission: PermissionTarget): string {
  return [
    moduleLabel(t, permission.module),
    featureLabel(t, permission.module, permission.feature),
    t(ACTION_LABEL_KEYS[permission.action]),
  ].join(' — ');
}

export function samePermission(left: PermissionTarget, right: PermissionTarget): boolean {
  return (
    left.module === right.module && left.feature === right.feature && left.action === right.action
  );
}

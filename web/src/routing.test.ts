import { describe, expect, it } from 'vitest';
import {
  isAuditRoute,
  isDesignSystemRoute,
  isEmailChangeConfirmationRoute,
  isPermissionsRoute,
  isPersonsRoute,
  isProfilesRoute,
  isPublicRoute,
  pathForRoute,
  routeFromPath,
} from './routing';

describe('routage de l’espace authentifié', () => {
  it('associe chaque route à son chemin', () => {
    expect(pathForRoute({ name: 'dashboard' })).toBe('/');
    expect(pathForRoute({ name: 'profile' })).toBe('/profil');
    expect(pathForRoute({ name: 'persons' })).toBe('/personnes');
    expect(pathForRoute({ name: 'person-create' })).toBe('/personnes/nouvelle');
    expect(pathForRoute({ name: 'person-detail', personId: 'abc-123' })).toBe('/personnes/abc-123');
    expect(pathForRoute({ name: 'person-detail', personId: 'a/b' })).toBe('/personnes/a%2Fb');
    expect(pathForRoute({ name: 'permissions' })).toBe('/permissions');
    expect(pathForRoute({ name: 'profiles' })).toBe('/profils');
    expect(pathForRoute({ name: 'audit' })).toBe('/audit');
    expect(pathForRoute({ name: 'design-system' })).toBe('/administration/design-system');
    expect(pathForRoute({ name: 'email-change-confirm' })).toBe('/confirmer-email');
  });

  it('reconnaît chaque écran, avec ou sans barre finale', () => {
    expect(routeFromPath('/')).toEqual({ name: 'dashboard' });
    expect(routeFromPath('/inconnue')).toEqual({ name: 'dashboard' });
    expect(routeFromPath('/profil')).toEqual({ name: 'profile' });
    expect(routeFromPath('/profil/')).toEqual({ name: 'profile' });
    expect(routeFromPath('/personnes')).toEqual({ name: 'persons' });
    expect(routeFromPath('/personnes/')).toEqual({ name: 'persons' });
    expect(routeFromPath('/personnes/nouvelle')).toEqual({ name: 'person-create' });
    expect(routeFromPath('/personnes/nouvelle/')).toEqual({ name: 'person-create' });
    expect(routeFromPath('/personnes/abc-123')).toEqual({
      name: 'person-detail',
      personId: 'abc-123',
    });
    expect(routeFromPath('/personnes/abc-123/')).toEqual({
      name: 'person-detail',
      personId: 'abc-123',
    });
    expect(routeFromPath('/personnes/a%2Fb')).toEqual({
      name: 'person-detail',
      personId: 'a/b',
    });
    expect(routeFromPath('/personnes/abc/def')).toEqual({ name: 'dashboard' });
    expect(routeFromPath('/permissions')).toEqual({ name: 'permissions' });
    expect(routeFromPath('/permissions/')).toEqual({ name: 'permissions' });
    expect(routeFromPath('/profils')).toEqual({ name: 'profiles' });
    expect(routeFromPath('/profils/')).toEqual({ name: 'profiles' });
    expect(routeFromPath('/audit')).toEqual({ name: 'audit' });
    expect(routeFromPath('/audit/')).toEqual({ name: 'audit' });
    expect(routeFromPath('/administration/design-system')).toEqual({ name: 'design-system' });
    expect(routeFromPath('/administration/design-system/')).toEqual({ name: 'design-system' });
    expect(routeFromPath('/confirmer-email')).toEqual({ name: 'email-change-confirm' });
    expect(routeFromPath('/confirmer-email/')).toEqual({ name: 'email-change-confirm' });
  });

  it('reconnaît la page publique de confirmation hors espace authentifié', () => {
    expect(isEmailChangeConfirmationRoute({ name: 'email-change-confirm' })).toBe(true);
    expect(isPublicRoute({ name: 'email-change-confirm' })).toBe(true);
    expect(isEmailChangeConfirmationRoute({ name: 'profile' })).toBe(false);
    expect(isPublicRoute({ name: 'profile' })).toBe(false);
    expect(isPublicRoute({ name: 'dashboard' })).toBe(false);
  });

  it('reconnaît la section d’administration des Personnes', () => {
    expect(isPersonsRoute({ name: 'persons' })).toBe(true);
    expect(isPersonsRoute({ name: 'person-create' })).toBe(true);
    expect(isPersonsRoute({ name: 'person-detail', personId: 'abc' })).toBe(true);
    expect(isPersonsRoute({ name: 'dashboard' })).toBe(false);
    expect(isPersonsRoute({ name: 'profile' })).toBe(false);
    expect(isPersonsRoute({ name: 'permissions' })).toBe(false);
  });

  it('reconnaît la route de la matrice des permissions', () => {
    expect(isPermissionsRoute({ name: 'permissions' })).toBe(true);
    expect(isPermissionsRoute({ name: 'dashboard' })).toBe(false);
    expect(isPermissionsRoute({ name: 'persons' })).toBe(false);
    expect(isPermissionsRoute({ name: 'profile' })).toBe(false);
  });

  it('reconnaît la route d’administration des Profils', () => {
    expect(isProfilesRoute({ name: 'profiles' })).toBe(true);
    expect(isProfilesRoute({ name: 'dashboard' })).toBe(false);
    expect(isProfilesRoute({ name: 'permissions' })).toBe(false);
  });

  it('reconnaît la route du journal d’audit', () => {
    expect(isAuditRoute({ name: 'audit' })).toBe(true);
    expect(isAuditRoute({ name: 'dashboard' })).toBe(false);
    expect(isAuditRoute({ name: 'profile' })).toBe(false);
    expect(isAuditRoute({ name: 'permissions' })).toBe(false);
  });

  it('reconnaît la route d’administration du design system', () => {
    expect(isDesignSystemRoute({ name: 'design-system' })).toBe(true);
    expect(isDesignSystemRoute({ name: 'dashboard' })).toBe(false);
    expect(isDesignSystemRoute({ name: 'audit' })).toBe(false);
    expect(isDesignSystemRoute({ name: 'showcase' })).toBe(false);
    expect(isPublicRoute({ name: 'design-system' })).toBe(false);
  });
});

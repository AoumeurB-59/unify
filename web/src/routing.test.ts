import { describe, expect, it } from 'vitest';
import { isPersonsRoute, pathForRoute, routeFromPath } from './routing';

describe('routage de l’espace authentifié', () => {
  it('associe chaque route à son chemin', () => {
    expect(pathForRoute({ name: 'dashboard' })).toBe('/');
    expect(pathForRoute({ name: 'profile' })).toBe('/profil');
    expect(pathForRoute({ name: 'persons' })).toBe('/personnes');
    expect(pathForRoute({ name: 'person-create' })).toBe('/personnes/nouvelle');
    expect(pathForRoute({ name: 'person-detail', personId: 'abc-123' })).toBe('/personnes/abc-123');
    expect(pathForRoute({ name: 'person-detail', personId: 'a/b' })).toBe('/personnes/a%2Fb');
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
  });

  it('reconnaît la section d’administration des Personnes', () => {
    expect(isPersonsRoute({ name: 'persons' })).toBe(true);
    expect(isPersonsRoute({ name: 'person-create' })).toBe(true);
    expect(isPersonsRoute({ name: 'person-detail', personId: 'abc' })).toBe(true);
    expect(isPersonsRoute({ name: 'dashboard' })).toBe(false);
    expect(isPersonsRoute({ name: 'profile' })).toBe(false);
  });
});

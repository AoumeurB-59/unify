import { describe, expect, it } from 'vitest';
import { pathForRoute, routeFromPath } from './routing';

describe('routage de l’espace authentifié', () => {
  it('associe chaque route à son chemin', () => {
    expect(pathForRoute('dashboard')).toBe('/');
    expect(pathForRoute('profile')).toBe('/profil');
  });

  it('reconnaît le tableau de bord et la page profil, avec ou sans barre finale', () => {
    expect(routeFromPath('/')).toBe('dashboard');
    expect(routeFromPath('/inconnue')).toBe('dashboard');
    expect(routeFromPath('/profil')).toBe('profile');
    expect(routeFromPath('/profil/')).toBe('profile');
  });
});

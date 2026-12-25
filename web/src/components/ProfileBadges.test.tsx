import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { PROFILE_CODES } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { PROFILE_BADGE_VARIANTS, ProfileBadges } from './ProfileBadges';

beforeEach(() => {
  window.localStorage.clear();
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'fr');
});

describe('ProfileBadges', () => {
  it('attribue une couleur distincte à chaque Profil', () => {
    const variants = PROFILE_CODES.map((code) => PROFILE_BADGE_VARIANTS[code]);
    expect(new Set(variants).size).toBe(PROFILE_CODES.length);
  });

  it('rend une pastille colorée par Profil dans la liste', () => {
    render(
      <PreferencesProvider>
        <ProfileBadges profiles={PROFILE_CODES} label="Profils attribués" />
      </PreferencesProvider>,
    );

    const list = screen.getByRole('list', { name: 'Profils attribués' });
    const items = within(list).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual([
      'Administrateur',
      'Personnel administratif',
      'Intervenant',
      'Élève / Adhérent',
      'Parent / Responsable légal',
    ]);

    const classNames = items.map(
      (item) => item.querySelector('[data-slot="badge"]')?.className ?? '',
    );
    expect(new Set(classNames).size).toBe(PROFILE_CODES.length);
  });
});

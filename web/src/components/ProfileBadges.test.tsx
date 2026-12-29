import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PROFILE_CATALOG, makeProfileDetails } from '../test/fixtures';
import { ProfileBadges } from './ProfileBadges';

beforeEach(() => {
  window.localStorage.clear();
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'fr');
});

describe('ProfileBadges', () => {
  it('affiche les libellés et couleurs fournis par l’API dans l’ordre fourni', () => {
    render(
      <PreferencesProvider>
        <ProfileBadges
          profiles={TEST_PROFILE_CATALOG.map((profile) => profile.code)}
          profileDetails={TEST_PROFILE_CATALOG}
          label="Profils attribués"
        />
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
    expect(classNames[0]).toContain('text-primary');
    expect(classNames[1]).toContain('text-warning');
    expect(classNames[2]).toContain('text-info');
    expect(classNames[3]).toContain('text-success');
    expect(classNames[4]).toContain('text-danger');
  });

  it('choisit le libellé selon la langue active (arabe et anglais)', () => {
    const details = TEST_PROFILE_CATALOG;
    const first = render(
      <PreferencesProvider>
        <ProfileBadges profiles={['INTERVENANT']} profileDetails={details} label="Profils" />
      </PreferencesProvider>,
    );
    expect(screen.getByText('Intervenant')).toBeInTheDocument();
    first.unmount();

    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    const second = render(
      <PreferencesProvider>
        <ProfileBadges profiles={['INTERVENANT']} profileDetails={details} label="Profils" />
      </PreferencesProvider>,
    );
    expect(screen.getByText('متدخل')).toBeInTheDocument();
    second.unmount();

    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    render(
      <PreferencesProvider>
        <ProfileBadges profiles={['INTERVENANT']} profileDetails={details} label="Profils" />
      </PreferencesProvider>,
    );
    expect(screen.getByText('Instructor')).toBeInTheDocument();
  });

  it('retombe sur le code et la couleur neutre quand le Profil est absent du catalogue', () => {
    render(
      <PreferencesProvider>
        <ProfileBadges
          profiles={['PROFIL_PERSONNALISE']}
          profileDetails={[makeProfileDetails({ code: 'AUTRE' })]}
          label="Profils"
        />
      </PreferencesProvider>,
    );

    const badge = screen.getByText('PROFIL_PERSONNALISE');
    expect(badge.closest('[data-slot="badge"]')?.className).toContain('bg-secondary');
  });
});

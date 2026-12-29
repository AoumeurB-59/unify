import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import type { EffectivePermission, ProfileApi } from './api/profile';
import {
  TEST_PROFILE_CATALOG,
  makeAuth,
  makeProfile,
  makeProfileApi,
  makeProfileCatalogEntry,
} from './test/fixtures';

const ALL_PROFILE_PERMISSIONS: EffectivePermission[] = [
  { module: 'identity', feature: 'profile', action: 'READ' },
  { module: 'identity', feature: 'profile', action: 'CREATE' },
  { module: 'identity', feature: 'profile', action: 'UPDATE' },
  { module: 'identity', feature: 'profile', action: 'DELETE' },
];

const FREE_PROFILE = makeProfileCatalogEntry({
  code: 'BENEVOLES',
  nameFr: 'Bénévoles',
  nameAr: 'متطوعون',
  nameEn: 'Volunteers',
  color: 'success',
  mfaRequired: false,
  builtIn: false,
  immutable: false,
  accountCount: 0,
});

function renderProfilesApp(effectivePermissions: EffectivePermission[], profileApi: ProfileApi) {
  const profile = makeProfile({
    profiles: ['PROFIL_PERSONNALISE'],
    effectivePermissions,
    profileDetails: [
      {
        code: 'PROFIL_PERSONNALISE',
        nameFr: 'Profil personnalisé',
        nameAr: 'ملف مخصص',
        nameEn: 'Custom profile',
        descriptionFr: null,
        descriptionAr: null,
        descriptionEn: null,
        color: 'info',
      },
    ],
  });
  const user = {
    email: 'custom@example.test',
    name: 'Custom User',
    accessToken: 'jeton-test',
    expiresAt: null,
  };
  vi.mocked(profileApi.getMyProfile).mockResolvedValue(profile);
  return render(
    <App
      auth={makeAuth({
        restoreSession: vi.fn().mockResolvedValue({ user, expired: false }),
        getCurrentUser: vi.fn().mockResolvedValue(user),
      })}
      profileApi={profileApi}
    />,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/');
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('accès à l’écran Profils par permissions effectives', () => {
  it('affiche la navigation et les actions selon identity/profile/READ, CREATE, UPDATE, DELETE', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.listProfiles).mockResolvedValue([...TEST_PROFILE_CATALOG, FREE_PROFILE]);
    renderProfilesApp(ALL_PROFILE_PERMISSIONS, profileApi);

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    const profilesLink = await screen.findByRole('link', { name: 'Profils' });
    expect(profilesLink).toHaveAttribute('href', '/profils');
    fireEvent.click(profilesLink);

    expect(window.location.pathname).toBe('/profils');
    expect(await screen.findByRole('heading', { level: 2, name: 'Profils' })).toBeInTheDocument();
    expect(await screen.findByRole('table', { name: 'Liste des Profils' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer un Profil' })).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Modifier le Profil Intervenant' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Supprimer le Profil Bénévoles' })).toBeEnabled();
    expect(profilesLink).toHaveAttribute('aria-current', 'page');
  }, 15_000);

  it('n’affiche que la lecture avec identity/profile/READ seul', async () => {
    const profileApi = makeProfileApi();
    renderProfilesApp([{ module: 'identity', feature: 'profile', action: 'READ' }], profileApi);

    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    fireEvent.click(await screen.findByRole('link', { name: 'Profils' }));

    expect(await screen.findByRole('table', { name: 'Liste des Profils' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Créer un Profil' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Modifier le Profil/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Supprimer le Profil/ })).not.toBeInTheDocument();
  }, 15_000);

  it('masque la navigation et refuse l’écran sans identity/profile/READ', async () => {
    const profileApi = makeProfileApi();
    const first = renderProfilesApp([], profileApi);

    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.queryByRole('link', { name: 'Profils' })).not.toBeInTheDocument();
    first.unmount();

    window.history.replaceState({}, '', '/profils');
    renderProfilesApp([], profileApi);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. La gestion des Profils est réservée aux administrateurs.',
    );
    await waitFor(() => {
      expect(screen.queryByRole('table', { name: 'Liste des Profils' })).not.toBeInTheDocument();
    });
    expect(profileApi.listProfiles).not.toHaveBeenCalled();
  }, 15_000);
});

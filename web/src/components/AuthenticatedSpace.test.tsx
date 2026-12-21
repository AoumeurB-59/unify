import { act, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PROFILE, TEST_USER, makeProfile, makeUser } from '../test/fixtures';
import { AuthenticatedSpace } from './AuthenticatedSpace';

type SessionCheck = (() => Promise<AuthenticatedUser | null>) &
  ReturnType<typeof vi.fn<() => Promise<AuthenticatedUser | null>>>;

function mockSessionCheck(result: AuthenticatedUser | null = null): SessionCheck {
  return vi.fn(() => Promise.resolve(result));
}

function renderSpace(profileApi: ProfileApi, onSessionCheck: SessionCheck = mockSessionCheck()) {
  return render(
    <PreferencesProvider>
      <AuthenticatedSpace
        user={TEST_USER}
        profileApi={profileApi}
        route="dashboard"
        onSessionCheck={onSessionCheck}
      />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('AuthenticatedSpace', () => {
  it('affiche un état de chargement puis le tableau de bord', async () => {
    let resolveProfile: (profile: UserProfile) => void = () => undefined;
    const pending = new Promise<UserProfile>((resolve) => {
      resolveProfile = resolve;
    });
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockReturnValue(pending);
    renderSpace({ getMyProfile });

    expect(screen.getByRole('status')).toHaveTextContent('Chargement de votre espace…');
    expect(getMyProfile).toHaveBeenCalledWith(TEST_USER.accessToken);

    await act(async () => {
      resolveProfile(TEST_PROFILE);
      await pending;
    });

    expect(screen.getByRole('heading', { level: 2, name: 'Tableau de bord' })).toBeInTheDocument();
  });

  it('demande une vérification de session si l’API répond 401', async () => {
    const onSessionCheck = mockSessionCheck(null);
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(401, 'HTTP 401'));
    renderSpace({ getMyProfile }, onSessionCheck);

    await waitFor(() => {
      expect(onSessionCheck).toHaveBeenCalledOnce();
    });
  });

  it('signale une session expirée si le jeton n’a pas changé après un 401', async () => {
    const onSessionCheck = mockSessionCheck(makeUser());
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(401, 'HTTP 401'));
    renderSpace({ getMyProfile }, onSessionCheck);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(onSessionCheck).toHaveBeenCalledOnce();
    expect(getMyProfile).toHaveBeenCalledOnce();
  });

  it('signale un Compte utilisateur désactivé sans proposer de nouvel essai', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(403, 'HTTP 403'));
    renderSpace({ getMyProfile });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      /Votre Compte utilisateur est désactivé ou introuvable/,
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });

  it('propose un nouvel essai pour une erreur passagère', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(null, 'Réponse du profil invalide'));
    renderSpace({ getMyProfile });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger votre profil.',
    );
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeInTheDocument();
  });

  it('affiche la page profil sur la route dédiée', async () => {
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockResolvedValue(makeProfile());
    render(
      <PreferencesProvider>
        <AuthenticatedSpace
          user={TEST_USER}
          profileApi={{ getMyProfile }}
          route="profile"
          onSessionCheck={mockSessionCheck()}
        />
      </PreferencesProvider>,
    );

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Mon profil' }),
    ).toBeInTheDocument();
  });
});

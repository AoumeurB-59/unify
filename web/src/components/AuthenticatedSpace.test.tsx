import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { UserAccountApi } from '../api/accounts';
import type { AuditApi } from '../api/audit';
import type { LoginHistoryApi } from '../api/loginHistory';
import type { PermissionMatrixApi } from '../api/permissions';
import type { PersonApi } from '../api/persons';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import type { AppRoute } from '../routing';
import {
  TEST_PROFILE,
  TEST_USER,
  makeAuditApi,
  makeLoginHistoryApi,
  makePermissionMatrixApi,
  makePersonApi,
  makeProfile,
  makeProfileApi,
  makeUser,
  makeUserAccountApi,
} from '../test/fixtures';
import { AuthenticatedSpace } from './AuthenticatedSpace';

type SessionCheck = (() => Promise<AuthenticatedUser | null>) &
  ReturnType<typeof vi.fn<() => Promise<AuthenticatedUser | null>>>;

function profileApiWith(getMyProfile: ProfileApi['getMyProfile']): ProfileApi {
  return { getMyProfile, updateMyPerson: vi.fn() };
}

function mockSessionCheck(result: AuthenticatedUser | null = null): SessionCheck {
  return vi.fn(() => Promise.resolve(result));
}

interface RenderSpaceOptions {
  route?: AppRoute;
  personApi?: PersonApi;
  accountApi?: UserAccountApi;
  permissionApi?: PermissionMatrixApi;
  auditApi?: AuditApi;
  loginHistoryApi?: LoginHistoryApi;
  onNavigate?: (route: AppRoute) => void;
}

function renderSpace(
  profileApi: ProfileApi,
  onSessionCheck: SessionCheck = mockSessionCheck(),
  {
    route = { name: 'dashboard' },
    personApi = makePersonApi(),
    accountApi = makeUserAccountApi(),
    permissionApi = makePermissionMatrixApi(),
    auditApi = makeAuditApi(),
    loginHistoryApi = makeLoginHistoryApi(),
    onNavigate = vi.fn<(route: AppRoute) => void>(),
  }: RenderSpaceOptions = {},
) {
  return render(
    <PreferencesProvider>
      <AuthenticatedSpace
        user={TEST_USER}
        profileApi={profileApi}
        personApi={personApi}
        accountApi={accountApi}
        permissionApi={permissionApi}
        auditApi={auditApi}
        loginHistoryApi={loginHistoryApi}
        route={route}
        onNavigate={onNavigate}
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
    renderSpace(profileApiWith(getMyProfile));

    expect(screen.getByRole('status')).toHaveTextContent('Chargement de votre espace…');
    expect(screen.getByRole('status')).toHaveAccessibleName('Chargement de votre espace…');
    expect(screen.getByRole('status')).toHaveAttribute('aria-busy', 'true');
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
    renderSpace(profileApiWith(getMyProfile), onSessionCheck);

    await waitFor(() => {
      expect(onSessionCheck).toHaveBeenCalledOnce();
    });
  });

  it('signale une session expirée si le jeton n’a pas changé après un 401', async () => {
    const onSessionCheck = mockSessionCheck(makeUser());
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(401, 'HTTP 401'));
    renderSpace(profileApiWith(getMyProfile), onSessionCheck);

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
    renderSpace(profileApiWith(getMyProfile));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      /Votre Compte utilisateur est désactivé ou introuvable/,
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });

  it('propose un nouvel essai pour une erreur passagère', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(null, 'Réponse du profil invalide'));
    renderSpace(profileApiWith(getMyProfile));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger votre profil.',
    );
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeInTheDocument();
  });

  it('affiche la page profil sur la route dédiée', async () => {
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockResolvedValue(makeProfile());
    const loginHistoryApi = makeLoginHistoryApi();
    render(
      <PreferencesProvider>
        <AuthenticatedSpace
          user={TEST_USER}
          profileApi={profileApiWith(getMyProfile)}
          personApi={makePersonApi()}
          accountApi={makeUserAccountApi()}
          permissionApi={makePermissionMatrixApi()}
          auditApi={makeAuditApi()}
          loginHistoryApi={loginHistoryApi}
          route={{ name: 'profile' }}
          onNavigate={vi.fn()}
          onSessionCheck={mockSessionCheck()}
        />
      </PreferencesProvider>,
    );

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Mon profil' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('region', { name: 'Historique de mes connexions' }),
    ).toBeInTheDocument();
    expect(loginHistoryApi.listMyLoginHistory).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
  });

  it('affiche la liste des Personnes à un Administrateur', async () => {
    const personApi = makePersonApi();
    renderSpace(makeProfileApi(), mockSessionCheck(), { route: { name: 'persons' }, personApi });

    expect(await screen.findByRole('heading', { level: 2, name: 'Personnes' })).toBeInTheDocument();
    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(personApi.listPersons).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
  });

  it('refuse l’accès aux écrans d’administration des Personnes à un Profil non Administrateur', async () => {
    const nonAdmin = makeProfile({ profiles: ['ELEVE_ADHERENT'] });
    const personApi = makePersonApi();
    const accountApi = makeUserAccountApi();
    const permissionApi = makePermissionMatrixApi();
    for (const route of [
      { name: 'persons' },
      { name: 'person-create' },
      { name: 'person-detail', personId: TEST_PROFILE.personId },
      { name: 'permissions' },
    ] as const) {
      const { unmount } = render(
        <PreferencesProvider>
          <AuthenticatedSpace
            user={TEST_USER}
            profileApi={makeProfileApi(nonAdmin)}
            personApi={personApi}
            accountApi={accountApi}
            permissionApi={permissionApi}
            auditApi={makeAuditApi()}
            loginHistoryApi={makeLoginHistoryApi()}
            route={route}
            onNavigate={vi.fn()}
            onSessionCheck={mockSessionCheck()}
          />
        </PreferencesProvider>,
      );

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Accès refusé. Cette section est réservée aux administrateurs.',
      );
      expect(
        screen.queryByRole('heading', { level: 2, name: 'Personnes' }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole('heading', { level: 2, name: 'Matrice des permissions' }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole('heading', { level: 3, name: 'Compte utilisateur' }),
      ).not.toBeInTheDocument();
      expect(personApi.listPersons).not.toHaveBeenCalled();
      expect(personApi.getPerson).not.toHaveBeenCalled();
      expect(personApi.createPerson).not.toHaveBeenCalled();
      expect(accountApi.getAccount).not.toHaveBeenCalled();
      expect(permissionApi.getMatrix).not.toHaveBeenCalled();
      unmount();
    }
  });

  it('affiche la matrice des permissions à un Administrateur', async () => {
    const permissionApi = makePermissionMatrixApi();
    renderSpace(makeProfileApi(), mockSessionCheck(), {
      route: { name: 'permissions' },
      permissionApi,
    });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Matrice des permissions' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('table', { name: 'Matrice Profil → permissions' }),
    ).toBeInTheDocument();
    expect(permissionApi.getMatrix).toHaveBeenCalledWith(TEST_USER.accessToken);
  }, 15_000);

  it('affiche le journal d’audit à un Administrateur', async () => {
    const auditApi = makeAuditApi();
    renderSpace(makeProfileApi(), mockSessionCheck(), { route: { name: 'audit' }, auditApi });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Journal d’audit' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('table', { name: 'Écritures du journal d’audit' }),
    ).toBeInTheDocument();
    expect(auditApi.listAuditEntries).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
  });

  it('refuse le journal d’audit à un Profil non Administrateur sans appeler l’API', async () => {
    const nonAdmin = makeProfile({ profiles: ['PERSONNEL_ADMINISTRATIF'] });
    const auditApi = makeAuditApi();
    renderSpace(makeProfileApi(nonAdmin), mockSessionCheck(), {
      route: { name: 'audit' },
      auditApi,
    });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Le journal d’audit est réservé aux administrateurs.',
    );
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Journal d’audit' }),
    ).not.toBeInTheDocument();
    expect(auditApi.listAuditEntries).not.toHaveBeenCalled();
  });

  it('relie les écrans Personne à la navigation', async () => {
    const personApi = makePersonApi();
    const accountApi = makeUserAccountApi();
    const onNavigate = vi.fn<(route: AppRoute) => void>();
    const createView = renderSpace(makeProfileApi(), mockSessionCheck(), {
      route: { name: 'person-create' },
      personApi,
      accountApi,
      onNavigate,
    });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Créer une Personne' }),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(onNavigate).toHaveBeenCalledWith({ name: 'persons' });
    createView.unmount();

    const detailView = renderSpace(makeProfileApi(), mockSessionCheck(), {
      route: { name: 'person-detail', personId: 'person-1' },
      personApi,
      accountApi,
      onNavigate,
    });
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Fiche de la Personne' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(personApi.getPerson).toHaveBeenCalledWith(TEST_USER.accessToken, 'person-1');
    expect(
      await screen.findByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(accountApi.getAccount).toHaveBeenCalledWith(TEST_USER.accessToken, 'person-1');
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Retour à la liste' }));
    expect(onNavigate).toHaveBeenCalledWith({ name: 'persons' });
    detailView.unmount();
  }, 15_000);
});

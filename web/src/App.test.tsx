import { StrictMode } from 'react';
import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AccountApiError, type UserAccountApi } from './api/accounts';
import type { AuditApi } from './api/audit';
import type { DesignSystemApi } from './api/designSystem';
import type { LoginHistoryApi } from './api/loginHistory';
import type { PermissionMatrixApi } from './api/permissions';
import { PersonApiError, type PersonApi } from './api/persons';
import { ProfileApiError, type ProfileApi } from './api/profile';
import type { AuthClient, AuthenticatedUser, RestoredSession } from './auth/authClient';
import { LANGUAGE_STORAGE_KEY } from './i18n/translations';
import { THEME_STORAGE_KEY } from './preferences/theme';
import {
  TEST_PERSON,
  TEST_PROFILE,
  TEST_USER,
  makeAuditApi,
  makeAuth,
  makeDesignSystemApi,
  makeLoginHistoryApi,
  makePerson,
  makePersonApi,
  makePermissionMatrixApi,
  makePersonPage,
  makeProfile,
  makeProfileApi,
  makeUser,
  makeUserAccountApi,
} from './test/fixtures';

function renderApp(
  auth: AuthClient = makeAuth(),
  profileApi: ProfileApi = makeProfileApi(),
  personApi: PersonApi = makePersonApi(),
  permissionApi: PermissionMatrixApi = makePermissionMatrixApi(),
  accountApi: UserAccountApi = makeUserAccountApi(),
  auditApi: AuditApi = makeAuditApi(),
  loginHistoryApi: LoginHistoryApi = makeLoginHistoryApi(),
  designSystemApi: DesignSystemApi = makeDesignSystemApi(),
) {
  return render(
    <App
      auth={auth}
      profileApi={profileApi}
      personApi={personApi}
      accountApi={accountApi}
      permissionApi={permissionApi}
      auditApi={auditApi}
      loginHistoryApi={loginHistoryApi}
      designSystemApi={designSystemApi}
    />,
  );
}

function restoredUser(
  user: AuthenticatedUser = TEST_USER,
): ReturnType<typeof vi.fn<AuthClient['restoreSession']>> {
  return vi.fn<AuthClient['restoreSession']>().mockResolvedValue({ user, expired: false });
}

function authenticatedAuth(overrides: Partial<AuthClient> = {}): AuthClient {
  return makeAuth({
    restoreSession: restoredUser(),
    ...overrides,
  });
}

function profileApiWith(getMyProfile: ProfileApi['getMyProfile']): ProfileApi {
  return { ...makeProfileApi(), getMyProfile };
}

function mockSystemDark() {
  vi.spyOn(window, 'matchMedia').mockImplementation(
    (query: string) =>
      ({
        matches: query === '(prefers-color-scheme: dark)',
        media: query,
        onchange: null,
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
        dispatchEvent: vi.fn(() => false),
      }) as unknown as MediaQueryList,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  delete document.documentElement.dataset.theme;
  document.documentElement.style.cssText = '';
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe('authentification et session', () => {
  it('affiche l’accueil anonyme, charge la session puis démarre la connexion OIDC', async () => {
    let resolveSession: (session: RestoredSession) => void = () => undefined;
    const pending = new Promise<RestoredSession>((resolve) => {
      resolveSession = resolve;
    });
    const restoreSession = vi.fn<AuthClient['restoreSession']>().mockReturnValue(pending);
    const auth = makeAuth({ restoreSession });
    renderApp(auth);

    expect(screen.getByRole('heading', { level: 1, name: 'Unify' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');

    await act(async () => {
      resolveSession({ user: null, expired: false });
      await pending;
    });

    const loginButton = await screen.findByRole('button', { name: 'Se connecter' });
    expect(screen.getByText('Gestion associative — espace sécurisé.')).toBeInTheDocument();
    fireEvent.click(loginButton);

    expect(auth.login).toHaveBeenCalledWith('fr');
  });

  it('finalise la connexion sur l’URL de retour OIDC puis revient au tableau de bord', async () => {
    window.history.replaceState({}, '', '/auth/callback');
    const auth = makeAuth({
      isCallbackUrl: vi.fn(() => true),
      completeLogin: vi.fn<AuthClient['completeLogin']>().mockResolvedValue(TEST_USER),
    });
    renderApp(auth);

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(auth.completeLogin).toHaveBeenCalledOnce();
    expect(auth.restoreSession).not.toHaveBeenCalled();
    expect(window.location.pathname).toBe('/');
  });

  it('traite une seule fois le retour OIDC sous StrictMode', async () => {
    window.history.replaceState({}, '', '/auth/callback');
    const completeLogin = vi.fn<AuthClient['completeLogin']>().mockResolvedValue(TEST_USER);
    const auth = makeAuth({
      isCallbackUrl: vi.fn(() => true),
      completeLogin,
    });
    render(
      <StrictMode>
        <App auth={auth} profileApi={makeProfileApi()} />
      </StrictMode>,
    );

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(completeLogin).toHaveBeenCalledOnce();
  });

  it('affiche une erreur si la restauration de session échoue et signale un échec de connexion', async () => {
    const auth = makeAuth({
      restoreSession: vi.fn<AuthClient['restoreSession']>().mockRejectedValue(new Error('réseau')),
      login: vi.fn<AuthClient['login']>().mockRejectedValue(new Error('indisponible')),
    });
    renderApp(auth);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'La connexion a échoué. Veuillez réessayer.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Se connecter' }));

    expect(await screen.findByText('Impossible de démarrer la connexion.')).toBeInTheDocument();
    expect(auth.login).toHaveBeenCalledWith('fr');
  });

  it('signale l’expiration d’une session retrouvée périmée au chargement', async () => {
    const auth = makeAuth({
      restoreSession: vi
        .fn<AuthClient['restoreSession']>()
        .mockResolvedValue({ user: null, expired: true }),
    });
    renderApp(auth);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
    expect(auth.getCurrentUser).not.toHaveBeenCalled();
  });

  it('affiche une erreur si le démarrage de la connexion échoue', async () => {
    const auth = makeAuth({
      login: vi.fn<AuthClient['login']>().mockRejectedValue(new Error('indisponible')),
    });
    renderApp(auth);

    fireEvent.click(await screen.findByRole('button', { name: 'Se connecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de démarrer la connexion.',
    );
  });

  it('affiche l’espace authentifié et ferme la session à la déconnexion', async () => {
    const auth = authenticatedAuth();
    renderApp(auth);

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Bonjour Marie')).toBeInTheDocument();
    expect(screen.getByText('Marie Dupont')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));

    await waitFor(() => {
      expect(auth.logout).toHaveBeenCalledOnce();
    });
    expect(await screen.findByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('revient à l’écran de connexion avec une alerte si la déconnexion échoue', async () => {
    const auth = authenticatedAuth({
      logout: vi.fn<AuthClient['logout']>().mockRejectedValue(new Error('indisponible')),
    });
    renderApp(auth);
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de se déconnecter.');
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).not.toBeInTheDocument();
  });
});

describe('expiration et renouvellement de session', () => {
  it('signale l’expiration lorsque le renouvellement silencieux ne retrouve pas de session', async () => {
    const restoreSession = restoredUser(makeUser({ expiresAt: Date.now() + 300 }));
    const getCurrentUser = vi.fn<AuthClient['getCurrentUser']>().mockResolvedValueOnce(null);
    renderApp(makeAuth({ restoreSession, getCurrentUser }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(restoreSession).toHaveBeenCalledOnce();
    expect(getCurrentUser).toHaveBeenCalledOnce();
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('remplace la session expirée par une session renouvelée et recharge le profil', async () => {
    const renewed = makeUser({
      name: 'Marie Renouvelée',
      accessToken: 'jeton-2',
      expiresAt: null,
    });
    const restoreSession = restoredUser(makeUser({ expiresAt: Date.now() + 300 }));
    const getCurrentUser = vi.fn<AuthClient['getCurrentUser']>().mockResolvedValueOnce(renewed);
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockResolvedValue(TEST_PROFILE);
    renderApp(makeAuth({ restoreSession, getCurrentUser }), profileApiWith(getMyProfile));

    expect(await screen.findByText('Marie Renouvelée')).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenNthCalledWith(1, TEST_USER.accessToken);
    expect(getMyProfile).toHaveBeenNthCalledWith(2, 'jeton-2');
  });

  it('signale l’expiration si la vérification de session échoue', async () => {
    const restoreSession = restoredUser(makeUser({ expiresAt: Date.now() + 300 }));
    const getCurrentUser = vi
      .fn<AuthClient['getCurrentUser']>()
      .mockRejectedValueOnce(new Error('Keycloak indisponible'));
    renderApp(makeAuth({ restoreSession, getCurrentUser }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/session a expiré/);
  });

  it('renouvelle la session après une réponse 401 de l’API', async () => {
    const renewed = makeUser({ accessToken: 'jeton-2', expiresAt: null });
    const getCurrentUser = vi.fn<AuthClient['getCurrentUser']>().mockResolvedValueOnce(renewed);
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValueOnce(new ProfileApiError(401, 'HTTP 401'))
      .mockResolvedValueOnce(TEST_PROFILE);
    renderApp(authenticatedAuth({ getCurrentUser }), profileApiWith(getMyProfile));

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenNthCalledWith(2, 'jeton-2');
  });

  it('n’attend pas indéfiniment si l’API rejette un jeton inchangé', async () => {
    const getCurrentUser = vi.fn<AuthClient['getCurrentUser']>().mockResolvedValueOnce(TEST_USER);
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(401, 'HTTP 401'));
    renderApp(authenticatedAuth({ getCurrentUser }), profileApiWith(getMyProfile));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(getMyProfile).toHaveBeenCalledOnce();
  });
});

describe('profil et navigation', () => {
  it('navigue entre le tableau de bord et la page profil', async () => {
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    fireEvent.click(screen.getByRole('link', { name: 'Profil' }));

    expect(window.location.pathname).toBe('/profil');
    expect(screen.getByRole('heading', { level: 2, name: 'Mon profil' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Profil' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByText('Dupont')).toBeInTheDocument();
    expect(screen.getAllByText('marie.dupont@example.test').length).toBeGreaterThan(0);
    expect(screen.getByText('12/05/1990')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Tableau de bord' }));

    expect(window.location.pathname).toBe('/');
    expect(screen.getByRole('heading', { level: 2, name: 'Tableau de bord' })).toBeInTheDocument();
  });

  it('met à jour le nom affiché dans la coquille après édition du profil sans recharger', async () => {
    const user = userEvent.setup();
    const updated = makeProfile({
      lastName: 'Martin',
      firstName: 'Claire',
      phone: '+33 6 00 00 00 00',
    });
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockResolvedValue(TEST_PROFILE);
    const updateMyPerson = vi.fn<ProfileApi['updateMyPerson']>().mockResolvedValue(updated);
    renderApp(authenticatedAuth(), { ...makeProfileApi(), getMyProfile, updateMyPerson });
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.getByText('Marie Dupont')).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Profil' }));
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Mon profil' }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: 'Martin' } });
    fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: 'Claire' } });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Profil mis à jour.');
    expect(screen.getByText('Claire Martin')).toBeInTheDocument();
    expect(screen.queryByText('Marie Dupont')).not.toBeInTheDocument();
    expect(getMyProfile).toHaveBeenCalledTimes(1);
  }, 15_000);

  it('réessaie le chargement du profil après une erreur réseau', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makeProfile());
    renderApp(authenticatedAuth(), profileApiWith(getMyProfile));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger votre profil.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenCalledTimes(2);
  });

  it('affiche un message dédié lorsque le Compte utilisateur est désactivé', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(403, 'HTTP 403'));
    renderApp(authenticatedAuth(), profileApiWith(getMyProfile));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      /Votre Compte utilisateur est désactivé ou introuvable/,
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });
});

describe('administration des Personnes', () => {
  it('permet à l’Administrateur de lister, consulter et créer une Personne', async () => {
    const user = userEvent.setup();
    const created = makePerson({
      id: '00000000-0000-0000-0000-000000000099',
      lastName: 'Nouveau',
      firstName: 'Claire',
      birthDate: '1992-03-04',
      email: 'claire.nouveau@example.test',
      phone: null,
    });
    const listPersons = vi.fn<PersonApi['listPersons']>().mockResolvedValue(makePersonPage());
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockImplementation((_, id) => Promise.resolve(id === created.id ? created : TEST_PERSON));
    const createPerson = vi
      .fn<PersonApi['createPerson']>()
      .mockRejectedValueOnce(new PersonApiError(500, null))
      .mockResolvedValueOnce(created);
    const personApi = makePersonApi({ listPersons, getPerson, createPerson });
    renderApp(authenticatedAuth(), makeProfileApi(), personApi);

    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    const personsLink = await screen.findByRole('link', { name: 'Personnes' });
    await user.click(personsLink);

    expect(window.location.pathname).toBe('/personnes');
    expect(screen.getByRole('heading', { level: 2, name: 'Personnes' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Personnes' })).toHaveAttribute('aria-current', 'page');
    expect(await screen.findByText('Dupont')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Voir la fiche de Marie Dupont' }));
    expect(window.location.pathname).toBe(`/personnes/${TEST_PERSON.id}`);
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Fiche de la Personne' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('+33 6 12 34 56 78')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Personnes' })).toHaveAttribute('aria-current', 'page');

    await user.click(screen.getByRole('button', { name: 'Retour à la liste' }));
    expect(window.location.pathname).toBe('/personnes');
    expect(await screen.findByRole('heading', { level: 2, name: 'Personnes' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Créer une Personne' }));
    expect(window.location.pathname).toBe('/personnes/nouvelle');
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Créer une Personne' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Personnes' })).toHaveAttribute('aria-current', 'page');

    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: 'Nouveau' } });
    fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: 'Claire' } });
    fireEvent.change(screen.getByLabelText('Date de naissance'), {
      target: { value: '1992-03-04' },
    });
    fireEvent.change(screen.getByLabelText('E-mail'), {
      target: { value: 'claire.nouveau@example.test' },
    });
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de créer la Personne.');

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    await waitFor(() => {
      expect(window.location.pathname).toBe(`/personnes/${created.id}`);
    });
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Fiche de la Personne' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Nouveau')).toBeInTheDocument();
    expect(getPerson).toHaveBeenLastCalledWith(TEST_USER.accessToken, created.id);
  }, 15_000);

  it('cache le lien et refuse l’écran à un Profil non Administrateur', async () => {
    const personApi = makePersonApi();
    const accountApi = makeUserAccountApi();
    window.history.replaceState({}, '', '/personnes');
    renderApp(
      authenticatedAuth(),
      makeProfileApi(makeProfile({ profiles: ['INTERVENANT'] })),
      personApi,
      makePermissionMatrixApi(),
      accountApi,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('link', { name: 'Personnes' })).not.toBeInTheDocument();
    expect(personApi.listPersons).not.toHaveBeenCalled();
    expect(accountApi.getAccount).not.toHaveBeenCalled();
  });

  it('refuse le détail de la Personne et la gestion des Comptes utilisateur à un Profil non Administrateur', async () => {
    const personApi = makePersonApi();
    const accountApi = makeUserAccountApi();
    window.history.replaceState({}, '', `/personnes/${TEST_PERSON.id}`);
    renderApp(
      authenticatedAuth(),
      makeProfileApi(makeProfile({ profiles: ['PERSONNEL_ADMINISTRATIF'] })),
      personApi,
      makePermissionMatrixApi(),
      accountApi,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(
      screen.queryByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).not.toBeInTheDocument();
    expect(personApi.getPerson).not.toHaveBeenCalled();
    expect(accountApi.getAccount).not.toHaveBeenCalled();
  });

  it('affiche la gestion du Compte utilisateur sur le détail de la Personne pour un Administrateur', async () => {
    const accountApi = makeUserAccountApi();
    window.history.replaceState({}, '', `/personnes/${TEST_PERSON.id}`);
    renderApp(
      authenticatedAuth(),
      makeProfileApi(),
      makePersonApi(),
      makePermissionMatrixApi(),
      accountApi,
    );

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Fiche de la Personne' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(accountApi.getAccount).toHaveBeenCalledWith(TEST_USER.accessToken, TEST_PERSON.id);
    expect(
      screen.getByRole('heading', { level: 3, name: 'Anonymisation RGPD' }),
    ).toBeInTheDocument();
  }, 15_000);

  it('invite un Compte utilisateur depuis le détail de la Personne', async () => {
    const user = userEvent.setup();
    const accountApi = makeUserAccountApi({
      getAccount: vi
        .fn<UserAccountApi['getAccount']>()
        .mockRejectedValue(new AccountApiError(404, 'ACCOUNT_NOT_FOUND')),
    });
    window.history.replaceState({}, '', `/personnes/${TEST_PERSON.id}`);
    renderApp(
      authenticatedAuth(),
      makeProfileApi(),
      makePersonApi(),
      makePermissionMatrixApi(),
      accountApi,
    );

    expect(
      await screen.findByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('checkbox', { name: 'Intervenant' }));
    await user.click(screen.getByRole('button', { name: 'Envoyer l’invitation' }));
    await waitFor(() => {
      expect(accountApi.inviteAccount).toHaveBeenCalledWith(TEST_USER.accessToken, TEST_PERSON.id, [
        'INTERVENANT',
        'ELEVE_ADHERENT',
      ]);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Invitation envoyée.');
    expect(screen.getByText('Invitation en attente')).toBeInTheDocument();
  }, 15_000);

  it('n’affiche pas le lien Personnes à un Profil non Administrateur', async () => {
    renderApp(
      authenticatedAuth(),
      makeProfileApi(makeProfile({ profiles: ['PERSONNEL_ADMINISTRATIF'] })),
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.getByRole('link', { name: 'Tableau de bord' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Personnes' })).not.toBeInTheDocument();
  });

  it('affiche l’administration des Personnes en arabe RTL', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderApp(authenticatedAuth(), makeProfileApi(), makePersonApi());
    await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' });

    fireEvent.click(await screen.findByRole('link', { name: 'الأشخاص' }));

    expect(window.location.pathname).toBe('/personnes');
    expect(await screen.findByRole('heading', { level: 2, name: 'الأشخاص' })).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
    expect(await screen.findByRole('table', { name: 'قائمة الأشخاص' })).toBeInTheDocument();
    expect(screen.getByText('Dupont')).toBeInTheDocument();
  });
});

describe('matrice des permissions', () => {
  it('permet à l’Administrateur de naviguer vers la matrice des permissions', async () => {
    const user = userEvent.setup();
    const permissionApi = makePermissionMatrixApi();
    renderApp(authenticatedAuth(), makeProfileApi(), makePersonApi(), permissionApi);
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    await user.click(await screen.findByRole('link', { name: 'Matrice des permissions' }));

    expect(window.location.pathname).toBe('/permissions');
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Matrice des permissions' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Matrice des permissions' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(
      await screen.findByRole('table', { name: 'Matrice Profil → permissions' }),
    ).toBeInTheDocument();
    expect(permissionApi.getMatrix).toHaveBeenCalledWith(TEST_USER.accessToken);
    expect(permissionApi.listHistory).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
  }, 15_000);

  it('cache le lien et refuse l’écran à un Profil non Administrateur', async () => {
    const permissionApi = makePermissionMatrixApi();
    const nonAdminProfile = makeProfileApi(makeProfile({ profiles: ['INTERVENANT'] }));
    const dashboard = renderApp(
      authenticatedAuth(),
      nonAdminProfile,
      makePersonApi(),
      permissionApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.queryByRole('link', { name: 'Matrice des permissions' })).not.toBeInTheDocument();
    dashboard.unmount();

    window.history.replaceState({}, '', '/permissions');
    renderApp(authenticatedAuth(), nonAdminProfile, makePersonApi(), permissionApi);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('link', { name: 'Matrice des permissions' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Matrice des permissions' }),
    ).not.toBeInTheDocument();
    expect(permissionApi.getMatrix).not.toHaveBeenCalled();
  });

  it('affiche la matrice des permissions en arabe RTL', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderApp(authenticatedAuth(), makeProfileApi(), makePersonApi(), makePermissionMatrixApi());
    await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' });

    fireEvent.click(await screen.findByRole('link', { name: 'مصفوفة الصلاحيات' }));

    expect(window.location.pathname).toBe('/permissions');
    expect(
      await screen.findByRole('heading', { level: 2, name: 'مصفوفة الصلاحيات' }),
    ).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
    expect(
      await screen.findByRole('table', { name: 'مصفوفة الملف الشخصي إلى الصلاحيات' }),
    ).toBeInTheDocument();
    expect(screen.getAllByText('مقفلة').length).toBeGreaterThan(0);
  }, 15_000);
});

describe('journal d’audit et historique des connexions', () => {
  it('permet à l’Administrateur de naviguer vers le journal d’audit', async () => {
    const user = userEvent.setup();
    const auditApi = makeAuditApi();
    renderApp(
      authenticatedAuth(),
      makeProfileApi(),
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      auditApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    await user.click(await screen.findByRole('link', { name: 'Journal d’audit' }));

    expect(window.location.pathname).toBe('/audit');
    expect(screen.getByRole('heading', { level: 2, name: 'Journal d’audit' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Journal d’audit' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(
      await screen.findByRole('table', { name: 'Écritures du journal d’audit' }),
    ).toBeInTheDocument();
    expect(auditApi.listAuditEntries).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
  }, 15_000);

  it('cache le lien et refuse le journal d’audit à un Profil non Administrateur', async () => {
    const auditApi = makeAuditApi();
    const nonAdminProfile = makeProfileApi(makeProfile({ profiles: ['INTERVENANT'] }));
    const dashboard = renderApp(
      authenticatedAuth(),
      nonAdminProfile,
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      auditApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.queryByRole('link', { name: 'Journal d’audit' })).not.toBeInTheDocument();
    dashboard.unmount();

    window.history.replaceState({}, '', '/audit');
    renderApp(
      authenticatedAuth(),
      nonAdminProfile,
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      auditApi,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Le journal d’audit est réservé aux administrateurs.',
    );
    expect(screen.queryByRole('link', { name: 'Journal d’audit' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Journal d’audit' }),
    ).not.toBeInTheDocument();
    expect(auditApi.listAuditEntries).not.toHaveBeenCalled();
  });

  it('affiche l’historique de ses propres connexions dans le profil de tout utilisateur authentifié', async () => {
    const user = userEvent.setup();
    const loginHistoryApi = makeLoginHistoryApi();
    renderApp(
      authenticatedAuth(),
      makeProfileApi(makeProfile({ profiles: ['ELEVE_ADHERENT'] })),
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      makeAuditApi(),
      loginHistoryApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    await user.click(screen.getByRole('link', { name: 'Profil' }));

    expect(window.location.pathname).toBe('/profil');
    const history = await screen.findByRole('region', {
      name: 'Historique de mes connexions',
    });
    expect(
      within(history).getByRole('table', { name: 'Historique de mes connexions' }),
    ).toBeInTheDocument();
    expect(loginHistoryApi.listMyLoginHistory).toHaveBeenCalledWith(TEST_USER.accessToken, {
      page: 0,
      size: 20,
    });
    expect(screen.queryByRole('link', { name: 'Journal d’audit' })).not.toBeInTheDocument();
  }, 15_000);

  it('affiche le journal d’audit en arabe RTL pour un Administrateur', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    window.history.replaceState({}, '', '/audit');
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'سجل التدقيق' });
    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByRole('link', { name: 'سجل التدقيق' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(await screen.findByRole('table', { name: 'قيود سجل التدقيق' })).toBeInTheDocument();
  }, 15_000);
});

describe('langue, direction et thème', () => {
  it('bascule toute l’interface en arabe RTL, transmet la langue à Keycloak et conserve le choix', async () => {
    const auth = makeAuth();
    const { unmount } = renderApp(auth);
    expect(document.documentElement.lang).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');

    fireEvent.change(await screen.findByLabelText('Langue'), { target: { value: 'ar' } });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
    expect(screen.getByRole('button', { name: 'تسجيل الدخول' })).toBeInTheDocument();
    expect(screen.getByText('إدارة الجمعية — مساحة آمنة.')).toBeInTheDocument();
    expect(screen.getByLabelText('اللغة')).toHaveValue('ar');
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ar');

    fireEvent.click(screen.getByRole('button', { name: 'تسجيل الدخول' }));
    expect(auth.login).toHaveBeenCalledWith('ar');

    unmount();
    renderApp();

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(await screen.findByRole('button', { name: 'تسجيل الدخول' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('اللغة'), { target: { value: 'fr' } });
    expect(document.documentElement.lang).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('affiche les écrans authentifiés en arabe avec les formats français préservés', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderApp(authenticatedAuth());

    expect(
      await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' }),
    ).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
    expect(within(screen.getByRole('main')).getByText('مسؤول')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'الملف الشخصي' }));

    expect(screen.getByRole('heading', { level: 2, name: 'ملفي الشخصي' })).toBeInTheDocument();
    expect(screen.getByText('12/05/1990')).toBeInTheDocument();
    expect(screen.getAllByText('marie.dupont@example.test').length).toBeGreaterThan(0);
  });

  it('bascule toute l’interface en anglais LTR, propose les trois langues et transmet en à Keycloak', async () => {
    const auth = makeAuth();
    const { unmount } = renderApp(auth);
    expect(document.documentElement.lang).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');

    const languageSelect = await screen.findByLabelText('Langue');
    expect(
      Array.from(languageSelect.querySelectorAll('option'), (option) => option.textContent),
    ).toEqual(['Français', 'العربية', 'English']);

    fireEvent.change(languageSelect, { target: { value: 'en' } });

    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    const baseFont = document.documentElement.style.getPropertyValue('--font-family-base');
    expect(baseFont).toContain('Geist');
    expect(baseFont).not.toContain('Arabic');
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.getByText('Association management — secure space.')).toBeInTheDocument();
    expect(screen.getByLabelText('Language')).toHaveValue('en');
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('en');

    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(auth.login).toHaveBeenCalledWith('en');

    unmount();
    renderApp();

    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('affiche les écrans authentifiés en anglais avec les libellés de Profils anglais et les formats français', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    renderApp(authenticatedAuth());

    expect(await screen.findByRole('heading', { level: 2, name: 'Dashboard' })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Geist',
    );
    expect(within(screen.getByRole('main')).getByText('Administrator')).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByText('Student / Member')).toBeInTheDocument();
    expect(screen.getByText('Hello Marie')).toBeInTheDocument();
    expect(screen.getByText('Today’s date').nextElementSibling).toHaveTextContent(
      /^\d{2}\/\d{2}\/\d{4}$/,
    );
    expect(screen.getByText('Paris time').nextElementSibling).toHaveTextContent(/^\d{2}:\d{2}$/);

    fireEvent.click(screen.getByRole('link', { name: 'Profile' }));

    expect(screen.getByRole('heading', { level: 2, name: 'My profile' })).toBeInTheDocument();
    expect(screen.getByText('Date of birth').nextElementSibling).toHaveTextContent('12/05/1990');
    const regional = screen.getByRole('region', { name: 'Regional formats' });
    expect(within(regional).getByText('Date').nextElementSibling).toHaveTextContent(
      /^\d{2}\/\d{2}\/\d{4}$/,
    );
    expect(within(regional).getByText('Time (24 h)').nextElementSibling).toHaveTextContent(
      /^\d{2}:\d{2}$/,
    );
    expect(within(regional).getByText('Sample amount (EUR)').nextElementSibling).toHaveTextContent(
      '1 234,56 €',
    );
    expect(within(regional).getByText('Time zone').nextElementSibling).toHaveTextContent(
      'Europe/Paris',
    );

    fireEvent.click(screen.getByRole('link', { name: 'People' }));

    expect(screen.getByRole('heading', { level: 2, name: 'People' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Create a Person' })).toBeInTheDocument();
    expect(await screen.findByRole('table', { name: 'List of People' })).toBeInTheDocument();
  }, 15_000);

  it('suit le thème système par défaut, bascule clair/sombre, permet le retour au système et conserve le choix', async () => {
    mockSystemDark();
    const first = renderApp();

    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.style.colorScheme).toBe('dark');
    expect(screen.queryByRole('button', { name: 'Suivre le système' })).not.toBeInTheDocument();

    fireEvent.click(await screen.findByRole('button', { name: 'Passer au thème clair' }));

    expect(document.documentElement.dataset.theme).toBe('light');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
    expect(screen.getByRole('button', { name: 'Passer au thème sombre' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Suivre le système' }));

    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('system');
    expect(screen.queryByRole('button', { name: 'Suivre le système' })).not.toBeInTheDocument();
    first.unmount();

    const second = renderApp();
    expect(document.documentElement.dataset.theme).toBe('dark');
    fireEvent.click(await screen.findByRole('button', { name: 'Passer au thème clair' }));
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
    second.unmount();

    renderApp();
    expect(document.documentElement.dataset.theme).toBe('light');
    expect(screen.getByRole('button', { name: 'Passer au thème sombre' })).toBeInTheDocument();
  });
});

describe('accessibilité de base', () => {
  it('navigue au clavier dans l’accueil anonyme et active la connexion avec Entrée', async () => {
    const user = userEvent.setup();
    const auth = makeAuth();
    renderApp(auth);

    const loginButton = await screen.findByRole('button', { name: 'Se connecter' });
    const skipLink = screen.getByRole('link', { name: 'Aller au contenu principal' });
    expect(skipLink).toHaveAttribute('href', '#contenu');
    expect(screen.getByRole('banner')).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveAttribute('id', 'contenu');

    const languageSelect = screen.getByLabelText('Langue');
    const themeButton = screen.getByRole('button', { name: 'Passer au thème sombre' });

    await user.tab();
    expect(skipLink).toHaveFocus();
    await user.tab();
    expect(languageSelect).toHaveFocus();
    await user.tab();
    expect(themeButton).toHaveFocus();
    await user.tab();
    expect(loginButton).toHaveFocus();

    await user.keyboard('{Enter}');
    expect(auth.login).toHaveBeenCalledWith('fr');
  });

  it('navigue au clavier dans la navigation de l’espace authentifié et ouvre le profil avec Entrée', async () => {
    const user = userEvent.setup();
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    const nav = screen.getByRole('navigation', { name: 'Navigation principale' });
    const dashboardLink = within(nav).getByRole('link', { name: 'Tableau de bord' });
    const profileLink = within(nav).getByRole('link', { name: 'Profil' });
    const collapseButton = screen.getByRole('button', { name: 'Réduire la navigation' });
    expect(dashboardLink).toHaveAttribute('aria-current', 'page');
    expect(profileLink).not.toHaveAttribute('aria-current');

    await user.tab();
    expect(screen.getByRole('link', { name: 'Aller au contenu principal' })).toHaveFocus();
    await user.tab();
    expect(collapseButton).toHaveFocus();
    await user.tab();
    expect(dashboardLink).toHaveFocus();
    await user.tab();
    expect(profileLink).toHaveFocus();

    await user.keyboard('{Enter}');
    expect(window.location.pathname).toBe('/profil');
    expect(screen.getByRole('heading', { level: 2, name: 'Mon profil' })).toBeInTheDocument();
    expect(profileLink).toHaveAttribute('aria-current', 'page');

    const logoutButton = screen.getByRole('button', { name: 'Se déconnecter' });
    logoutButton.focus();
    expect(logoutButton).toHaveFocus();
  });

  it('expose des libellés arabes accessibles aux contrôles', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' });

    expect(screen.getByRole('navigation', { name: 'التنقل الرئيسي' })).toBeInTheDocument();
    expect(screen.getByLabelText('اللغة')).toHaveValue('ar');
    expect(screen.getByRole('button', { name: 'التبديل إلى المظهر الداكن' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'تسجيل الخروج' })).toBeInTheDocument();
  });
});

describe('administration du design system', () => {
  it('permet à l’Administrateur de naviguer vers l’administration du design system', async () => {
    const user = userEvent.setup();
    const designSystemApi = makeDesignSystemApi();
    renderApp(
      authenticatedAuth(),
      makeProfileApi(),
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      makeAuditApi(),
      makeLoginHistoryApi(),
      designSystemApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    await user.click(await screen.findByRole('link', { name: 'Design system' }));

    expect(window.location.pathname).toBe('/administration/design-system');
    expect(screen.getByRole('heading', { level: 2, name: 'Design system' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Design system' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(
      await screen.findByRole('table', { name: 'Thèmes du design system' }),
    ).toBeInTheDocument();
    expect(designSystemApi.listThemes).toHaveBeenCalledWith(TEST_USER.accessToken);
  }, 15_000);

  it('cache le lien et refuse l’administration du design system à un Profil non Administrateur', async () => {
    const designSystemApi = makeDesignSystemApi();
    const nonAdminProfile = makeProfileApi(makeProfile({ profiles: ['INTERVENANT'] }));
    const dashboard = renderApp(
      authenticatedAuth(),
      nonAdminProfile,
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      makeAuditApi(),
      makeLoginHistoryApi(),
      designSystemApi,
    );
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.queryByRole('link', { name: 'Design system' })).not.toBeInTheDocument();
    dashboard.unmount();

    window.history.replaceState({}, '', '/administration/design-system');
    renderApp(
      authenticatedAuth(),
      nonAdminProfile,
      makePersonApi(),
      makePermissionMatrixApi(),
      makeUserAccountApi(),
      makeAuditApi(),
      makeLoginHistoryApi(),
      designSystemApi,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('link', { name: 'Design system' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Design system' }),
    ).not.toBeInTheDocument();
    expect(designSystemApi.listThemes).not.toHaveBeenCalled();
  });

  it('affiche l’administration du design system en arabe RTL pour un Administrateur', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    window.history.replaceState({}, '', '/administration/design-system');
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'نظام التصميم' });
    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByRole('link', { name: 'نظام التصميم' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(await screen.findByRole('table', { name: 'مظاهر نظام التصميم' })).toBeInTheDocument();
  });
});

describe('page publique de confirmation d’e-mail', () => {
  it('rend la page sans session ni garde d’authentification et confirme le jeton', async () => {
    window.history.replaceState({}, '', '/confirmer-email?token=jeton-url');
    const restoreSession = vi.fn<AuthClient['restoreSession']>();
    const getCurrentUser = vi.fn<AuthClient['getCurrentUser']>();
    const login = vi.fn<AuthClient['login']>().mockResolvedValue();
    const auth = makeAuth({ restoreSession, getCurrentUser, login });
    const confirm = vi.fn<ProfileApi['confirmEmailChange']>().mockResolvedValue();
    const profileApi: ProfileApi = { ...makeProfileApi(), confirmEmailChange: confirm };

    renderApp(auth, profileApi);

    expect(await screen.findByText('Adresse e-mail confirmée')).toBeInTheDocument();
    expect(confirm).toHaveBeenCalledWith('jeton-url');
    expect(restoreSession).not.toHaveBeenCalled();
    expect(getCurrentUser).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Se connecter' }));
    expect(login).toHaveBeenCalledWith('fr');
  });

  it('affiche l’erreur localisée lorsque le jeton est refusé', async () => {
    window.history.replaceState({}, '', '/confirmer-email?token=jeton-expire');
    const confirm = vi
      .fn<ProfileApi['confirmEmailChange']>()
      .mockRejectedValue(new ProfileApiError(400, 'Message', 'INVALID_EMAIL_CHANGE_TOKEN'));
    const profileApi: ProfileApi = { ...makeProfileApi(), confirmEmailChange: confirm };

    renderApp(makeAuth(), profileApi);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Ce lien de confirmation est invalide, expiré ou déjà utilisé.',
    );
  });
});

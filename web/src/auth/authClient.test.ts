import { OidcClient, User, UserManager } from 'oidc-client-ts';
import { describe, expect, it, vi } from 'vitest';
import {
  OidcAuthClient,
  buildUserManagerSettings,
  createUserManager,
  type UserManagerLike,
} from './authClient';
import type { OidcConfig } from './oidcConfig';

const config: OidcConfig = {
  issuer: 'http://localhost:8180/realms/unify',
  clientId: 'unify-web',
  redirectUri: 'http://localhost:5173/auth/callback',
  postLogoutRedirectUri: 'http://localhost:5173/',
  scope: 'openid profile email',
};

function user(profile: Record<string, unknown> & { sub: string }, expiresAt = 1893456000): User {
  return new User({
    access_token: 'access-token',
    token_type: 'Bearer',
    expires_at: expiresAt,
    profile: {
      iss: 'http://localhost:8180/realms/unify',
      aud: ['unify-web'],
      exp: 1893456000,
      iat: 1893452400,
      ...profile,
    },
  });
}

function fakeManager(userValue: User | null = null): UserManagerLike {
  return {
    getUser: vi.fn().mockResolvedValue(userValue),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    signinRedirectCallback: vi
      .fn()
      .mockResolvedValue(user({ sub: 'sub-1', email: 'invite@example.test' })),
    signinSilent: vi.fn().mockResolvedValue(null),
    removeUser: vi.fn().mockResolvedValue(undefined),
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
  };
}

describe('client OIDC public', () => {
  it('génère une requête Authorization Code + PKCE S256 sans secret client', async () => {
    const client = new OidcClient({
      ...buildUserManagerSettings(config),
      metadata: {
        issuer: config.issuer,
        authorization_endpoint: `${config.issuer}/protocol/openid-connect/auth`,
        token_endpoint: `${config.issuer}/protocol/openid-connect/token`,
        end_session_endpoint: `${config.issuer}/protocol/openid-connect/logout`,
        jwks_uri: `${config.issuer}/protocol/openid-connect/certs`,
      },
    });

    const request = await client.createSigninRequest({});
    const url = new URL(request.url);

    expect(url.searchParams.get('client_id')).toBe('unify-web');
    expect(url.searchParams.get('response_type')).toBe('code');
    expect(url.searchParams.get('redirect_uri')).toBe(config.redirectUri);
    expect(url.searchParams.get('code_challenge_method')).toBe('S256');
    expect(url.searchParams.get('code_challenge')).toMatch(/^[A-Za-z0-9_-]+$/);
    expect(url.searchParams.has('client_secret')).toBe(false);
  });

  it('crée un UserManager standard pour la session navigateur', () => {
    const manager: UserManager = createUserManager(config);

    expect(manager).toBeInstanceOf(UserManager);
  });
});

describe('OidcAuthClient', () => {
  it('retourne l’utilisateur courant avec son jeton et son expiration', async () => {
    const manager = fakeManager(
      user({
        sub: 'sub-1',
        email: 'utilisateur@example.test',
        name: 'Utilisateur Test',
      }),
    );
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.getCurrentUser()).resolves.toEqual({
      email: 'utilisateur@example.test',
      name: 'Utilisateur Test',
      accessToken: 'access-token',
      expiresAt: 1893456000000,
    });
  });

  it('se replie sur le courriel comme nom si le profil n’a pas de nom', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', preferred_username: 'invite@example.test' }));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.getCurrentUser()).resolves.toEqual({
      email: 'invite@example.test',
      name: 'invite@example.test',
      accessToken: 'access-token',
      expiresAt: 1893456000000,
    });
  });

  it('laisse l’expiration absente à null si le jeton n’en porte pas', async () => {
    const withoutExpiry = new User({
      access_token: 'access-token',
      token_type: 'Bearer',
      profile: {
        iss: config.issuer,
        aud: ['unify-web'],
        exp: 1893456000,
        iat: 1893452400,
        sub: 'sub-1',
        email: 'sans-expiration@example.test',
      },
    });
    const auth = new OidcAuthClient(fakeManager(withoutExpiry), () => '/');

    await expect(auth.getCurrentUser()).resolves.toMatchObject({ expiresAt: null });
  });

  it('retourne null sans session', async () => {
    const auth = new OidcAuthClient(fakeManager(null), () => '/');

    await expect(auth.getCurrentUser()).resolves.toBeNull();
  });

  it('restaure une session valide sans tenter de renouvellement', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', email: 'valide@example.test' }));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.restoreSession()).resolves.toEqual({
      user: {
        email: 'valide@example.test',
        name: 'valide@example.test',
        accessToken: 'access-token',
        expiresAt: 1893456000000,
      },
      expired: false,
    });
    expect(manager.signinSilent).not.toHaveBeenCalled();
  });

  it('signale une session expirée non renouvelable', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', email: 'ancien@example.test' }, 1));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.restoreSession()).resolves.toEqual({ user: null, expired: true });
  });

  it('signale une session expirée lorsque le renouvellement silencieux échoue', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', email: 'ancien@example.test' }, 1));
    manager.signinSilent = vi.fn().mockRejectedValue(new Error('refresh expiré'));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.restoreSession()).resolves.toEqual({ user: null, expired: true });
    expect(manager.removeUser).toHaveBeenCalledOnce();
  });

  it('ne signale pas d’expiration sans session stockée', async () => {
    const auth = new OidcAuthClient(fakeManager(null), () => '/');

    await expect(auth.restoreSession()).resolves.toEqual({ user: null, expired: false });
  });

  it('renouvelle silencieusement une session expirée', async () => {
    const renewed = user({ sub: 'sub-1', email: 'renouvele@example.test' });
    const manager = fakeManager(user({ sub: 'sub-1', email: 'ancien@example.test' }, 1));
    manager.signinSilent = vi.fn().mockResolvedValue(renewed);
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.getCurrentUser()).resolves.toEqual({
      email: 'renouvele@example.test',
      name: 'renouvele@example.test',
      accessToken: 'access-token',
      expiresAt: 1893456000000,
    });
    expect(manager.signinSilent).toHaveBeenCalledOnce();
  });

  it('efface la session lorsque le renouvellement silencieux échoue', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', email: 'ancien@example.test' }, 1));
    manager.signinSilent = vi.fn().mockRejectedValue(new Error('refresh expiré'));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.getCurrentUser()).resolves.toBeNull();
    expect(manager.removeUser).toHaveBeenCalledOnce();
  });

  it('détecte l’URL de retour OIDC', () => {
    const auth = new OidcAuthClient(fakeManager(), () => '/auth/callback');

    expect(auth.isCallbackUrl()).toBe(true);
    expect(new OidcAuthClient(fakeManager(), () => '/').isCallbackUrl()).toBe(false);
  });

  it('délègue la connexion, le retour de callback et la déconnexion au UserManager', async () => {
    const manager = fakeManager();
    const auth = new OidcAuthClient(manager, () => '/');

    await auth.login();
    expect(manager.signinRedirect).toHaveBeenCalledWith({ ui_locales: 'fr' });

    await expect(auth.completeLogin()).resolves.toEqual({
      email: 'invite@example.test',
      name: 'invite@example.test',
      accessToken: 'access-token',
      expiresAt: 1893456000000,
    });
    expect(manager.signinRedirectCallback).toHaveBeenCalledOnce();

    await auth.logout();
    expect(manager.signoutRedirect).toHaveBeenCalledOnce();
    expect(manager.removeUser).toHaveBeenCalledOnce();
  });

  it('transmet la langue choisie à Keycloak pour les écrans de connexion', async () => {
    const manager = fakeManager();
    const auth = new OidcAuthClient(manager, () => '/');

    await auth.login('ar');

    expect(manager.signinRedirect).toHaveBeenCalledWith({ ui_locales: 'ar' });
  });

  it('transmet aussi l’anglais à Keycloak pour les écrans de connexion', async () => {
    const manager = fakeManager();
    const auth = new OidcAuthClient(manager, () => '/');

    await auth.login('en');

    expect(manager.signinRedirect).toHaveBeenCalledWith({ ui_locales: 'en' });
  });

  it('efface la session locale même si la redirection de déconnexion échoue', async () => {
    const manager = fakeManager();
    manager.signoutRedirect = vi.fn().mockRejectedValue(new Error('Keycloak indisponible'));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.logout()).rejects.toThrow('Keycloak indisponible');
    expect(manager.removeUser).toHaveBeenCalledOnce();
  });

  it('conserve l’erreur de déconnexion même si l’effacement local échoue', async () => {
    const manager = fakeManager();
    manager.signoutRedirect = vi.fn().mockRejectedValue(new Error('Keycloak indisponible'));
    manager.removeUser = vi.fn().mockRejectedValue(new Error('stockage indisponible'));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.logout()).rejects.toThrow('Keycloak indisponible');
  });
});

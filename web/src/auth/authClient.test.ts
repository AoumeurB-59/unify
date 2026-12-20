import { User } from 'oidc-client-ts';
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

function user(profile: Record<string, unknown> & { sub: string }): User {
  return new User({
    access_token: 'access-token',
    token_type: 'Bearer',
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
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
  };
}

describe('settings OIDC', () => {
  it('configure un client public en Authorization Code sans secret', () => {
    const settings = buildUserManagerSettings(config);

    expect(settings.authority).toBe(config.issuer);
    expect(settings.client_id).toBe('unify-web');
    expect(settings.redirect_uri).toBe(config.redirectUri);
    expect(settings.post_logout_redirect_uri).toBe(config.postLogoutRedirectUri);
    expect(settings.response_type).toBe('code');
    expect(settings.scope).toBe('openid profile email');
    expect(settings.automaticSilentRenew).toBe(false);
    expect(settings).not.toHaveProperty('client_secret');
  });

  it('crée un UserManager standard avec ces paramètres', () => {
    const manager = createUserManager(config);

    expect(manager.settings.authority).toBe(config.issuer);
    expect(manager.settings.client_id).toBe('unify-web');
    expect(manager.settings.response_type).toBe('code');
  });
});

describe('OidcAuthClient', () => {
  it('retourne l’utilisateur courant lorsqu’une session existe', async () => {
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
    });
  });

  it('se replie sur le courriel comme nom si le profil n’a pas de nom', async () => {
    const manager = fakeManager(user({ sub: 'sub-1', preferred_username: 'invite@example.test' }));
    const auth = new OidcAuthClient(manager, () => '/');

    await expect(auth.getCurrentUser()).resolves.toEqual({
      email: 'invite@example.test',
      name: 'invite@example.test',
    });
  });

  it('retourne null sans session', async () => {
    const auth = new OidcAuthClient(fakeManager(null), () => '/');

    await expect(auth.getCurrentUser()).resolves.toBeNull();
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
    expect(manager.signinRedirect).toHaveBeenCalledOnce();

    await expect(auth.completeLogin()).resolves.toEqual({
      email: 'invite@example.test',
      name: 'invite@example.test',
    });
    expect(manager.signinRedirectCallback).toHaveBeenCalledOnce();

    await auth.logout();
    expect(manager.signoutRedirect).toHaveBeenCalledOnce();
  });
});

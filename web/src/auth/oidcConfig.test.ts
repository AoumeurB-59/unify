import { describe, expect, it } from 'vitest';
import { CALLBACK_PATH, buildOidcConfig } from './oidcConfig';

describe('buildOidcConfig', () => {
  it('par défaut, cible le realm Keycloak local et le client public web', () => {
    const config = buildOidcConfig({}, { origin: 'http://localhost:5173' });

    expect(config.issuer).toBe('http://localhost:8180/realms/unify');
    expect(config.clientId).toBe('unify-web');
    expect(config.redirectUri).toBe('http://localhost:5173/auth/callback');
    expect(config.postLogoutRedirectUri).toBe('http://localhost:5173/');
    expect(config.scope).toBe('openid profile email');
  });

  it('utilise CALLBACK_PATH pour l’URL de retour', () => {
    const config = buildOidcConfig(
      { VITE_OIDC_ISSUER: 'https://auth.example.test/realms/unify' },
      { origin: 'https://app.example.test' },
    );

    expect(config.issuer).toBe('https://auth.example.test/realms/unify');
    expect(config.redirectUri).toBe(`https://app.example.test${CALLBACK_PATH}`);
  });

  it('accepte un identifiant client et des scopes configurés par l’environnement', () => {
    const config = buildOidcConfig(
      { VITE_OIDC_CLIENT_ID: 'autre-client', VITE_OIDC_SCOPE: 'openid' },
      { origin: 'http://localhost:5173' },
    );

    expect(config.clientId).toBe('autre-client');
    expect(config.scope).toBe('openid');
  });
});

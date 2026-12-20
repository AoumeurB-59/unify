export interface OidcConfig {
  issuer: string;
  clientId: string;
  redirectUri: string;
  postLogoutRedirectUri: string;
  scope: string;
}

export const CALLBACK_PATH = '/auth/callback';

export function buildOidcConfig(
  env: {
    VITE_OIDC_ISSUER?: string;
    VITE_OIDC_CLIENT_ID?: string;
    VITE_OIDC_SCOPE?: string;
  },
  location: Pick<Location, 'origin'>,
): OidcConfig {
  return {
    issuer: env.VITE_OIDC_ISSUER ?? 'http://localhost:8180/realms/unify',
    clientId: env.VITE_OIDC_CLIENT_ID ?? 'unify-web',
    redirectUri: `${location.origin}${CALLBACK_PATH}`,
    postLogoutRedirectUri: `${location.origin}/`,
    scope: env.VITE_OIDC_SCOPE ?? 'openid profile email',
  };
}

export const oidcConfig: OidcConfig = buildOidcConfig(import.meta.env, window.location);

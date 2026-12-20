/**
 * Déclaration du client public OIDC du squelette React Native (ADR 0034) :
 * Authorization Code + PKCE, aucun secret embarqué, aucun écran au lot 1.
 */
export interface PublicOidcClientConfig {
  readonly issuer: string;
  readonly clientId: string;
  readonly redirectUri: string;
  readonly postLogoutRedirectUri: string;
  readonly scope: string;
  readonly responseType: 'code';
  readonly usePkce: true;
  readonly tokenEndpointAuthMethod: 'none';
}

export const mobileOidcClient: PublicOidcClientConfig = {
  issuer: 'http://localhost:8180/realms/unify',
  clientId: 'unify-mobile',
  redirectUri: 'unifymobile://auth/callback',
  postLogoutRedirectUri: 'unifymobile://auth/callback',
  scope: 'openid profile email',
  responseType: 'code',
  usePkce: true,
  tokenEndpointAuthMethod: 'none',
};

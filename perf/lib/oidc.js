import crypto from 'k6/crypto';
import http from 'k6/http';

const KEYCLOAK_URL = __ENV.KEYCLOAK_URL || 'http://keycloak:8080';
const WEB_REDIRECT_URI = __ENV.WEB_REDIRECT_URI || 'http://localhost:5173/auth/callback';
const REALM = 'unify';

function randomString(length) {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  let value = '';
  for (let index = 0; index < length; index += 1) {
    value += alphabet.charAt(Math.floor(Math.random() * alphabet.length));
  }
  return value;
}

function codeChallenge(verifier) {
  const digest = crypto.sha256(verifier, 'base64');
  return digest.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function decodeAttribute(value) {
  return value.replace(/&amp;/g, '&').replace(/&#x2F;/g, '/').replace(/&quot;/g, '"');
}

function headerValue(headers, name) {
  const wanted = name.toLowerCase();
  for (const key of Object.keys(headers)) {
    if (key.toLowerCase() === wanted) {
      return headers[key];
    }
  }
  return '';
}

/**
 * Obtient un jeton d'accès par le vrai flux OIDC Authorization Code + PKCE du client public
 * `unify-web`, avec un compte sans action requise en attente.
 */
export function login(email, password) {
  http.cookieJar().clear(KEYCLOAK_URL);
  const verifier = randomString(64);
  const challenge = codeChallenge(verifier);
  const state = randomString(24);
  const authorizeUrl =
    `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/auth` +
    `?client_id=unify-web` +
    `&redirect_uri=${encodeURIComponent(WEB_REDIRECT_URI)}` +
    `&response_type=code` +
    `&scope=${encodeURIComponent('openid profile email')}` +
    `&state=${state}` +
    `&code_challenge=${challenge}` +
    `&code_challenge_method=S256` +
    `&prompt=login`;

  const loginPage = http.get(authorizeUrl, { redirects: 0, tags: { flow: 'oidc-login' } });
  if (loginPage.status !== 200) {
    throw new Error(`Page de connexion Keycloak inattendue (HTTP ${loginPage.status})`);
  }
  const actionMatch = /id="kc-form-login"[^>]*action="([^"]+)"/.exec(loginPage.body);
  if (actionMatch === null) {
    throw new Error('Formulaire de connexion Keycloak introuvable');
  }
  let action = decodeAttribute(actionMatch[1]);
  action = action.replace(/^http:\/\/localhost:8180/, KEYCLOAK_URL);

  const submit = http.post(
    action,
    { username: email, password: password, credentialId: '' },
    { redirects: 0, tags: { flow: 'oidc-login' } },
  );
  if (submit.status !== 302 && submit.status !== 303) {
    throw new Error(`Connexion Keycloak refusée pour ${email} (HTTP ${submit.status})`);
  }
  const location = headerValue(submit.headers, 'Location');
  const codeMatch = /[?&]code=([^&]+)/.exec(location);
  if (codeMatch === null) {
    throw new Error(`Code d'autorisation absent pour ${email} : ${location}`);
  }
  const code = decodeURIComponent(codeMatch[1]);

  const tokenResponse = http.post(
    `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/token`,
    {
      grant_type: 'authorization_code',
      client_id: 'unify-web',
      code: code,
      redirect_uri: WEB_REDIRECT_URI,
      code_verifier: verifier,
    },
    { tags: { flow: 'oidc-token' } },
  );
  if (tokenResponse.status !== 200) {
    throw new Error(`Échange du code refusé (HTTP ${tokenResponse.status}) : ${tokenResponse.body}`);
  }
  const token = tokenResponse.json();
  if (typeof token.access_token !== 'string') {
    throw new Error("Jeton d'accès absent de la réponse Keycloak");
  }
  return token.access_token;
}

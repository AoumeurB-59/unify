import type { Page, Route } from '@playwright/test';

export const FAKE_SESSION_KEY = 'oidc.user:http://localhost:8180/realms/unify:unify-web';
const FAKE_ISSUER = 'http://localhost:8180/realms/unify';
const FAKE_CLIENT_ID = 'unify-web';

export interface FakeProfile {
  personId: string;
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone: string | null;
  pendingEmail: string | null;
  pendingEmailExpiresAt: string | null;
  profiles: string[];
}

export const DEFAULT_PROFILE: FakeProfile = {
  personId: '11111111-1111-1111-1111-111111111111',
  lastName: 'Martin',
  firstName: 'Camille',
  birthDate: '1990-05-12',
  email: 'camille.martin@example.test',
  phone: '+33 6 12 34 56 78',
  pendingEmail: null,
  pendingEmailExpiresAt: null,
  profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
};

export async function mockKeycloak(page: Page): Promise<void> {
  await page.route('http://localhost:8180/**', async (route: Route) => {
    const url = route.request().url();
    if (url.includes('/.well-known/openid-configuration')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        headers: { 'Access-Control-Allow-Origin': '*' },
        body: JSON.stringify({
          issuer: FAKE_ISSUER,
          authorization_endpoint: `${FAKE_ISSUER}/protocol/openid-connect/auth`,
          token_endpoint: `${FAKE_ISSUER}/protocol/openid-connect/token`,
          userinfo_endpoint: `${FAKE_ISSUER}/protocol/openid-connect/userinfo`,
          end_session_endpoint: `${FAKE_ISSUER}/protocol/openid-connect/logout`,
          jwks_uri: `${FAKE_ISSUER}/protocol/openid-connect/certs`,
          response_types_supported: ['code'],
          subject_types_supported: ['public'],
          id_token_signing_alg_values_supported: ['RS256'],
        }),
      });
      return;
    }
    await route.fulfill({
      status: 200,
      contentType: 'text/html; charset=utf-8',
      body: '<!doctype html><html lang="fr"><head><title>Keycloak simulé</title></head><body><h1>Connexion Keycloak simulée</h1></body></html>',
    });
  });
}

export async function seedAuthenticatedSession(
  page: Page,
  profile: FakeProfile = DEFAULT_PROFILE,
): Promise<void> {
  await page.addInitScript(
    ({ key, issuer, clientId, userProfile }) => {
      const now = Math.floor(Date.now() / 1000);
      window.sessionStorage.setItem(
        key,
        JSON.stringify({
          id_token: 'fake-id-token',
          session_state: null,
          access_token: 'fake-access-token',
          refresh_token: null,
          token_type: 'Bearer',
          scope: 'openid profile email',
          profile: {
            sub: userProfile.personId,
            iss: issuer,
            aud: clientId,
            exp: now + 3600,
            iat: now,
            email: userProfile.email,
            name: `${userProfile.firstName} ${userProfile.lastName}`,
            preferred_username: userProfile.email,
            given_name: userProfile.firstName,
            family_name: userProfile.lastName,
          },
          expires_at: now + 3600,
        }),
      );
    },
    { key: FAKE_SESSION_KEY, issuer: FAKE_ISSUER, clientId: FAKE_CLIENT_ID, userProfile: profile },
  );
}

export async function mockApi(page: Page, profile: FakeProfile = DEFAULT_PROFILE): Promise<void> {
  let currentProfile = { ...profile };
  await page.route('**/api/v1/me/login-history*', async (route: Route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        items: [
          {
            id: '22222222-2222-2222-2222-222222222222',
            occurredAt: '2026-12-23T10:15:30Z',
            eventType: 'LOGIN_SUCCEEDED',
            details: { clientId: FAKE_CLIENT_ID },
          },
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    });
  });
  await page.route('**/api/v1/me', async (route: Route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(currentProfile),
    });
  });
  await page.route('**/api/v1/me/email', async (route: Route) => {
    const method = route.request().method();
    if (method === 'PUT') {
      const payload = route.request().postDataJSON() as Record<string, unknown> | null;
      const rawEmail = payload?.email;
      if (typeof rawEmail !== 'string' || rawEmail.trim().length === 0) {
        await route.fulfill({
          status: 400,
          contentType: 'application/json',
          body: JSON.stringify({
            code: 'VALIDATION_ERROR',
            message: 'La requête contient des champs invalides.',
            details: [{ field: 'email', code: 'REQUIRED' }],
          }),
        });
        return;
      }
      const normalized = rawEmail.trim().toLowerCase();
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalized)) {
        await route.fulfill({
          status: 400,
          contentType: 'application/json',
          body: JSON.stringify({
            code: 'VALIDATION_ERROR',
            message: 'La requête contient des champs invalides.',
            details: [{ field: 'email', code: 'INVALID_EMAIL' }],
          }),
        });
        return;
      }
      if (normalized === currentProfile.email) {
        await route.fulfill({ status: 204 });
        return;
      }
      const expiresAt = new Date(Date.now() + 24 * 3600 * 1000).toISOString();
      currentProfile = {
        ...currentProfile,
        pendingEmail: normalized,
        pendingEmailExpiresAt: expiresAt,
      };
      await route.fulfill({
        status: 202,
        contentType: 'application/json',
        body: JSON.stringify({ pendingEmail: normalized, pendingEmailExpiresAt: expiresAt }),
      });
      return;
    }
    if (method === 'DELETE') {
      currentProfile = { ...currentProfile, pendingEmail: null, pendingEmailExpiresAt: null };
      await route.fulfill({ status: 204 });
      return;
    }
    await route.fallback();
  });
  await page.route('**/api/v1/me/person', async (route: Route) => {
    if (route.request().method() !== 'PUT') {
      await route.fallback();
      return;
    }
    const payload = route.request().postDataJSON() as Record<string, unknown> | null;
    if (payload === null || typeof payload.birthDate !== 'string' || payload.birthDate === '') {
      await route.fulfill({
        status: 400,
        contentType: 'application/json',
        body: JSON.stringify({
          code: 'VALIDATION_ERROR',
          message: 'La requête contient des champs invalides.',
          details: [{ field: 'birthDate', code: 'REQUIRED' }],
        }),
      });
      return;
    }
    currentProfile = {
      ...currentProfile,
      lastName: typeof payload.lastName === 'string' ? payload.lastName : currentProfile.lastName,
      firstName:
        typeof payload.firstName === 'string' ? payload.firstName : currentProfile.firstName,
      birthDate: payload.birthDate,
      phone: typeof payload.phone === 'string' ? payload.phone : null,
    };
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(currentProfile),
    });
  });
}

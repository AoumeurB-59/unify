import type { Page, Route } from '@playwright/test';
import type {
  EffectivePermission,
  ProfileCatalogEntry,
  ProfileDetails,
} from '../../src/api/profile';

export const FAKE_SESSION_KEY = 'oidc.user:http://localhost:8180/realms/unify:unify-web';
const FAKE_ISSUER = 'http://localhost:8180/realms/unify';
const FAKE_CLIENT_ID = 'unify-web';

export const DEFAULT_EFFECTIVE_PERMISSIONS: EffectivePermission[] = [
  { module: 'identity', feature: 'account', action: 'READ' },
  { module: 'identity', feature: 'account', action: 'CREATE' },
  { module: 'identity', feature: 'account', action: 'UPDATE' },
  { module: 'identity', feature: 'account', action: 'DELETE' },
  { module: 'identity', feature: 'permission-matrix', action: 'READ' },
  { module: 'identity', feature: 'permission-matrix', action: 'UPDATE' },
  { module: 'identity', feature: 'profile', action: 'READ' },
  { module: 'identity', feature: 'profile', action: 'CREATE' },
  { module: 'identity', feature: 'profile', action: 'UPDATE' },
  { module: 'identity', feature: 'profile', action: 'DELETE' },
  { module: 'identity', feature: 'audit', action: 'READ' },
  { module: 'identity', feature: 'design-system', action: 'READ' },
  { module: 'identity', feature: 'design-system', action: 'UPDATE' },
  { module: 'person', feature: 'person', action: 'READ' },
  { module: 'person', feature: 'person', action: 'CREATE' },
  { module: 'person', feature: 'person', action: 'UPDATE' },
  { module: 'person', feature: 'person', action: 'DELETE' },
];

export const FAKE_PROFILE_CATALOG: ProfileCatalogEntry[] = [
  {
    code: 'ADMINISTRATEUR',
    nameFr: 'Administrateur',
    nameAr: 'مسؤول',
    nameEn: 'Administrator',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'primary',
    mfaRequired: true,
    builtIn: true,
    immutable: true,
    accountCount: 1,
  },
  {
    code: 'PERSONNEL_ADMINISTRATIF',
    nameFr: 'Personnel administratif',
    nameAr: 'الطاقم الإداري',
    nameEn: 'Administrative staff',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'warning',
    mfaRequired: true,
    builtIn: true,
    immutable: false,
    accountCount: 0,
  },
  {
    code: 'INTERVENANT',
    nameFr: 'Intervenant',
    nameAr: 'متدخل',
    nameEn: 'Instructor',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'info',
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 0,
  },
  {
    code: 'ELEVE_ADHERENT',
    nameFr: 'Élève / Adhérent',
    nameAr: 'تلميذ / منخرط',
    nameEn: 'Student / Member',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'success',
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 1,
  },
  {
    code: 'PARENT_RESPONSABLE_LEGAL',
    nameFr: 'Parent / Responsable légal',
    nameAr: 'ولي الأمر / المسؤول القانوني',
    nameEn: 'Parent / Legal guardian',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'danger',
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 0,
  },
];

function profileDetailsFor(codes: readonly string[]): ProfileDetails[] {
  const byCode = new Map(FAKE_PROFILE_CATALOG.map((entry) => [entry.code, entry]));
  return codes
    .map((code) => byCode.get(code))
    .filter((entry): entry is ProfileCatalogEntry => entry !== undefined)
    .map((entry) => ({
      code: entry.code,
      nameFr: entry.nameFr,
      nameAr: entry.nameAr,
      nameEn: entry.nameEn,
      descriptionFr: entry.descriptionFr,
      descriptionAr: entry.descriptionAr,
      descriptionEn: entry.descriptionEn,
      color: entry.color,
    }));
}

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
  effectivePermissions: EffectivePermission[];
  profileDetails: ProfileDetails[];
}

const DEFAULT_PROFILES = ['ADMINISTRATEUR', 'ELEVE_ADHERENT'];

export const DEFAULT_PROFILE: FakeProfile = {
  personId: '11111111-1111-1111-1111-111111111111',
  lastName: 'Martin',
  firstName: 'Camille',
  birthDate: '1990-05-12',
  email: 'camille.martin@example.test',
  phone: '+33 6 12 34 56 78',
  pendingEmail: null,
  pendingEmailExpiresAt: null,
  profiles: DEFAULT_PROFILES,
  effectivePermissions: DEFAULT_EFFECTIVE_PERMISSIONS,
  profileDetails: profileDetailsFor(DEFAULT_PROFILES),
};

export const ADMIN_PERSON = {
  id: '00000000-0000-0000-0000-000000000010',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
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
  await page.route('**/api/v1/profiles', async (route: Route) => {
    if (route.request().method() === 'GET') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(FAKE_PROFILE_CATALOG),
      });
      return;
    }
    await route.fallback();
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
      const validationCode = emailValidationCode(rawEmail);
      if (validationCode !== null) {
        await respondEmailValidationError(route, validationCode);
        return;
      }
      const normalized = (rawEmail as string).trim().toLowerCase();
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

export interface FakePersonAccount {
  id: string;
  personId: string;
  status: 'ACTIVE' | 'DISABLED';
  invitationStatus: 'PENDING' | 'ACCEPTED';
  profiles: string[];
  createdAt: string;
}

export const DEFAULT_PERSON_ACCOUNT: FakePersonAccount = {
  id: '33333333-3333-3333-3333-333333333333',
  personId: '00000000-0000-0000-0000-000000000010',
  status: 'ACTIVE',
  invitationStatus: 'ACCEPTED',
  profiles: ['ELEVE_ADHERENT'],
  createdAt: '2026-01-15T09:30:00Z',
};

interface FakePerson {
  id: string;
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone: string | null;
  pendingEmail: string | null;
  pendingEmailExpiresAt: string | null;
}

type FakePersonInput = Omit<FakePerson, 'pendingEmail' | 'pendingEmailExpiresAt'> & {
  pendingEmail?: string | null;
  pendingEmailExpiresAt?: string | null;
};

const FAKE_EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function stringOr(value: unknown, fallback: string): string {
  return typeof value === 'string' ? value : fallback;
}

function personWithUpdate(
  current: FakePerson,
  payload: Record<string, unknown> | null,
): FakePerson {
  return {
    ...current,
    lastName: stringOr(payload?.lastName, current.lastName),
    firstName: stringOr(payload?.firstName, current.firstName),
    birthDate: stringOr(payload?.birthDate, current.birthDate),
    phone: typeof payload?.phone === 'string' ? payload.phone : null,
  };
}

function emailValidationCode(rawEmail: unknown): 'REQUIRED' | 'INVALID_EMAIL' | null {
  if (typeof rawEmail !== 'string' || rawEmail.trim().length === 0) {
    return 'REQUIRED';
  }
  return FAKE_EMAIL_PATTERN.test(rawEmail.trim().toLowerCase()) ? null : 'INVALID_EMAIL';
}

async function respondEmailValidationError(route: Route, code: string): Promise<void> {
  await route.fulfill({
    status: 400,
    contentType: 'application/json',
    body: JSON.stringify({
      code: 'VALIDATION_ERROR',
      message: 'La requête contient des champs invalides.',
      details: [{ field: 'email', code }],
    }),
  });
}

/**
 * Intercepte les endpoints d'administration d'une Personne (fiche, Compte utilisateur et
 * changement d'e-mail) pour les parcours Playwright rapides.
 */
export async function mockPersonApi(
  page: Page,
  person: FakePersonInput,
  account: FakePersonAccount | null = null,
): Promise<void> {
  let currentPerson: FakePerson = {
    pendingEmail: null,
    pendingEmailExpiresAt: null,
    ...person,
  };

  await page.route('**/api/v1/persons/*', async (route: Route) => {
    const method = route.request().method();
    if (method === 'GET') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(currentPerson),
      });
      return;
    }
    if (method === 'PUT') {
      const payload = route.request().postDataJSON() as Record<string, unknown> | null;
      currentPerson = personWithUpdate(currentPerson, payload);
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(currentPerson),
      });
      return;
    }
    await route.fallback();
  });

  await page.route('**/api/v1/persons/*/account', async (route: Route) => {
    if (account === null) {
      await route.fulfill({
        status: 404,
        contentType: 'application/json',
        body: JSON.stringify({
          code: 'ACCOUNT_NOT_FOUND',
          message: 'Compte utilisateur introuvable.',
          details: [],
        }),
      });
      return;
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(account),
    });
  });

  await page.route('**/api/v1/persons/*/email', async (route: Route) => {
    const method = route.request().method();
    if (method === 'DELETE') {
      currentPerson = { ...currentPerson, pendingEmail: null, pendingEmailExpiresAt: null };
      await route.fulfill({ status: 204 });
      return;
    }
    if (method !== 'PUT') {
      await route.fallback();
      return;
    }
    const payload = route.request().postDataJSON() as Record<string, unknown> | null;
    const rawEmail = payload?.email;
    const validationCode = emailValidationCode(rawEmail);
    if (validationCode !== null) {
      await respondEmailValidationError(route, validationCode);
      return;
    }
    const normalized = (rawEmail as string).trim().toLowerCase();
    if (normalized === currentPerson.email) {
      await route.fulfill({ status: 204 });
      return;
    }
    if (account === null) {
      currentPerson = { ...currentPerson, email: normalized };
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(currentPerson),
      });
      return;
    }
    const expiresAt = new Date(Date.now() + 24 * 3600 * 1000).toISOString();
    currentPerson = {
      ...currentPerson,
      pendingEmail: normalized,
      pendingEmailExpiresAt: expiresAt,
    };
    await route.fulfill({
      status: 202,
      contentType: 'application/json',
      body: JSON.stringify({ pendingEmail: normalized, pendingEmailExpiresAt: expiresAt }),
    });
  });
}

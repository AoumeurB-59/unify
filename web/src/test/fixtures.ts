import { vi } from 'vitest';
import type { ProfileApi, UserProfile } from '../api/profile';
import type { AuthClient, AuthenticatedUser } from '../auth/authClient';

export const TEST_PROFILE: UserProfile = {
  personId: '00000000-0000-0000-0000-000000000001',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
};

export function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return { ...TEST_PROFILE, ...overrides };
}

export const TEST_USER: AuthenticatedUser = {
  email: 'marie.dupont@example.test',
  name: 'Marie Dupont',
  accessToken: 'access-token',
  expiresAt: null,
};

export function makeUser(overrides: Partial<AuthenticatedUser> = {}): AuthenticatedUser {
  return { ...TEST_USER, ...overrides };
}

export function makeAuthenticatedSession(user: AuthenticatedUser | null = TEST_USER) {
  return () => Promise.resolve({ user, expired: false });
}

export function makeAuth(overrides: Partial<AuthClient> = {}): AuthClient {
  return {
    isCallbackUrl: vi.fn(() => false),
    restoreSession: vi.fn(() => Promise.resolve({ user: null, expired: false })),
    getCurrentUser: vi.fn(() => Promise.resolve(null)),
    login: vi.fn(() => Promise.resolve()),
    completeLogin: vi.fn(() => Promise.resolve(TEST_USER)),
    logout: vi.fn(() => Promise.resolve()),
    ...overrides,
  };
}

export function makeProfileApi(profile: UserProfile = TEST_PROFILE): ProfileApi {
  return { getMyProfile: vi.fn(() => Promise.resolve(profile)) };
}

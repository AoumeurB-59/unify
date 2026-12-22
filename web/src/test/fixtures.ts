import { vi } from 'vitest';
import type {
  Permission,
  PermissionMatrix,
  PermissionMatrixApi,
  PermissionMatrixChange,
  PermissionMatrixChangePage,
  ProfilePermissions,
} from '../api/permissions';
import type { Person, PersonApi, PersonPage } from '../api/persons';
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

export const TEST_PERSON: Person = {
  id: '00000000-0000-0000-0000-000000000010',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
};

export function makePerson(overrides: Partial<Person> = {}): Person {
  return { ...TEST_PERSON, ...overrides };
}

export function makePersonPage(overrides: Partial<PersonPage> = {}): PersonPage {
  return {
    items: [TEST_PERSON],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
    ...overrides,
  };
}

export function makePersonApi(overrides: Partial<PersonApi> = {}): PersonApi {
  return {
    listPersons: vi.fn<PersonApi['listPersons']>().mockResolvedValue(makePersonPage()),
    getPerson: vi.fn<PersonApi['getPerson']>().mockResolvedValue(TEST_PERSON),
    createPerson: vi.fn<PersonApi['createPerson']>().mockResolvedValue(TEST_PERSON),
    ...overrides,
  };
}

export const ACCOUNT_READ_PERMISSION: Permission = {
  module: 'identity',
  feature: 'account',
  action: 'READ',
  removable: false,
};

export const ACCOUNT_CREATE_PERMISSION: Permission = {
  module: 'identity',
  feature: 'account',
  action: 'CREATE',
  removable: false,
};

export const MATRIX_READ_PERMISSION: Permission = {
  module: 'identity',
  feature: 'permission-matrix',
  action: 'READ',
  removable: false,
};

export const MATRIX_UPDATE_PERMISSION: Permission = {
  module: 'identity',
  feature: 'permission-matrix',
  action: 'UPDATE',
  removable: false,
};

export const PERSON_READ_PERMISSION: Permission = {
  module: 'person',
  feature: 'person',
  action: 'READ',
  removable: true,
};

export const PERSON_CREATE_PERMISSION: Permission = {
  module: 'person',
  feature: 'person',
  action: 'CREATE',
  removable: true,
};

export const TEST_PERMISSION_CATALOG: Permission[] = [
  ACCOUNT_READ_PERMISSION,
  ACCOUNT_CREATE_PERMISSION,
  MATRIX_READ_PERMISSION,
  MATRIX_UPDATE_PERMISSION,
  PERSON_READ_PERMISSION,
  PERSON_CREATE_PERMISSION,
];

export const TEST_ADMIN_PERMISSIONS: Permission[] = [
  ACCOUNT_READ_PERMISSION,
  ACCOUNT_CREATE_PERMISSION,
  MATRIX_READ_PERMISSION,
  MATRIX_UPDATE_PERMISSION,
  PERSON_READ_PERMISSION,
];

export function makePermission(overrides: Partial<Permission> = {}): Permission {
  return { ...PERSON_READ_PERMISSION, ...overrides };
}

export function makeProfilePermissions(
  overrides: Partial<ProfilePermissions> = {},
): ProfilePermissions {
  return {
    profile: 'INTERVENANT',
    permissions: [],
    effectivePermissions: [],
    ...overrides,
  };
}

export function makePermissionMatrix(overrides: Partial<PermissionMatrix> = {}): PermissionMatrix {
  const admin = makeProfilePermissions({
    profile: 'ADMINISTRATEUR',
    permissions: [...TEST_ADMIN_PERMISSIONS],
    effectivePermissions: [...TEST_ADMIN_PERMISSIONS],
  });
  return {
    profiles: [
      admin,
      makeProfilePermissions({ profile: 'PERSONNEL_ADMINISTRATIF' }),
      makeProfilePermissions({ profile: 'INTERVENANT' }),
      makeProfilePermissions({ profile: 'ELEVE_ADHERENT' }),
      makeProfilePermissions({ profile: 'PARENT_RESPONSABLE_LEGAL' }),
    ],
    catalog: TEST_PERMISSION_CATALOG.map((permission) => ({ ...permission })),
    ...overrides,
  };
}

export function makePermissionMatrixChange(
  overrides: Partial<PermissionMatrixChange> = {},
): PermissionMatrixChange {
  return {
    id: '00000000-0000-0000-0000-000000000101',
    sequence: 1,
    occurredAt: '2026-01-15T09:30:00Z',
    actor: 'subject-admin',
    personPseudonym: 'pseudonyme-admin',
    profile: 'INTERVENANT',
    permission: { ...PERSON_READ_PERMISSION },
    grantedBefore: false,
    grantedAfter: true,
    ...overrides,
  };
}

export function makePermissionChangePage(
  overrides: Partial<PermissionMatrixChangePage> = {},
): PermissionMatrixChangePage {
  return {
    items: [makePermissionMatrixChange()],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
    ...overrides,
  };
}

export function makePermissionMatrixApi(
  overrides: Partial<PermissionMatrixApi> = {},
): PermissionMatrixApi {
  return {
    getMatrix: vi.fn<PermissionMatrixApi['getMatrix']>().mockResolvedValue(makePermissionMatrix()),
    getEffectivePermissions: vi
      .fn<PermissionMatrixApi['getEffectivePermissions']>()
      .mockResolvedValue({ profile: 'ADMINISTRATEUR', effectivePermissions: [] }),
    grantPermission: vi
      .fn<PermissionMatrixApi['grantPermission']>()
      .mockResolvedValue(makeProfilePermissions()),
    revokePermission: vi
      .fn<PermissionMatrixApi['revokePermission']>()
      .mockResolvedValue(makeProfilePermissions()),
    listHistory: vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockResolvedValue(makePermissionChangePage()),
    ...overrides,
  };
}

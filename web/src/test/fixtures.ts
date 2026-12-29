import { vi } from 'vitest';
import type { UserAccount, UserAccountApi } from '../api/accounts';
import type { AuditApi, AuditEntry, AuditEntryPage } from '../api/audit';
import type {
  DesignSystemApi,
  DesignSystemCatalogResponse,
  DesignSystemFont,
  DesignSystemTheme,
} from '../api/designSystem';
import type { LoginHistoryApi, LoginHistoryEntry, LoginHistoryPage } from '../api/loginHistory';
import type {
  Permission,
  PermissionMatrix,
  PermissionMatrixApi,
  PermissionMatrixChange,
  PermissionMatrixChangePage,
  ProfilePermissions,
} from '../api/permissions';
import type { Person, PersonApi, PersonPage } from '../api/persons';
import type {
  EffectivePermission,
  ProfileApi,
  ProfileCatalogEntry,
  ProfileDetails,
  UserProfile,
} from '../api/profile';

import type { AuthClient, AuthenticatedUser } from '../auth/authClient';

export function makeProfileDetails(overrides: Partial<ProfileDetails> = {}): ProfileDetails {
  return {
    code: 'ADMINISTRATEUR',
    nameFr: 'Administrateur',
    nameAr: 'مسؤول',
    nameEn: 'Administrator',
    descriptionFr: null,
    descriptionAr: null,
    descriptionEn: null,
    color: 'primary',
    ...overrides,
  };
}

export const TEST_PROFILE_CATALOG: ProfileCatalogEntry[] = [
  {
    ...makeProfileDetails(),
    mfaRequired: true,
    builtIn: true,
    immutable: true,
    accountCount: 2,
  },
  {
    ...makeProfileDetails({
      code: 'PERSONNEL_ADMINISTRATIF',
      nameFr: 'Personnel administratif',
      nameAr: 'الطاقم الإداري',
      nameEn: 'Administrative staff',
      color: 'warning',
    }),
    mfaRequired: true,
    builtIn: true,
    immutable: false,
    accountCount: 1,
  },
  {
    ...makeProfileDetails({
      code: 'INTERVENANT',
      nameFr: 'Intervenant',
      nameAr: 'متدخل',
      nameEn: 'Instructor',
      color: 'info',
    }),
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 1,
  },
  {
    ...makeProfileDetails({
      code: 'ELEVE_ADHERENT',
      nameFr: 'Élève / Adhérent',
      nameAr: 'تلميذ / منخرط',
      nameEn: 'Student / Member',
      color: 'success',
    }),
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 3,
  },
  {
    ...makeProfileDetails({
      code: 'PARENT_RESPONSABLE_LEGAL',
      nameFr: 'Parent / Responsable légal',
      nameAr: 'ولي الأمر / المسؤول القانوني',
      nameEn: 'Parent / Legal guardian',
      color: 'danger',
    }),
    mfaRequired: false,
    builtIn: true,
    immutable: false,
    accountCount: 1,
  },
];

export function profileDetailsFor(codes: readonly string[]): ProfileDetails[] {
  const byCode = new Map(TEST_PROFILE_CATALOG.map((entry) => [entry.code, entry]));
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

export const TEST_EFFECTIVE_PERMISSIONS: EffectivePermission[] = [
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

export const TEST_PROFILE: UserProfile = {
  personId: '00000000-0000-0000-0000-000000000001',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
  pendingEmail: null,
  pendingEmailExpiresAt: null,
  profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
  effectivePermissions: TEST_EFFECTIVE_PERMISSIONS,
  profileDetails: profileDetailsFor(['ADMINISTRATEUR', 'ELEVE_ADHERENT']),
};

export function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  const profiles = overrides.profiles ?? TEST_PROFILE.profiles;
  const effectivePermissions =
    overrides.effectivePermissions ??
    (overrides.profiles === undefined ? TEST_EFFECTIVE_PERMISSIONS : []);
  return {
    ...TEST_PROFILE,
    ...overrides,
    profiles,
    effectivePermissions,
    profileDetails: overrides.profileDetails ?? profileDetailsFor(profiles),
  };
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

export function makeProfileCatalogEntry(
  overrides: Partial<ProfileCatalogEntry> = {},
): ProfileCatalogEntry {
  return {
    ...makeProfileDetails(),
    mfaRequired: true,
    builtIn: false,
    immutable: false,
    accountCount: 0,
    ...overrides,
  };
}

export function makeProfileApi(profile: UserProfile = TEST_PROFILE): ProfileApi {
  return {
    getMyProfile: vi.fn(() => Promise.resolve(profile)),
    updateMyPerson: vi.fn(() => Promise.resolve(profile)),
    requestEmailChange: vi.fn(() =>
      Promise.resolve(
        profile.pendingEmail === null
          ? null
          : {
              pendingEmail: profile.pendingEmail,
              pendingEmailExpiresAt: profile.pendingEmailExpiresAt ?? '2026-12-27T10:00:00Z',
            },
      ),
    ),
    cancelEmailChange: vi.fn(() => Promise.resolve()),
    confirmEmailChange: vi.fn(() => Promise.resolve()),
    listProfiles: vi.fn<ProfileApi['listProfiles']>().mockResolvedValue(TEST_PROFILE_CATALOG),
    createProfile: vi.fn<ProfileApi['createProfile']>().mockImplementation((_accessToken, input) =>
      Promise.resolve(
        makeProfileCatalogEntry({
          code: 'PROFIL_CREE',
          ...input,
        }),
      ),
    ),
    updateProfile: vi
      .fn<ProfileApi['updateProfile']>()
      .mockImplementation((_accessToken, code, input) =>
        Promise.resolve(
          makeProfileCatalogEntry({
            code,
            ...input,
          }),
        ),
      ),
    deleteProfile: vi.fn<ProfileApi['deleteProfile']>().mockResolvedValue(undefined),
  };
}

export const TEST_PERSON: Person = {
  id: '00000000-0000-0000-0000-000000000010',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
  pendingEmail: null,
  pendingEmailExpiresAt: null,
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
    updatePerson: vi.fn<PersonApi['updatePerson']>().mockResolvedValue(TEST_PERSON),
    anonymizePerson: vi.fn<PersonApi['anonymizePerson']>().mockResolvedValue(TEST_PERSON),
    requestPersonEmailChange: vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({ type: 'updated', person: TEST_PERSON }),
    cancelPersonEmailChange: vi
      .fn<PersonApi['cancelPersonEmailChange']>()
      .mockResolvedValue(undefined),
    ...overrides,
  };
}

export const TEST_USER_ACCOUNT: UserAccount = {
  id: '00000000-0000-0000-0000-000000000020',
  personId: TEST_PERSON.id,
  status: 'ACTIVE',
  invitationStatus: 'PENDING',
  profiles: ['INTERVENANT', 'ELEVE_ADHERENT'],
  createdAt: '2026-01-15T09:30:00Z',
};

export function makeUserAccount(overrides: Partial<UserAccount> = {}): UserAccount {
  return { ...TEST_USER_ACCOUNT, ...overrides };
}

export function makeUserAccountApi(overrides: Partial<UserAccountApi> = {}): UserAccountApi {
  return {
    getAccount: vi.fn<UserAccountApi['getAccount']>().mockResolvedValue(TEST_USER_ACCOUNT),
    inviteAccount: vi.fn<UserAccountApi['inviteAccount']>().mockResolvedValue(TEST_USER_ACCOUNT),
    resendInvitation: vi
      .fn<UserAccountApi['resendInvitation']>()
      .mockResolvedValue(TEST_USER_ACCOUNT),
    assignProfile: vi.fn<UserAccountApi['assignProfile']>().mockResolvedValue(TEST_USER_ACCOUNT),
    removeProfile: vi.fn<UserAccountApi['removeProfile']>().mockResolvedValue(TEST_USER_ACCOUNT),
    deactivateAccount: vi
      .fn<UserAccountApi['deactivateAccount']>()
      .mockResolvedValue(makeUserAccount({ status: 'DISABLED' })),
    reactivateAccount: vi
      .fn<UserAccountApi['reactivateAccount']>()
      .mockResolvedValue(TEST_USER_ACCOUNT),
    revokeSessions: vi.fn<UserAccountApi['revokeSessions']>().mockResolvedValue(undefined),
    deleteAccount: vi.fn<UserAccountApi['deleteAccount']>().mockResolvedValue(undefined),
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
    actorFirstName: 'Amina',
    actorLastName: 'Demo',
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

export const TEST_AUDIT_ENTRY: AuditEntry = {
  id: '00000000-0000-0000-0000-000000000201',
  sequence: 1,
  occurredAt: '2026-12-21T10:15:30.000Z',
  actor: 'system',
  actorFirstName: null,
  actorLastName: null,
  eventType: 'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
  personPseudonym: '15b683fb496a5d2b5f34824686c1e656446d716a2029b66a707e9ffefad52a37',
  personFirstName: null,
  personLastName: null,
  correlationId: '4bf92f3577b34da6a3ce929d0e0e4736',
  details: {},
  previousHash: null,
  hash: '422fdaed1e3056a773f04eb9d6dd396077af40c8dfb8bd06630a7023d2bf5502',
};

export function makeAuditEntry(overrides: Partial<AuditEntry> = {}): AuditEntry {
  return { ...TEST_AUDIT_ENTRY, ...overrides };
}

export function makeAuditEntryPage(overrides: Partial<AuditEntryPage> = {}): AuditEntryPage {
  return {
    items: [TEST_AUDIT_ENTRY],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
    ...overrides,
  };
}

export function makeAuditApi(overrides: Partial<AuditApi> = {}): AuditApi {
  return {
    listAuditEntries: vi.fn<AuditApi['listAuditEntries']>().mockResolvedValue(makeAuditEntryPage()),
    ...overrides,
  };
}

export const TEST_LOGIN_HISTORY_ENTRY: LoginHistoryEntry = {
  id: '00000000-0000-0000-0000-000000000210',
  occurredAt: '2026-12-21T10:15:30.000Z',
  eventType: 'LOGIN_SUCCEEDED',
  details: { clientId: 'unify-web', ipAddress: '192.0.2.30' },
};

export function makeLoginHistoryEntry(
  overrides: Partial<LoginHistoryEntry> = {},
): LoginHistoryEntry {
  return { ...TEST_LOGIN_HISTORY_ENTRY, ...overrides };
}

export function makeLoginHistoryPage(overrides: Partial<LoginHistoryPage> = {}): LoginHistoryPage {
  return {
    items: [TEST_LOGIN_HISTORY_ENTRY],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
    ...overrides,
  };
}

export function makeLoginHistoryApi(overrides: Partial<LoginHistoryApi> = {}): LoginHistoryApi {
  return {
    listMyLoginHistory: vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockResolvedValue(makeLoginHistoryPage()),
    ...overrides,
  };
}

export function makeDesignSystemTheme(
  overrides: Partial<DesignSystemTheme> = {},
): DesignSystemTheme {
  return {
    key: 'papier-encre',
    label: 'Papier & Encre',
    builtIn: true,
    isDefault: true,
    config: { schemaVersion: 1 },
    ...overrides,
  };
}

export const TEST_DESIGN_SYSTEM_THEMES: DesignSystemTheme[] = [
  makeDesignSystemTheme({
    key: 'amethyste',
    label: 'Améthyste',
    builtIn: true,
    isDefault: false,
    config: { schemaVersion: 1, shape: { radius: 0.75 } },
  }),
  makeDesignSystemTheme({
    key: 'ocean',
    label: 'Océan',
    builtIn: true,
    isDefault: false,
    config: {
      schemaVersion: 1,
      shape: { radius: 0.5 },
      light: { brand: { primary: '#0B6E99' } },
      dark: { brand: { primary: '#5CC8F0' } },
    },
  }),
  makeDesignSystemTheme(),
];

export function makeDesignSystemFont(overrides: Partial<DesignSystemFont> = {}): DesignSystemFont {
  return {
    key: 'manrope',
    label: 'Manrope',
    category: 'latin',
    builtIn: false,
    version: '3f2a9c1b7de4',
    ...overrides,
  };
}

export const TEST_DESIGN_SYSTEM_FONTS: DesignSystemFont[] = [
  makeDesignSystemFont({
    key: 'cairo',
    label: 'Cairo',
    category: 'arabic',
    builtIn: true,
    version: '1',
  }),
  makeDesignSystemFont({
    key: 'geist',
    label: 'Geist',
    category: 'latin',
    builtIn: true,
    version: '1',
  }),
  makeDesignSystemFont({
    key: 'geist-mono',
    label: 'Geist Mono',
    category: 'mono',
    builtIn: true,
    version: '1',
  }),
  makeDesignSystemFont({
    key: 'ibm-plex-sans-arabic',
    label: 'IBM Plex Sans Arabic',
    category: 'arabic',
    builtIn: true,
    version: '1',
  }),
  makeDesignSystemFont({
    key: 'inter',
    label: 'Inter',
    category: 'latin',
    builtIn: true,
    version: '1',
  }),
  makeDesignSystemFont({
    key: 'noto-sans-arabic',
    label: 'Noto Sans Arabic',
    category: 'arabic',
    builtIn: true,
    version: '1',
  }),
];

export function makeDesignSystemCatalogResponse(
  overrides: Partial<DesignSystemCatalogResponse> = {},
): DesignSystemCatalogResponse {
  return {
    defaultThemeKey: 'papier-encre',
    themes: TEST_DESIGN_SYSTEM_THEMES,
    ...overrides,
  };
}

export function makeDesignSystemApi(overrides: Partial<DesignSystemApi> = {}): DesignSystemApi {
  return {
    getCatalog: vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockResolvedValue(makeDesignSystemCatalogResponse()),
    listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(TEST_DESIGN_SYSTEM_THEMES),
    importTheme: vi.fn<DesignSystemApi['importTheme']>().mockImplementation((_accessToken, input) =>
      Promise.resolve(
        makeDesignSystemTheme({
          key: '00000000-0000-7000-8000-000000000099',
          label: input.label,
          builtIn: false,
          isDefault: false,
          config: input.config,
        }),
      ),
    ),
    deleteTheme: vi.fn<DesignSystemApi['deleteTheme']>().mockResolvedValue(undefined),
    setDefaultTheme: vi.fn<DesignSystemApi['setDefaultTheme']>().mockResolvedValue(undefined),
    listFonts: vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue(TEST_DESIGN_SYSTEM_FONTS),
    importFont: vi.fn<DesignSystemApi['importFont']>().mockImplementation((_accessToken, input) =>
      Promise.resolve(
        makeDesignSystemFont({
          key: input.key,
          label: input.label,
          category: input.category,
          builtIn: false,
        }),
      ),
    ),
    deleteFont: vi.fn<DesignSystemApi['deleteFont']>().mockResolvedValue(undefined),
    ...overrides,
  };
}

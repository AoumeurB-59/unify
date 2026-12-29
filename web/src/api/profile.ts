import type { Language } from '../i18n/translations';
import { apiConfig, type FetchLike } from './config';
import { parseFieldErrorDetails, type FieldErrorDetail } from './errors';
import { PERMISSION_ACTIONS, type PermissionAction } from './permissions';

export { DEFAULT_API_BASE_URL, apiConfig, buildApiConfig } from './config';
export type { ApiConfig, FetchLike } from './config';
export type { FieldErrorDetail } from './errors';

export type ProfileFieldErrorDetail = FieldErrorDetail;

/** Code technique d'un Profil (les codes sont désormais dynamiques et portés par l'API). */
export type ProfileCode = string;

/** Code du Profil self-service attribué automatiquement et jamais retirable. */
export const SELF_SERVICE_PROFILE_CODE: ProfileCode = 'ELEVE_ADHERENT';

export const PROFILE_COLORS = [
  'neutral',
  'primary',
  'info',
  'success',
  'warning',
  'danger',
] as const;

export type ProfileColor = (typeof PROFILE_COLORS)[number];

export interface ProfileDetails {
  code: ProfileCode;
  nameFr: string;
  nameAr: string;
  nameEn: string;
  descriptionFr: string | null;
  descriptionAr: string | null;
  descriptionEn: string | null;
  color: ProfileColor;
}

export interface ProfileCatalogEntry extends ProfileDetails {
  mfaRequired: boolean;
  builtIn: boolean;
  immutable: boolean;
  accountCount: number;
}

export interface EffectivePermission {
  module: string;
  feature: string;
  action: PermissionAction;
}

export interface UserProfile {
  personId: string;
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone: string | null;
  pendingEmail: string | null;
  pendingEmailExpiresAt: string | null;
  profiles: ProfileCode[];
  effectivePermissions: EffectivePermission[];
  profileDetails: ProfileDetails[];
}

export interface UpdateMyPersonInput {
  lastName: string;
  firstName: string;
  birthDate: string;
  phone: string | null;
}

export interface UpdateMyEmailInput {
  email: string;
  language: Language;
}

export interface PendingEmailChange {
  pendingEmail: string;
  pendingEmailExpiresAt: string;
}

export interface ProfileInput {
  nameFr: string;
  nameAr: string;
  nameEn: string;
  descriptionFr: string | null;
  descriptionAr: string | null;
  descriptionEn: string | null;
  color: ProfileColor;
  mfaRequired: boolean;
}

export interface ProfileApi {
  getMyProfile: (accessToken: string) => Promise<UserProfile>;
  updateMyPerson: (accessToken: string, input: UpdateMyPersonInput) => Promise<UserProfile>;
  requestEmailChange: (
    accessToken: string,
    input: UpdateMyEmailInput,
  ) => Promise<PendingEmailChange | null>;
  cancelEmailChange: (accessToken: string) => Promise<void>;
  confirmEmailChange: (token: string) => Promise<void>;
  listProfiles: (accessToken: string) => Promise<ProfileCatalogEntry[]>;
  createProfile: (accessToken: string, input: ProfileInput) => Promise<ProfileCatalogEntry>;
  updateProfile: (
    accessToken: string,
    code: ProfileCode,
    input: ProfileInput,
  ) => Promise<ProfileCatalogEntry>;
  deleteProfile: (accessToken: string, code: ProfileCode) => Promise<void>;
}

export class ProfileApiError extends Error {
  constructor(
    readonly status: number | null,
    message: string,
    readonly code: string | null = null,
    readonly details: ProfileFieldErrorDetail[] = [],
  ) {
    super(message);
    this.name = 'ProfileApiError';
  }
}

function invalidResponse(): ProfileApiError {
  return new ProfileApiError(null, 'Réponse du profil invalide');
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function isProfileColor(value: unknown): value is ProfileColor {
  return typeof value === 'string' && (PROFILE_COLORS as readonly string[]).includes(value);
}

function isPermissionAction(value: unknown): value is PermissionAction {
  return typeof value === 'string' && (PERMISSION_ACTIONS as readonly string[]).includes(value);
}

function parseProfileCode(value: unknown): ProfileCode {
  if (typeof value !== 'string' || value.trim().length === 0) {
    throw invalidResponse();
  }
  return value;
}

function parseProfiles(value: unknown): ProfileCode[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parseProfileCode(item));
}

function requireString(record: Record<string, unknown>, field: string): string {
  const value = record[field];
  if (typeof value !== 'string') {
    throw invalidResponse();
  }
  return value;
}

function requireBoolean(record: Record<string, unknown>, field: string): boolean {
  const value = record[field];
  if (typeof value !== 'boolean') {
    throw invalidResponse();
  }
  return value;
}

function requireNonNegativeInteger(record: Record<string, unknown>, field: string): number {
  const value = record[field];
  if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
    throw invalidResponse();
  }
  return value;
}

function requireNullableString(record: Record<string, unknown>, field: string): string | null {
  const value = record[field];
  if (value === null) {
    return null;
  }
  if (typeof value !== 'string') {
    throw invalidResponse();
  }
  return value;
}

async function toApiError(response: Response): Promise<ProfileApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new ProfileApiError(
      response.status,
      typeof body.message === 'string' ? body.message : `HTTP ${String(response.status)}`,
      body.code,
      parseFieldErrorDetails(body.details),
    );
  }
  return new ProfileApiError(response.status, `HTTP ${String(response.status)}`);
}

export function parseProfileDetails(value: unknown): ProfileDetails {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const color = value.color;
  if (!isProfileColor(color)) {
    throw invalidResponse();
  }
  return {
    code: parseProfileCode(value.code),
    nameFr: requireString(value, 'nameFr'),
    nameAr: requireString(value, 'nameAr'),
    nameEn: requireString(value, 'nameEn'),
    descriptionFr: requireNullableString(value, 'descriptionFr'),
    descriptionAr: requireNullableString(value, 'descriptionAr'),
    descriptionEn: requireNullableString(value, 'descriptionEn'),
    color,
  };
}

export function parseProfileCatalogEntry(value: unknown): ProfileCatalogEntry {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    ...parseProfileDetails(value),
    mfaRequired: requireBoolean(value, 'mfaRequired'),
    builtIn: requireBoolean(value, 'builtIn'),
    immutable: requireBoolean(value, 'immutable'),
    accountCount: requireNonNegativeInteger(value, 'accountCount'),
  };
}

export function parseProfileCatalog(value: unknown): ProfileCatalogEntry[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parseProfileCatalogEntry(item));
}

export function parseProfileDetailsList(value: unknown): ProfileDetails[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parseProfileDetails(item));
}

function parseEffectivePermission(value: unknown): EffectivePermission {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const action = value.action;
  if (!isPermissionAction(action)) {
    throw invalidResponse();
  }
  return {
    module: requireString(value, 'module'),
    feature: requireString(value, 'feature'),
    action,
  };
}

export function parseEffectivePermissions(value: unknown): EffectivePermission[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parseEffectivePermission(item));
}

export function parseMyProfile(value: unknown): UserProfile {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    personId: requireString(value, 'personId'),
    lastName: requireString(value, 'lastName'),
    firstName: requireString(value, 'firstName'),
    birthDate: requireString(value, 'birthDate'),
    email: requireString(value, 'email'),
    phone: requireNullableString(value, 'phone'),
    pendingEmail: requireNullableString(value, 'pendingEmail'),
    pendingEmailExpiresAt: requireNullableString(value, 'pendingEmailExpiresAt'),
    profiles: parseProfiles(value.profiles),
    effectivePermissions: parseEffectivePermissions(value.effectivePermissions),
    profileDetails: parseProfileDetailsList(value.profileDetails),
  };
}

export function parsePendingEmailChange(value: unknown): PendingEmailChange {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    pendingEmail: requireString(value, 'pendingEmail'),
    pendingEmailExpiresAt: requireString(value, 'pendingEmailExpiresAt'),
  };
}

export class HttpProfileApi implements ProfileApi {
  constructor(
    private readonly baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {}

  async getMyProfile(accessToken: string): Promise<UserProfile> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/me`, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseMyProfile(body);
  }

  async updateMyPerson(accessToken: string, input: UpdateMyPersonInput): Promise<UserProfile> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/me/person`, {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
      body: JSON.stringify({
        lastName: input.lastName,
        firstName: input.firstName,
        birthDate: input.birthDate,
        phone: input.phone,
      }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseMyProfile(body);
  }

  async requestEmailChange(
    accessToken: string,
    input: UpdateMyEmailInput,
  ): Promise<PendingEmailChange | null> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/me/email`, {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
      body: JSON.stringify({ email: input.email, language: input.language }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    if (response.status === 204) {
      return null;
    }
    const body: unknown = await response.json();
    return parsePendingEmailChange(body);
  }

  async cancelEmailChange(accessToken: string): Promise<void> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/me/email`, {
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
  }

  async confirmEmailChange(token: string): Promise<void> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/email-changes/confirm`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ token }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
  }

  async listProfiles(accessToken: string): Promise<ProfileCatalogEntry[]> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/profiles`, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseProfileCatalog(body);
  }

  async createProfile(accessToken: string, input: ProfileInput): Promise<ProfileCatalogEntry> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/profiles`, {
      method: 'POST',
      headers: jsonHeaders(accessToken),
      body: JSON.stringify(input),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseProfileCatalogEntry(body);
  }

  async updateProfile(
    accessToken: string,
    code: ProfileCode,
    input: ProfileInput,
  ): Promise<ProfileCatalogEntry> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/profiles/${encodeURIComponent(code)}`,
      {
        method: 'PUT',
        headers: jsonHeaders(accessToken),
        body: JSON.stringify(input),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseProfileCatalogEntry(body);
  }

  async deleteProfile(accessToken: string, code: ProfileCode): Promise<void> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/profiles/${encodeURIComponent(code)}`,
      {
        method: 'DELETE',
        headers: {
          Accept: 'application/json',
          Authorization: `Bearer ${accessToken}`,
        },
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
  }
}

function jsonHeaders(accessToken: string): Record<string, string> {
  return {
    Accept: 'application/json',
    'Content-Type': 'application/json',
    Authorization: `Bearer ${accessToken}`,
  };
}

export const httpProfileApi: ProfileApi = new HttpProfileApi();

import type { Language, TranslationKey } from '../i18n/translations';
import { apiConfig, type FetchLike } from './config';
import { parseFieldErrorDetails, type FieldErrorDetail } from './errors';

export { DEFAULT_API_BASE_URL, apiConfig, buildApiConfig } from './config';
export type { ApiConfig, FetchLike } from './config';
export type { FieldErrorDetail } from './errors';

export type ProfileFieldErrorDetail = FieldErrorDetail;

export const PROFILE_CODES = [
  'ADMINISTRATEUR',
  'PERSONNEL_ADMINISTRATIF',
  'INTERVENANT',
  'ELEVE_ADHERENT',
  'PARENT_RESPONSABLE_LEGAL',
] as const;

export type ProfileCode = (typeof PROFILE_CODES)[number];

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

export interface ProfileApi {
  getMyProfile: (accessToken: string) => Promise<UserProfile>;
  updateMyPerson: (accessToken: string, input: UpdateMyPersonInput) => Promise<UserProfile>;
  requestEmailChange: (
    accessToken: string,
    input: UpdateMyEmailInput,
  ) => Promise<PendingEmailChange | null>;
  cancelEmailChange: (accessToken: string) => Promise<void>;
  confirmEmailChange: (token: string) => Promise<void>;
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

function isProfileCode(value: unknown): value is ProfileCode {
  return typeof value === 'string' && (PROFILE_CODES as readonly string[]).includes(value);
}

function parseProfiles(value: unknown): ProfileCode[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  const profiles: ProfileCode[] = [];
  for (const item of value as unknown[]) {
    if (!isProfileCode(item)) {
      throw invalidResponse();
    }
    profiles.push(item);
  }
  return profiles;
}

function requireString(record: Record<string, unknown>, field: string): string {
  const value = record[field];
  if (typeof value !== 'string') {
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
}

export const httpProfileApi: ProfileApi = new HttpProfileApi();

export const PROFILE_LABEL_KEYS: Record<ProfileCode, TranslationKey> = {
  ADMINISTRATEUR: 'profile.ADMINISTRATEUR',
  PERSONNEL_ADMINISTRATIF: 'profile.PERSONNEL_ADMINISTRATIF',
  INTERVENANT: 'profile.INTERVENANT',
  ELEVE_ADHERENT: 'profile.ELEVE_ADHERENT',
  PARENT_RESPONSABLE_LEGAL: 'profile.PARENT_RESPONSABLE_LEGAL',
};

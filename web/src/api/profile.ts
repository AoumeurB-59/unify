import type { TranslationKey } from '../i18n/translations';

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
  profiles: ProfileCode[];
}

export interface ProfileApi {
  getMyProfile: (accessToken: string) => Promise<UserProfile>;
}

export interface ApiConfig {
  baseUrl: string;
}

export const DEFAULT_API_BASE_URL = 'http://localhost:8080';

export function buildApiConfig(env: Pick<ImportMetaEnv, 'VITE_API_BASE_URL'>): ApiConfig {
  const raw = env.VITE_API_BASE_URL ?? DEFAULT_API_BASE_URL;
  return { baseUrl: raw.replace(/\/+$/, '') };
}

export const apiConfig: ApiConfig = buildApiConfig(import.meta.env);

export class ProfileApiError extends Error {
  constructor(
    readonly status: number | null,
    message: string,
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
    profiles: parseProfiles(value.profiles),
  };
}

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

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
      throw new ProfileApiError(response.status, `HTTP ${String(response.status)}`);
    }
    const body: unknown = await response.json();
    return parseMyProfile(body);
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

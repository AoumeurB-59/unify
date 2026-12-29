import { apiConfig, type FetchLike } from './config';
import type { ProfileCode } from './profile';

export type { FetchLike } from './config';

export const ACCOUNT_STATUSES = ['ACTIVE', 'DISABLED'] as const;
export type AccountStatus = (typeof ACCOUNT_STATUSES)[number];

export const INVITATION_STATUSES = ['PENDING', 'ACCEPTED'] as const;
export type InvitationStatus = (typeof INVITATION_STATUSES)[number];

export interface UserAccount {
  id: string;
  personId: string;
  status: AccountStatus;
  invitationStatus: InvitationStatus;
  profiles: ProfileCode[];
  createdAt: string;
}

export interface AccountFieldErrorDetail {
  field: string;
  code: string;
}

export interface UserAccountApi {
  getAccount: (accessToken: string, personId: string) => Promise<UserAccount>;
  inviteAccount: (
    accessToken: string,
    personId: string,
    profiles: ProfileCode[],
  ) => Promise<UserAccount>;
  resendInvitation: (accessToken: string, personId: string) => Promise<UserAccount>;
  assignProfile: (
    accessToken: string,
    personId: string,
    profile: ProfileCode,
  ) => Promise<UserAccount>;
  removeProfile: (
    accessToken: string,
    personId: string,
    profile: ProfileCode,
  ) => Promise<UserAccount>;
  deactivateAccount: (accessToken: string, personId: string) => Promise<UserAccount>;
  reactivateAccount: (accessToken: string, personId: string) => Promise<UserAccount>;
  revokeSessions: (accessToken: string, personId: string) => Promise<void>;
  deleteAccount: (accessToken: string, personId: string) => Promise<void>;
}

export class AccountApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    readonly details: AccountFieldErrorDetail[] = [],
    message = 'Erreur de l’API Comptes utilisateur',
  ) {
    super(message);
    this.name = 'AccountApiError';
  }
}

function invalidResponse(): AccountApiError {
  return new AccountApiError(null, null, [], 'Réponse de l’API Comptes utilisateur invalide');
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function requireString(record: Record<string, unknown>, field: string): string {
  const value = record[field];
  if (typeof value !== 'string') {
    throw invalidResponse();
  }
  return value;
}

function parseEnum<T extends string>(value: unknown, allowed: readonly T[]): T {
  if (typeof value !== 'string' || !(allowed as readonly string[]).includes(value)) {
    throw invalidResponse();
  }
  return value as T;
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

export function parseUserAccount(value: unknown): UserAccount {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    id: requireString(value, 'id'),
    personId: requireString(value, 'personId'),
    status: parseEnum(value.status, ACCOUNT_STATUSES),
    invitationStatus: parseEnum(value.invitationStatus, INVITATION_STATUSES),
    profiles: parseProfiles(value.profiles),
    createdAt: requireString(value, 'createdAt'),
  };
}

function parseErrorDetails(value: unknown): AccountFieldErrorDetail[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const details: AccountFieldErrorDetail[] = [];
  for (const item of value as unknown[]) {
    if (isRecord(item) && typeof item.field === 'string' && typeof item.code === 'string') {
      details.push({ field: item.field, code: item.code });
    }
  }
  return details;
}

async function toApiError(response: Response): Promise<AccountApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new AccountApiError(
      response.status,
      body.code,
      parseErrorDetails(body.details),
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new AccountApiError(response.status, null);
}

function buildHeaders(accessToken: string, hasJsonBody = false): Record<string, string> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    Authorization: `Bearer ${accessToken}`,
  };
  if (hasJsonBody) {
    headers['Content-Type'] = 'application/json';
  }
  return headers;
}

interface RequestOptions {
  method: 'GET' | 'POST' | 'DELETE';
  body?: string;
}

export class HttpUserAccountApi implements UserAccountApi {
  private readonly baseUrl: string;

  constructor(
    baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  async getAccount(accessToken: string, personId: string): Promise<UserAccount> {
    const body = await this.requestJson(accessToken, this.accountPath(personId), { method: 'GET' });
    return parseUserAccount(body);
  }

  async inviteAccount(
    accessToken: string,
    personId: string,
    profiles: ProfileCode[],
  ): Promise<UserAccount> {
    const body = await this.requestJson(accessToken, this.accountPath(personId), {
      method: 'POST',
      body: JSON.stringify({ profiles }),
    });
    return parseUserAccount(body);
  }

  async resendInvitation(accessToken: string, personId: string): Promise<UserAccount> {
    const body = await this.requestJson(
      accessToken,
      `${this.accountPath(personId)}/invitation/resend`,
      { method: 'POST' },
    );
    return parseUserAccount(body);
  }

  async assignProfile(
    accessToken: string,
    personId: string,
    profile: ProfileCode,
  ): Promise<UserAccount> {
    const body = await this.requestJson(accessToken, `${this.accountPath(personId)}/profiles`, {
      method: 'POST',
      body: JSON.stringify({ profile }),
    });
    return parseUserAccount(body);
  }

  async removeProfile(
    accessToken: string,
    personId: string,
    profile: ProfileCode,
  ): Promise<UserAccount> {
    const body = await this.requestJson(
      accessToken,
      `${this.accountPath(personId)}/profiles/${encodeURIComponent(profile)}`,
      { method: 'DELETE' },
    );
    return parseUserAccount(body);
  }

  async deactivateAccount(accessToken: string, personId: string): Promise<UserAccount> {
    const body = await this.requestJson(accessToken, `${this.accountPath(personId)}/deactivate`, {
      method: 'POST',
    });
    return parseUserAccount(body);
  }

  async reactivateAccount(accessToken: string, personId: string): Promise<UserAccount> {
    const body = await this.requestJson(accessToken, `${this.accountPath(personId)}/reactivate`, {
      method: 'POST',
    });
    return parseUserAccount(body);
  }

  async revokeSessions(accessToken: string, personId: string): Promise<void> {
    await this.send(accessToken, `${this.accountPath(personId)}/sessions/revoke`, {
      method: 'POST',
    });
  }

  async deleteAccount(accessToken: string, personId: string): Promise<void> {
    await this.send(accessToken, this.accountPath(personId), { method: 'DELETE' });
  }

  private accountPath(personId: string): string {
    return `${this.baseUrl}/api/v1/persons/${encodeURIComponent(personId)}/account`;
  }

  private async send(
    accessToken: string,
    path: string,
    options: RequestOptions,
  ): Promise<Response> {
    const hasBody = options.body !== undefined;
    const response = await this.fetchImpl(path, {
      method: options.method,
      headers: buildHeaders(accessToken, hasBody),
      ...(options.body === undefined ? {} : { body: options.body }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    return response;
  }

  private async requestJson(
    accessToken: string,
    path: string,
    options: RequestOptions,
  ): Promise<unknown> {
    const response = await this.send(accessToken, path, options);
    return (await response.json()) as unknown;
  }
}

export const httpUserAccountApi: UserAccountApi = new HttpUserAccountApi();

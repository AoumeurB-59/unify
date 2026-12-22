import { isAuditEventType, type AuditEventType } from './audit';
import { apiConfig, type FetchLike } from './config';

export type { FetchLike } from './config';

export interface LoginHistoryEntry {
  id: string;
  occurredAt: string;
  eventType: AuditEventType;
  details: Record<string, string>;
}

export interface LoginHistoryPage {
  items: LoginHistoryEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface LoginHistorySearchParams {
  page: number;
  size: number;
}

export interface LoginHistoryApi {
  listMyLoginHistory: (
    accessToken: string,
    params?: LoginHistorySearchParams,
  ) => Promise<LoginHistoryPage>;
}

export const DEFAULT_LOGIN_HISTORY_PAGE_SIZE = 20;

export class LoginHistoryApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    message = 'Erreur de l’API Historique des connexions',
  ) {
    super(message);
    this.name = 'LoginHistoryApiError';
  }
}

function invalidResponse(): LoginHistoryApiError {
  return new LoginHistoryApiError(
    null,
    null,
    'Réponse de l’API Historique des connexions invalide',
  );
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

function requireNonNegativeInteger(record: Record<string, unknown>, field: string): number {
  const value = record[field];
  if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
    throw invalidResponse();
  }
  return value;
}

function requirePositiveInteger(record: Record<string, unknown>, field: string): number {
  const value = record[field];
  if (typeof value !== 'number' || !Number.isInteger(value) || value <= 0) {
    throw invalidResponse();
  }
  return value;
}

function parseEventType(value: unknown): AuditEventType {
  if (!isAuditEventType(value)) {
    throw invalidResponse();
  }
  return value;
}

function parseDetails(value: unknown): Record<string, string> {
  if (!isRecord(value) || Array.isArray(value)) {
    throw invalidResponse();
  }
  const details: Record<string, string> = {};
  for (const [key, detail] of Object.entries(value)) {
    if (typeof detail !== 'string') {
      throw invalidResponse();
    }
    details[key] = detail;
  }
  return details;
}

export function parseLoginHistoryEntry(value: unknown): LoginHistoryEntry {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    id: requireString(value, 'id'),
    occurredAt: requireString(value, 'occurredAt'),
    eventType: parseEventType(value.eventType),
    details: parseDetails(value.details),
  };
}

export function parseLoginHistoryPage(value: unknown): LoginHistoryPage {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const items = value.items;
  if (!Array.isArray(items)) {
    throw invalidResponse();
  }
  return {
    items: (items as unknown[]).map((item) => parseLoginHistoryEntry(item)),
    page: requireNonNegativeInteger(value, 'page'),
    size: requirePositiveInteger(value, 'size'),
    totalElements: requireNonNegativeInteger(value, 'totalElements'),
    totalPages: requireNonNegativeInteger(value, 'totalPages'),
  };
}

async function toApiError(response: Response): Promise<LoginHistoryApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new LoginHistoryApiError(
      response.status,
      body.code,
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new LoginHistoryApiError(response.status, null);
}

export class HttpLoginHistoryApi implements LoginHistoryApi {
  private readonly baseUrl: string;

  constructor(
    baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  async listMyLoginHistory(
    accessToken: string,
    params: LoginHistorySearchParams = { page: 0, size: DEFAULT_LOGIN_HISTORY_PAGE_SIZE },
  ): Promise<LoginHistoryPage> {
    const query = new URLSearchParams({
      page: String(params.page),
      size: String(params.size),
    });
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/me/login-history?${query.toString()}`,
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: `Bearer ${accessToken}`,
        },
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseLoginHistoryPage(body);
  }
}

export const httpLoginHistoryApi: LoginHistoryApi = new HttpLoginHistoryApi();

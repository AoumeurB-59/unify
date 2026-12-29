import { apiConfig, type FetchLike } from './config';

export type { FetchLike } from './config';

export const AUDIT_EVENT_TYPES = [
  'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
  'ACCESS_DENIED',
  'PERMISSION_MATRIX_UPDATED',
  'INVITATION_SENT',
  'INVITATION_RESENT',
  'INVITATION_ACCEPTED',
  'ACCOUNT_CREATED',
  'ACCOUNT_PROFILES_CHANGED',
  'ACCOUNT_DISABLED',
  'ACCOUNT_REACTIVATED',
  'ACCOUNT_SESSIONS_REVOKED',
  'ACCOUNT_DELETED',
  'PROFILE_CREATED',
  'PROFILE_UPDATED',
  'PROFILE_DELETED',
  'PERSON_ANONYMIZED',
  'PERSON_UPDATED',
  'PERSON_EMAIL_CHANGE_REQUESTED',
  'PERSON_EMAIL_CHANGE_CANCELLED',
  'LOGIN_SUCCEEDED',
  'LOGIN_FAILED',
  'MFA_ENABLED',
  'MFA_DISABLED',
  'RECOVERY_CODE_USED',
  'PASSWORD_RESET',
  'DESIGN_SYSTEM_THEME_IMPORTED',
  'DESIGN_SYSTEM_THEME_DELETED',
  'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED',
  'DESIGN_SYSTEM_FONT_UPLOADED',
  'DESIGN_SYSTEM_FONT_DELETED',
] as const;

export type AuditEventType = (typeof AUDIT_EVENT_TYPES)[number];

export interface AuditEntry {
  id: string;
  sequence: number;
  occurredAt: string;
  actor: string;
  actorFirstName: string | null;
  actorLastName: string | null;
  eventType: AuditEventType;
  personPseudonym: string | null;
  personFirstName: string | null;
  personLastName: string | null;
  correlationId: string;
  details: Record<string, string>;
  previousHash: string | null;
  hash: string;
}

export interface AuditEntryPage {
  items: AuditEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AuditSearchParams {
  page: number;
  size: number;
  from?: string;
  to?: string;
  eventType?: AuditEventType;
  personId?: string;
  search?: string;
}

export interface AuditFieldErrorDetail {
  field: string;
  code: string;
}

export interface AuditApi {
  listAuditEntries: (accessToken: string, params?: AuditSearchParams) => Promise<AuditEntryPage>;
}

export const DEFAULT_AUDIT_PAGE_SIZE = 20;

export class AuditApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    readonly details: AuditFieldErrorDetail[] = [],
    message = 'Erreur de l’API Journal d’audit',
  ) {
    super(message);
    this.name = 'AuditApiError';
  }
}

function invalidResponse(): AuditApiError {
  return new AuditApiError(null, null, [], 'Réponse de l’API Journal d’audit invalide');
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

export function isAuditEventType(value: unknown): value is AuditEventType {
  return typeof value === 'string' && (AUDIT_EVENT_TYPES as readonly string[]).includes(value);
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

export function parseAuditEntry(value: unknown): AuditEntry {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    id: requireString(value, 'id'),
    sequence: requirePositiveInteger(value, 'sequence'),
    occurredAt: requireString(value, 'occurredAt'),
    actor: requireString(value, 'actor'),
    actorFirstName: requireNullableString(value, 'actorFirstName'),
    actorLastName: requireNullableString(value, 'actorLastName'),
    eventType: parseEventType(value.eventType),
    personPseudonym: requireNullableString(value, 'personPseudonym'),
    personFirstName: requireNullableString(value, 'personFirstName'),
    personLastName: requireNullableString(value, 'personLastName'),
    correlationId: requireString(value, 'correlationId'),
    details: parseDetails(value.details),
    previousHash: requireNullableString(value, 'previousHash'),
    hash: requireString(value, 'hash'),
  };
}

export function parseAuditEntryPage(value: unknown): AuditEntryPage {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const items = value.items;
  if (!Array.isArray(items)) {
    throw invalidResponse();
  }
  return {
    items: (items as unknown[]).map((item) => parseAuditEntry(item)),
    page: requireNonNegativeInteger(value, 'page'),
    size: requirePositiveInteger(value, 'size'),
    totalElements: requireNonNegativeInteger(value, 'totalElements'),
    totalPages: requireNonNegativeInteger(value, 'totalPages'),
  };
}

function parseErrorDetails(value: unknown): AuditFieldErrorDetail[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const details: AuditFieldErrorDetail[] = [];
  for (const item of value as unknown[]) {
    if (isRecord(item) && typeof item.field === 'string' && typeof item.code === 'string') {
      details.push({ field: item.field, code: item.code });
    }
  }
  return details;
}

async function toApiError(response: Response): Promise<AuditApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new AuditApiError(
      response.status,
      body.code,
      parseErrorDetails(body.details),
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new AuditApiError(response.status, null);
}

function buildHeaders(accessToken: string): Record<string, string> {
  return {
    Accept: 'application/json',
    Authorization: `Bearer ${accessToken}`,
  };
}

function buildQuery(params: AuditSearchParams): URLSearchParams {
  const query = new URLSearchParams({
    page: String(params.page),
    size: String(params.size),
  });
  if (params.from !== undefined) {
    query.set('from', params.from);
  }
  if (params.to !== undefined) {
    query.set('to', params.to);
  }
  if (params.eventType !== undefined) {
    query.set('eventType', params.eventType);
  }
  if (params.personId !== undefined) {
    query.set('personId', params.personId);
  }
  if (params.search !== undefined) {
    query.set('search', params.search);
  }
  return query;
}

export class HttpAuditApi implements AuditApi {
  private readonly baseUrl: string;

  constructor(
    baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  async listAuditEntries(
    accessToken: string,
    params: AuditSearchParams = { page: 0, size: DEFAULT_AUDIT_PAGE_SIZE },
  ): Promise<AuditEntryPage> {
    const query = buildQuery(params);
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/audit-log?${query.toString()}`, {
      method: 'GET',
      headers: buildHeaders(accessToken),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseAuditEntryPage(body);
  }
}

export const httpAuditApi: AuditApi = new HttpAuditApi();

import { apiConfig, type FetchLike } from './config';
import { PROFILE_CODES, type ProfileCode } from './profile';

export type { FetchLike } from './config';

export const PERMISSION_ACTIONS = [
  'READ',
  'CREATE',
  'UPDATE',
  'DELETE',
  'VALIDATE',
  'EXPORT',
] as const;

export type PermissionAction = (typeof PERMISSION_ACTIONS)[number];

export interface Permission {
  module: string;
  feature: string;
  action: PermissionAction;
  removable: boolean;
}

export interface PermissionTarget {
  module: string;
  feature: string;
  action: PermissionAction;
}

export interface ProfilePermissions {
  profile: ProfileCode;
  permissions: Permission[];
  effectivePermissions: Permission[];
}

export interface EffectivePermissions {
  profile: ProfileCode;
  effectivePermissions: Permission[];
}

export interface PermissionMatrix {
  profiles: ProfilePermissions[];
  catalog: Permission[];
}

export interface PermissionMatrixChange {
  id: string;
  sequence: number;
  occurredAt: string;
  actor: string;
  actorFirstName: string | null;
  actorLastName: string | null;
  personPseudonym: string;
  profile: ProfileCode;
  permission: Permission;
  grantedBefore: boolean;
  grantedAfter: boolean;
}

export interface PermissionMatrixChangePage {
  items: PermissionMatrixChange[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PermissionHistoryParams {
  page: number;
  size: number;
}

export const DEFAULT_HISTORY_PAGE_SIZE = 20;

export interface PermissionMatrixFieldErrorDetail {
  field: string;
  code: string;
}

export interface PermissionMatrixApi {
  getMatrix: (accessToken: string) => Promise<PermissionMatrix>;
  getEffectivePermissions: (
    accessToken: string,
    profile: ProfileCode,
  ) => Promise<EffectivePermissions>;
  grantPermission: (
    accessToken: string,
    profile: ProfileCode,
    permission: PermissionTarget,
  ) => Promise<ProfilePermissions>;
  revokePermission: (
    accessToken: string,
    profile: ProfileCode,
    permission: PermissionTarget,
  ) => Promise<ProfilePermissions>;
  listHistory: (
    accessToken: string,
    params?: PermissionHistoryParams,
  ) => Promise<PermissionMatrixChangePage>;
}

export class PermissionMatrixApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    readonly details: PermissionMatrixFieldErrorDetail[] = [],
    message = 'Erreur de l’API Matrice des permissions',
  ) {
    super(message);
    this.name = 'PermissionMatrixApiError';
  }
}

function invalidResponse(): PermissionMatrixApiError {
  return new PermissionMatrixApiError(
    null,
    null,
    [],
    'Réponse de l’API Matrice des permissions invalide',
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

function requireBoolean(record: Record<string, unknown>, field: string): boolean {
  const value = record[field];
  if (typeof value !== 'boolean') {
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

function parsePermissionAction(value: unknown): PermissionAction {
  if (typeof value !== 'string' || !(PERMISSION_ACTIONS as readonly string[]).includes(value)) {
    throw invalidResponse();
  }
  return value as PermissionAction;
}

function parseProfileCode(value: unknown): ProfileCode {
  if (typeof value !== 'string' || !(PROFILE_CODES as readonly string[]).includes(value)) {
    throw invalidResponse();
  }
  return value as ProfileCode;
}

export function parsePermission(value: unknown): Permission {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    module: requireString(value, 'module'),
    feature: requireString(value, 'feature'),
    action: parsePermissionAction(value.action),
    removable: requireBoolean(value, 'removable'),
  };
}

function parsePermissionList(value: unknown): Permission[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parsePermission(item));
}

export function parseProfilePermissions(value: unknown): ProfilePermissions {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    profile: parseProfileCode(value.profile),
    permissions: parsePermissionList(value.permissions),
    effectivePermissions: parsePermissionList(value.effectivePermissions),
  };
}

export function parseEffectivePermissions(value: unknown): EffectivePermissions {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    profile: parseProfileCode(value.profile),
    effectivePermissions: parsePermissionList(value.effectivePermissions),
  };
}

export function parsePermissionMatrix(value: unknown): PermissionMatrix {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const profiles = value.profiles;
  if (!Array.isArray(profiles)) {
    throw invalidResponse();
  }
  return {
    profiles: (profiles as unknown[]).map((item) => parseProfilePermissions(item)),
    catalog: parsePermissionList(value.catalog),
  };
}

export function parsePermissionMatrixChange(value: unknown): PermissionMatrixChange {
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
    personPseudonym: requireString(value, 'personPseudonym'),
    profile: parseProfileCode(value.profile),
    permission: parsePermission(value.permission),
    grantedBefore: requireBoolean(value, 'grantedBefore'),
    grantedAfter: requireBoolean(value, 'grantedAfter'),
  };
}

export function parsePermissionMatrixChangePage(value: unknown): PermissionMatrixChangePage {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const items = value.items;
  if (!Array.isArray(items)) {
    throw invalidResponse();
  }
  return {
    items: (items as unknown[]).map((item) => parsePermissionMatrixChange(item)),
    page: requireNonNegativeInteger(value, 'page'),
    size: requireNonNegativeInteger(value, 'size'),
    totalElements: requireNonNegativeInteger(value, 'totalElements'),
    totalPages: requireNonNegativeInteger(value, 'totalPages'),
  };
}

function parseErrorDetails(value: unknown): PermissionMatrixFieldErrorDetail[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const details: PermissionMatrixFieldErrorDetail[] = [];
  for (const item of value as unknown[]) {
    if (isRecord(item) && typeof item.field === 'string' && typeof item.code === 'string') {
      details.push({ field: item.field, code: item.code });
    }
  }
  return details;
}

async function toApiError(response: Response): Promise<PermissionMatrixApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new PermissionMatrixApiError(
      response.status,
      body.code,
      parseErrorDetails(body.details),
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new PermissionMatrixApiError(response.status, null);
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

export class HttpPermissionMatrixApi implements PermissionMatrixApi {
  private readonly baseUrl: string;

  constructor(
    baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  async getMatrix(accessToken: string): Promise<PermissionMatrix> {
    const body = await this.request(accessToken, '/api/v1/permission-matrix', {
      method: 'GET',
    });
    return parsePermissionMatrix(body);
  }

  async getEffectivePermissions(
    accessToken: string,
    profile: ProfileCode,
  ): Promise<EffectivePermissions> {
    const body = await this.request(
      accessToken,
      `/api/v1/permission-matrix/profiles/${encodeURIComponent(profile)}/effective-permissions`,
      { method: 'GET' },
    );
    return parseEffectivePermissions(body);
  }

  async grantPermission(
    accessToken: string,
    profile: ProfileCode,
    permission: PermissionTarget,
  ): Promise<ProfilePermissions> {
    const body = await this.request(
      accessToken,
      `/api/v1/permission-matrix/profiles/${encodeURIComponent(profile)}/permissions`,
      {
        method: 'POST',
        headers: buildHeaders(accessToken, true),
        body: JSON.stringify(permission),
      },
    );
    return parseProfilePermissions(body);
  }

  async revokePermission(
    accessToken: string,
    profile: ProfileCode,
    permission: PermissionTarget,
  ): Promise<ProfilePermissions> {
    const path = [
      '/api/v1/permission-matrix/profiles',
      encodeURIComponent(profile),
      'permissions',
      encodeURIComponent(permission.module),
      encodeURIComponent(permission.feature),
      encodeURIComponent(permission.action),
    ].join('/');
    const body = await this.request(accessToken, path, { method: 'DELETE' });
    return parseProfilePermissions(body);
  }

  async listHistory(
    accessToken: string,
    params: PermissionHistoryParams = { page: 0, size: DEFAULT_HISTORY_PAGE_SIZE },
  ): Promise<PermissionMatrixChangePage> {
    const query = new URLSearchParams({
      page: String(params.page),
      size: String(params.size),
    });
    const body = await this.request(
      accessToken,
      `/api/v1/permission-matrix/history?${query.toString()}`,
      { method: 'GET' },
    );
    return parsePermissionMatrixChangePage(body);
  }

  private async request(
    accessToken: string,
    path: string,
    init: { method: string; headers?: Record<string, string>; body?: string },
  ): Promise<unknown> {
    const response = await this.fetchImpl(`${this.baseUrl}${path}`, {
      method: init.method,
      headers: init.headers ?? buildHeaders(accessToken),
      ...(init.body === undefined ? {} : { body: init.body }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return body;
  }
}

export const httpPermissionMatrixApi: PermissionMatrixApi = new HttpPermissionMatrixApi();

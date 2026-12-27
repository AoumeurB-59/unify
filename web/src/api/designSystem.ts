import { apiConfig, type FetchLike } from './config';
import { parseFieldErrorDetails, type FieldErrorDetail } from './errors';

export type { FetchLike } from './config';
export type { FieldErrorDetail } from './errors';

export const DESIGN_SYSTEM_CATALOG_PATH = '/api/v1/design-system/catalog';
export const DESIGN_SYSTEM_THEMES_PATH = '/api/v1/design-system/themes';

export interface DesignSystemTheme {
  key: string;
  label: string;
  builtIn: boolean;
  isDefault: boolean;
  config: Record<string, unknown>;
}

export interface DesignSystemCatalogResponse {
  defaultThemeKey: string | null;
  themes: DesignSystemTheme[];
}

export interface ImportDesignSystemThemeInput {
  label: string;
  config: Record<string, unknown>;
}

export type DesignSystemFieldErrorDetail = FieldErrorDetail;

export interface DesignSystemApi {
  getCatalog: () => Promise<DesignSystemCatalogResponse>;
  listThemes: (accessToken: string) => Promise<DesignSystemTheme[]>;
  importTheme: (
    accessToken: string,
    input: ImportDesignSystemThemeInput,
  ) => Promise<DesignSystemTheme>;
  deleteTheme: (accessToken: string, key: string) => Promise<void>;
  setDefaultTheme: (accessToken: string, key: string) => Promise<void>;
}

export class DesignSystemApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    readonly details: DesignSystemFieldErrorDetail[] = [],
    message = 'Erreur de l’API Design system',
  ) {
    super(message);
    this.name = 'DesignSystemApiError';
  }
}

function invalidResponse(): DesignSystemApiError {
  return new DesignSystemApiError(null, null, [], 'Réponse de l’API Design system invalide');
}

function themePath(key: string): string {
  return `${DESIGN_SYSTEM_THEMES_PATH}/${encodeURIComponent(key)}`;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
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

function requireConfig(record: Record<string, unknown>): Record<string, unknown> {
  const value = record.config;
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return value;
}

export function parseDesignSystemTheme(value: unknown): DesignSystemTheme {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    key: requireString(value, 'key'),
    label: requireString(value, 'label'),
    builtIn: requireBoolean(value, 'builtIn'),
    isDefault: requireBoolean(value, 'isDefault'),
    config: requireConfig(value),
  };
}

export function parseDesignSystemThemeList(value: unknown): DesignSystemTheme[] {
  if (!Array.isArray(value)) {
    throw invalidResponse();
  }
  return (value as unknown[]).map((item) => parseDesignSystemTheme(item));
}

export function parseDesignSystemCatalogResponse(value: unknown): DesignSystemCatalogResponse {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const defaultThemeKey = value.defaultThemeKey;
  if (defaultThemeKey !== null && typeof defaultThemeKey !== 'string') {
    throw invalidResponse();
  }
  const themes = value.themes;
  if (!Array.isArray(themes)) {
    throw invalidResponse();
  }
  return {
    defaultThemeKey,
    themes: (themes as unknown[]).map((item) => parseDesignSystemTheme(item)),
  };
}

async function toApiError(response: Response): Promise<DesignSystemApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new DesignSystemApiError(
      response.status,
      body.code,
      parseFieldErrorDetails(body.details),
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new DesignSystemApiError(response.status, null);
}

export class HttpDesignSystemApi implements DesignSystemApi {
  private readonly baseUrl: string;

  constructor(
    baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  async getCatalog(): Promise<DesignSystemCatalogResponse> {
    const response = await this.fetchImpl(`${this.baseUrl}${DESIGN_SYSTEM_CATALOG_PATH}`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseDesignSystemCatalogResponse(body);
  }

  async listThemes(accessToken: string): Promise<DesignSystemTheme[]> {
    const response = await this.fetchImpl(`${this.baseUrl}${DESIGN_SYSTEM_THEMES_PATH}`, {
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
    return parseDesignSystemThemeList(body);
  }

  async importTheme(
    accessToken: string,
    input: ImportDesignSystemThemeInput,
  ): Promise<DesignSystemTheme> {
    const response = await this.fetchImpl(`${this.baseUrl}${DESIGN_SYSTEM_THEMES_PATH}`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
      body: JSON.stringify({ label: input.label, config: input.config }),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parseDesignSystemTheme(body);
  }

  async deleteTheme(accessToken: string, key: string): Promise<void> {
    const response = await this.fetchImpl(`${this.baseUrl}${themePath(key)}`, {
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

  async setDefaultTheme(accessToken: string, key: string): Promise<void> {
    const response = await this.fetchImpl(`${this.baseUrl}${themePath(key)}/default`, {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
  }
}

export const httpDesignSystemApi: DesignSystemApi = new HttpDesignSystemApi();

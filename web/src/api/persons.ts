import type { Language } from '../i18n/translations';
import { apiConfig, type FetchLike } from './config';
import { parseFieldErrorDetails, type FieldErrorDetail } from './errors';

export type { FetchLike } from './config';
export type { FieldErrorDetail } from './errors';

export type PersonFieldErrorDetail = FieldErrorDetail;

export interface Person {
  id: string;
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone: string | null;
  pendingEmail: string | null;
  pendingEmailExpiresAt: string | null;
}

export interface PersonPage {
  items: Person[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PersonSearchParams {
  page: number;
  size: number;
  search?: string;
}

export interface CreatePersonInput {
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone?: string;
}

export interface UpdatePersonInput {
  lastName: string;
  firstName: string;
  birthDate: string;
  phone: string | null;
}

export interface UpdatePersonEmailInput {
  email: string;
  language: Language;
}

export interface PersonPendingEmailChange {
  pendingEmail: string;
  pendingEmailExpiresAt: string;
}

export type PersonEmailChangeResult =
  | { type: 'updated'; person: Person }
  | { type: 'pending'; pending: PersonPendingEmailChange }
  | { type: 'unchanged' };

export interface PersonApi {
  listPersons: (accessToken: string, params?: PersonSearchParams) => Promise<PersonPage>;
  getPerson: (accessToken: string, id: string) => Promise<Person>;
  createPerson: (accessToken: string, input: CreatePersonInput) => Promise<Person>;
  updatePerson: (accessToken: string, id: string, input: UpdatePersonInput) => Promise<Person>;
  anonymizePerson: (accessToken: string, id: string) => Promise<Person>;
  requestPersonEmailChange: (
    accessToken: string,
    id: string,
    input: UpdatePersonEmailInput,
  ) => Promise<PersonEmailChangeResult>;
  cancelPersonEmailChange: (accessToken: string, id: string) => Promise<void>;
}

export const DEFAULT_PERSON_PAGE_SIZE = 20;

export class PersonApiError extends Error {
  constructor(
    readonly status: number | null,
    readonly code: string | null,
    readonly details: PersonFieldErrorDetail[] = [],
    message = 'Erreur de l’API Personnes',
  ) {
    super(message);
    this.name = 'PersonApiError';
  }
}

function invalidResponse(): PersonApiError {
  return new PersonApiError(null, null, [], 'Réponse de l’API Personnes invalide');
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

function parsePhone(record: Record<string, unknown>): string | null {
  const value = record.phone;
  if (value === null) {
    return null;
  }
  if (typeof value !== 'string') {
    throw invalidResponse();
  }
  return value;
}

function parseNullableString(record: Record<string, unknown>, field: string): string | null {
  const value = record[field];
  if (value === null) {
    return null;
  }
  if (typeof value !== 'string') {
    throw invalidResponse();
  }
  return value;
}

export function parsePerson(value: unknown): Person {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    id: requireString(value, 'id'),
    lastName: requireString(value, 'lastName'),
    firstName: requireString(value, 'firstName'),
    birthDate: requireString(value, 'birthDate'),
    email: requireString(value, 'email'),
    phone: parsePhone(value),
    pendingEmail: parseNullableString(value, 'pendingEmail'),
    pendingEmailExpiresAt: parseNullableString(value, 'pendingEmailExpiresAt'),
  };
}

export function parsePersonPendingEmailChange(value: unknown): PersonPendingEmailChange {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  return {
    pendingEmail: requireString(value, 'pendingEmail'),
    pendingEmailExpiresAt: requireString(value, 'pendingEmailExpiresAt'),
  };
}

export function parsePersonPage(value: unknown): PersonPage {
  if (!isRecord(value)) {
    throw invalidResponse();
  }
  const items = value.items;
  if (!Array.isArray(items)) {
    throw invalidResponse();
  }
  return {
    items: items.map((item: unknown) => parsePerson(item)),
    page: requireNonNegativeInteger(value, 'page'),
    size: requireNonNegativeInteger(value, 'size'),
    totalElements: requireNonNegativeInteger(value, 'totalElements'),
    totalPages: requireNonNegativeInteger(value, 'totalPages'),
  };
}

async function toApiError(response: Response): Promise<PersonApiError> {
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  if (isRecord(body) && typeof body.code === 'string') {
    return new PersonApiError(
      response.status,
      body.code,
      parseFieldErrorDetails(body.details),
      typeof body.message === 'string' ? body.message : undefined,
    );
  }
  return new PersonApiError(response.status, null);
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

export class HttpPersonApi implements PersonApi {
  constructor(
    private readonly baseUrl: string = apiConfig.baseUrl,
    private readonly fetchImpl: FetchLike = (input, init) => fetch(input, init),
  ) {}

  async listPersons(
    accessToken: string,
    params: PersonSearchParams = { page: 0, size: DEFAULT_PERSON_PAGE_SIZE },
  ): Promise<PersonPage> {
    const query = new URLSearchParams({
      page: String(params.page),
      size: String(params.size),
    });
    const search = params.search?.trim() ?? '';
    if (search.length > 0) {
      query.set('search', search);
    }
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/persons?${query.toString()}`, {
      method: 'GET',
      headers: buildHeaders(accessToken),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parsePersonPage(body);
  }

  async getPerson(accessToken: string, id: string): Promise<Person> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/persons/${encodeURIComponent(id)}`,
      {
        method: 'GET',
        headers: buildHeaders(accessToken),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parsePerson(body);
  }

  async createPerson(accessToken: string, input: CreatePersonInput): Promise<Person> {
    const response = await this.fetchImpl(`${this.baseUrl}/api/v1/persons`, {
      method: 'POST',
      headers: buildHeaders(accessToken, true),
      body: JSON.stringify(input),
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parsePerson(body);
  }

  async updatePerson(accessToken: string, id: string, input: UpdatePersonInput): Promise<Person> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/persons/${encodeURIComponent(id)}`,
      {
        method: 'PUT',
        headers: buildHeaders(accessToken, true),
        body: JSON.stringify({
          lastName: input.lastName,
          firstName: input.firstName,
          birthDate: input.birthDate,
          phone: input.phone,
        }),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parsePerson(body);
  }

  async anonymizePerson(accessToken: string, id: string): Promise<Person> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/persons/${encodeURIComponent(id)}/anonymize`,
      {
        method: 'POST',
        headers: buildHeaders(accessToken),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    const body: unknown = await response.json();
    return parsePerson(body);
  }

  async requestPersonEmailChange(
    accessToken: string,
    id: string,
    input: UpdatePersonEmailInput,
  ): Promise<PersonEmailChangeResult> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/persons/${encodeURIComponent(id)}/email`,
      {
        method: 'PUT',
        headers: buildHeaders(accessToken, true),
        body: JSON.stringify({ email: input.email, language: input.language }),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
    if (response.status === 204) {
      return { type: 'unchanged' };
    }
    const body: unknown = await response.json();
    if (response.status === 202) {
      return { type: 'pending', pending: parsePersonPendingEmailChange(body) };
    }
    return { type: 'updated', person: parsePerson(body) };
  }

  async cancelPersonEmailChange(accessToken: string, id: string): Promise<void> {
    const response = await this.fetchImpl(
      `${this.baseUrl}/api/v1/persons/${encodeURIComponent(id)}/email`,
      {
        method: 'DELETE',
        headers: buildHeaders(accessToken),
      },
    );
    if (!response.ok) {
      throw await toApiError(response);
    }
  }
}

export const httpPersonApi: PersonApi = new HttpPersonApi();

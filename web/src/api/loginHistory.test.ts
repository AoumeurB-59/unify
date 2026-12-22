import { describe, expect, it, vi } from 'vitest';
import {
  HttpLoginHistoryApi,
  LoginHistoryApiError,
  parseLoginHistoryEntry,
  parseLoginHistoryPage,
  type FetchLike,
  type LoginHistoryEntry,
  type LoginHistoryPage,
} from './loginHistory';

const VALID_ENTRY: LoginHistoryEntry = {
  id: '00000000-0000-0000-0000-000000000010',
  occurredAt: '2026-12-22T10:15:30.123456Z',
  eventType: 'LOGIN_SUCCEEDED',
  details: { clientId: 'unify-web', ipAddress: '192.0.2.30' },
};

const VALID_PAGE: LoginHistoryPage = {
  items: [VALID_ENTRY],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('parseLoginHistoryEntry', () => {
  it('lit un événement d’authentification valide', () => {
    expect(parseLoginHistoryEntry(VALID_ENTRY)).toEqual(VALID_ENTRY);
  });

  it('rejette un événement mal formé ou d’un type inconnu', () => {
    expect(() => parseLoginHistoryEntry(null)).toThrow(LoginHistoryApiError);
    expect(() => parseLoginHistoryEntry({ ...VALID_ENTRY, eventType: 'INCONNU' })).toThrow(
      LoginHistoryApiError,
    );
    expect(() => parseLoginHistoryEntry({ ...VALID_ENTRY, id: 42 })).toThrow(LoginHistoryApiError);
    expect(() => parseLoginHistoryEntry({ ...VALID_ENTRY, occurredAt: null })).toThrow(
      LoginHistoryApiError,
    );
    expect(() => parseLoginHistoryEntry({ ...VALID_ENTRY, details: ['x'] })).toThrow(
      LoginHistoryApiError,
    );
    expect(() => parseLoginHistoryEntry({ ...VALID_ENTRY, details: { ipAddress: 42 } })).toThrow(
      LoginHistoryApiError,
    );
  });
});

describe('parseLoginHistoryPage', () => {
  it('lit une page valide', () => {
    expect(parseLoginHistoryPage(VALID_PAGE)).toEqual(VALID_PAGE);
  });

  it('rejette une page invalide', () => {
    expect(() => parseLoginHistoryPage({ ...VALID_PAGE, items: 'x' })).toThrow(
      LoginHistoryApiError,
    );
    expect(() => parseLoginHistoryPage({ ...VALID_PAGE, page: -1 })).toThrow(LoginHistoryApiError);
    expect(() => parseLoginHistoryPage({ ...VALID_PAGE, size: 0 })).toThrow(LoginHistoryApiError);
    expect(() => parseLoginHistoryPage(null)).toThrow(LoginHistoryApiError);
  });
});

describe('HttpLoginHistoryApi', () => {
  it('appelle GET /api/v1/me/login-history avec le jeton et la pagination par défaut', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    const api = new HttpLoginHistoryApi('http://api.example.test/', fetchImpl);

    await expect(api.listMyLoginHistory('jeton-123')).resolves.toEqual(VALID_PAGE);
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/me/login-history?page=0&size=20',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('transmet le numéro de page et la taille demandés', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    const api = new HttpLoginHistoryApi('http://api.example.test', fetchImpl);

    await api.listMyLoginHistory('jeton-123', { page: 1, size: 50 });

    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/me/login-history?page=1&size=50',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('signale l’erreur HTTP avec son statut et son code stable', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(
        jsonResponse(
          { code: 'ACCOUNT_NOT_FOUND', message: 'Compte utilisateur introuvable.', details: [] },
          404,
        ),
      );
    const api = new HttpLoginHistoryApi('http://api.example.test', fetchImpl);

    await expect(api.listMyLoginHistory('jeton')).rejects.toMatchObject({
      name: 'LoginHistoryApiError',
      status: 404,
      code: 'ACCOUNT_NOT_FOUND',
    });
  });

  it('signale une erreur sans corps JSON lisible', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(new Response('', { status: 403, statusText: 'Forbidden' }));
    const api = new HttpLoginHistoryApi('http://api.example.test', fetchImpl);

    await expect(api.listMyLoginHistory('jeton')).rejects.toMatchObject({
      status: 403,
      code: null,
    });
  });

  it('signale une réponse illisible', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ items: [] }));
    const api = new HttpLoginHistoryApi('http://api.example.test', fetchImpl);

    await expect(api.listMyLoginHistory('jeton')).rejects.toBeInstanceOf(LoginHistoryApiError);
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpLoginHistoryApi('http://api.example.test');
    await expect(api.listMyLoginHistory('jeton')).resolves.toEqual(VALID_PAGE);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});

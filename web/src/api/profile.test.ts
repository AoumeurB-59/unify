import { describe, expect, it, vi } from 'vitest';
import { TEST_PROFILE } from '../test/fixtures';
import {
  DEFAULT_API_BASE_URL,
  HttpProfileApi,
  ProfileApiError,
  buildApiConfig,
  parseMyProfile,
  type FetchLike,
} from './profile';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('configuration de l’API', () => {
  it('cible le backend local par défaut', () => {
    expect(buildApiConfig({}).baseUrl).toBe(DEFAULT_API_BASE_URL);
  });

  it('accepte une URL configurée sans barre oblique finale', () => {
    expect(buildApiConfig({ VITE_API_BASE_URL: 'https://api.example.test/' }).baseUrl).toBe(
      'https://api.example.test',
    );
  });
});

describe('parseMyProfile', () => {
  it('lit un profil valide', () => {
    expect(parseMyProfile(TEST_PROFILE)).toEqual(TEST_PROFILE);
  });

  it('rejette une réponse qui n’est pas un objet', () => {
    expect(() => parseMyProfile(null)).toThrow(ProfileApiError);
    expect(() => parseMyProfile('profil')).toThrow(ProfileApiError);
  });

  it('rejette un champ texte manquant ou mal typé', () => {
    expect(() => parseMyProfile({ ...TEST_PROFILE, email: 42 })).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, lastName: undefined })).toThrow(ProfileApiError);
  });

  it('rejette une liste de Profils invalide', () => {
    expect(() => parseMyProfile({ ...TEST_PROFILE, profiles: 'ADMINISTRATEUR' })).toThrow(
      ProfileApiError,
    );
    expect(() => parseMyProfile({ ...TEST_PROFILE, profiles: ['INCONNU'] })).toThrow(
      ProfileApiError,
    );
  });
});

describe('HttpProfileApi', () => {
  it('appelle GET /api/v1/me avec le jeton d’accès et retourne le profil', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(TEST_PROFILE));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton-123')).resolves.toEqual(TEST_PROFILE);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/me', {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('signale une erreur HTTP avec son statut', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(new Response('', { status: 401, statusText: 'Unauthorized' }));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton-expire')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 401,
    });
  });

  it('signale une réponse illisible', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ email: 'x' }));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton')).rejects.toBeInstanceOf(ProfileApiError);
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(TEST_PROFILE));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpProfileApi('http://api.example.test');
    await expect(api.getMyProfile('jeton')).resolves.toEqual(TEST_PROFILE);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});

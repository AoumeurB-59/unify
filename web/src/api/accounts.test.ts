import { describe, expect, it, vi } from 'vitest';
import { AccountApiError, HttpUserAccountApi, parseUserAccount, type FetchLike } from './accounts';

const ACCOUNT = {
  id: '00000000-0000-0000-0000-000000000002',
  personId: '00000000-0000-0000-0000-000000000001',
  status: 'ACTIVE',
  invitationStatus: 'PENDING',
  profiles: ['INTERVENANT', 'ELEVE_ADHERENT'],
  createdAt: '2026-12-21T10:15:30.123456Z',
};

const BASE = 'http://api.example.test';
const PERSON_PATH = '/api/v1/persons/id%2Fa/account';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function noContentResponse(): Response {
  return new Response(null, { status: 204 });
}

describe('parseUserAccount', () => {
  it('lit un Compte utilisateur valide', () => {
    expect(parseUserAccount(ACCOUNT)).toEqual(ACCOUNT);
    expect(
      parseUserAccount({
        ...ACCOUNT,
        status: 'DISABLED',
        invitationStatus: 'ACCEPTED',
        profiles: ['ELEVE_ADHERENT'],
      }),
    ).toEqual({
      ...ACCOUNT,
      status: 'DISABLED',
      invitationStatus: 'ACCEPTED',
      profiles: ['ELEVE_ADHERENT'],
    });
  });

  it('rejette une réponse invalide', () => {
    expect(() => parseUserAccount(null)).toThrow(AccountApiError);
    expect(() => parseUserAccount({ ...ACCOUNT, id: 42 })).toThrow(AccountApiError);
    expect(() => parseUserAccount({ ...ACCOUNT, status: 'LOCKED' })).toThrow(AccountApiError);
    expect(() => parseUserAccount({ ...ACCOUNT, invitationStatus: 'CANCELLED' })).toThrow(
      AccountApiError,
    );
    expect(parseUserAccount({ ...ACCOUNT, profiles: ['PROFIL_PERSONNALISE'] }).profiles).toEqual([
      'PROFIL_PERSONNALISE',
    ]);
    expect(() => parseUserAccount({ ...ACCOUNT, profiles: [''] })).toThrow(AccountApiError);
    expect(() => parseUserAccount({ ...ACCOUNT, profiles: 'INTERVENANT' })).toThrow(
      AccountApiError,
    );
    expect(() => parseUserAccount({ ...ACCOUNT, createdAt: null })).toThrow(AccountApiError);
  });
});

describe('HttpUserAccountApi', () => {
  it('consulte le Compte utilisateur d’une Personne', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.getAccount('jeton-123', 'id/a')).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}`, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('invite un Compte utilisateur avec les Profils choisis', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT, 201));
    const api = new HttpUserAccountApi(`${BASE}/`, fetchImpl);

    await expect(
      api.inviteAccount('jeton-123', 'id/a', ['INTERVENANT', 'ADMINISTRATEUR']),
    ).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ profiles: ['INTERVENANT', 'ADMINISTRATEUR'] }),
    });
  });

  it('renvoie une invitation en attente', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.resendInvitation('jeton-123', 'id/a')).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}/invitation/resend`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('attribue un Profil supplémentaire', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.assignProfile('jeton-123', 'id/a', 'INTERVENANT')).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}/profiles`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ profile: 'INTERVENANT' }),
    });
  });

  it('retire un Profil du Compte utilisateur', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(
      api.removeProfile('jeton-123', 'id/a', 'PARENT_RESPONSABLE_LEGAL'),
    ).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenCalledWith(
      `${BASE}${PERSON_PATH}/profiles/PARENT_RESPONSABLE_LEGAL`,
      {
        method: 'DELETE',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('désactive puis réactive un Compte utilisateur', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(jsonResponse({ ...ACCOUNT, status: 'DISABLED' }))
      .mockResolvedValueOnce(jsonResponse(ACCOUNT));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.deactivateAccount('jeton-123', 'id/a')).resolves.toMatchObject({
      status: 'DISABLED',
    });
    await expect(api.reactivateAccount('jeton-123', 'id/a')).resolves.toEqual(ACCOUNT);
    expect(fetchImpl).toHaveBeenNthCalledWith(1, `${BASE}${PERSON_PATH}/deactivate`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
    expect(fetchImpl).toHaveBeenNthCalledWith(2, `${BASE}${PERSON_PATH}/reactivate`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('révoque les sessions actives sans corps de réponse', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(noContentResponse());
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.revokeSessions('jeton-123', 'id/a')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}/sessions/revoke`, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('supprime définitivement un Compte utilisateur sans corps de réponse', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(noContentResponse());
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.deleteAccount('jeton-123', 'id/a')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith(`${BASE}${PERSON_PATH}`, {
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('expose le code stable, le statut et les détails des erreurs métier', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(
        jsonResponse(
          {
            code: 'VALIDATION_ERROR',
            message: 'La requête contient des champs invalides.',
            details: [{ field: 'profiles', code: 'REQUIRED' }],
          },
          400,
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          {
            code: 'ACCOUNT_ALREADY_EXISTS_FOR_PERSON',
            message: 'Un Compte utilisateur existe déjà pour cette Personne.',
            details: [],
          },
          409,
        ),
      );
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.inviteAccount('jeton', 'id/a', [])).rejects.toMatchObject({
      name: 'AccountApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'profiles', code: 'REQUIRED' }],
    });
    await expect(api.getAccount('jeton', 'id/a')).rejects.toMatchObject({
      name: 'AccountApiError',
      status: 409,
      code: 'ACCOUNT_ALREADY_EXISTS_FOR_PERSON',
      details: [],
    });
  });

  it('gère une erreur sans corps JSON et une réponse illisible', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(new Response('', { status: 403 }))
      .mockResolvedValueOnce(jsonResponse({ id: 42 }));
    const api = new HttpUserAccountApi(BASE, fetchImpl);

    await expect(api.getAccount('jeton', 'id/a')).rejects.toMatchObject({
      name: 'AccountApiError',
      status: 403,
      code: null,
    });
    await expect(api.getAccount('jeton', 'id/a')).rejects.toMatchObject({
      name: 'AccountApiError',
      status: null,
      code: null,
    });
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(ACCOUNT));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpUserAccountApi(BASE);
    await expect(api.getAccount('jeton', 'id/a')).resolves.toEqual(ACCOUNT);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});
